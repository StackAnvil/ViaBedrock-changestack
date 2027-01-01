/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2027 RK_01/RaphiMC and contributors
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.viaversion.viafabricplus.bedrock.appearance;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.raphimc.viabedrock.api.model.MolangVariables;
import net.pistonmaster.cubeconverter.molang.MoLangEngine;
import net.pistonmaster.cubeconverter.molang.MoLangSlots;
import net.pistonmaster.cubeconverter.molang.runtime.value.NumberValue;
import net.pistonmaster.cubeconverter.molang.runtime.value.MutableObjectBinding;
import net.pistonmaster.cubeconverter.molang.runtime.value.ObjectProperty;
import net.pistonmaster.cubeconverter.molang.runtime.value.ObjectValue;
import net.pistonmaster.cubeconverter.molang.runtime.value.Value;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/** Native hashed variables copy struct values and retain case-sensitive members. */
// Mocha assignments dispatch only to MutableObjectBinding, including nested member writes.
final class BedrockMolangVariables extends MutableObjectBinding implements MoLangEngine.KeyedMembers, MoLangEngine.SlottedMembers {

    /**
     * Native Molang reads a variable or member that was never assigned as zero. It must also stay traversable,
     * because vanilla controllers index arrays with a variable path that only exists on some variants, such as
     * {@code Array.models[variable.TropicalFish.Base]} and {@code Array.skins[variable.ischarging]}.
     */
    private static final Value UNSET = new Unset();
    private static final ObjectProperty UNSET_PROPERTY = ObjectProperty.property(UNSET, false);
    // Expressions use a fixed set of names, and every variable read otherwise built and hashed a new string.
    private static final Map<String, Long> ROOT_HASHES = new ConcurrentHashMap<>();
    private static final Map<String, Long> MEMBER_HASHES = new ConcurrentHashMap<>();
    /*
     * Every root variable hash gets one process-wide slot, so compiled scripts read and write an array instead of
     * a hash map and store numbers without boxing them. Servers can send arbitrary hashes, so the registry is
     * bounded and later hashes use the overflow map.
     */
    private static final MoLangSlots.Registry<Long> SLOTS = new MoLangSlots.Registry<>(1 << 16);
    /*
     * Particles and emitters write their clocks and particle random values on every frame. These names register before any script name, so
     * they take the first slots, which MoLangSlots keeps in fields.
     */
    static final Handle PARTICLE_AGE = handle("particle_age");
    static final Handle PARTICLE_LIFETIME = handle("particle_lifetime");
    static final Handle EMITTER_AGE = handle("emitter_age");
    static final Handle EMITTER_LIFETIME = handle("emitter_lifetime");
    static final Handle PARTICLE_RANDOM_1 = handle("particle_random_1");
    static final Handle PARTICLE_RANDOM_2 = handle("particle_random_2");
    static final Handle PARTICLE_RANDOM_3 = handle("particle_random_3");
    static final Handle PARTICLE_RANDOM_4 = handle("particle_random_4");
    private static final int MAX_INSTANCE_NAMES = 256;
    private static final int MAX_CACHED_NAMES = 8192;

    private final MoLangSlots slots = new MoLangSlots();
    private final Long2ObjectOpenHashMap<ObjectProperty> overflow = new Long2ObjectOpenHashMap<>();
    // Names come from parsed scripts, so a scope resolves each name instance's hash once. Paths split at runtime
    // bring new instances, so the cache stays small and starts over when full.
    private final Map<String, Long> hashes = new IdentityHashMap<>();

    private static Long rootHash(final String name) {
        final Long cached = ROOT_HASHES.get(name);
        return cached != null ? cached : cache(ROOT_HASHES, name, MolangVariables.hash("variable." + name.toLowerCase(Locale.ROOT)));
    }

    private static Long memberHash(final String name) {
        final Long cached = MEMBER_HASHES.get(name);
        return cached != null ? cached : cache(MEMBER_HASHES, name, MolangVariables.hash(name.toLowerCase(Locale.ROOT)));
    }

    // Counting a concurrent map sums its cells, so only a miss checks the bound.
    private static Long cache(final Map<String, Long> hashes, final String name, final long hash) {
        if (hashes.size() > MAX_CACHED_NAMES) {
            hashes.clear();
        }
        hashes.put(name, hash);
        return hash;
    }

    /** The key that a root variable name resolves to. */
    static long key(final String name) {
        return rootHash(name);
    }

    /** A root variable the host writes on every frame, resolved to its slot once. */
    static Handle handle(final String name) {
        final long key = rootHash(name);
        return new Handle(key, SLOTS.index(key));
    }

    private Long hash(final String name) {
        Long hash = this.hashes.get(name);
        if (hash == null) {
            hash = rootHash(name);
            if (this.hashes.size() >= MAX_INSTANCE_NAMES) {
                this.hashes.clear();
            }
            this.hashes.put(name, hash);
        }
        return hash;
    }

    @Override
    public ObjectProperty getProperty(final String name) {
        return this.property(this.hash(name));
    }

    @Override
    public boolean set(final String name, final Value value) {
        return this.set(this.hash(name), value);
    }

    @Override
    public long memberKey(final String name) {
        return rootHash(name);
    }

    @Override
    public ObjectProperty property(final long key) {
        final int slot = SLOTS.find(key);
        if (slot < 0) {
            return this.overflow.getOrDefault(key, UNSET_PROPERTY);
        }
        final Value value = this.slots.value(slot);
        return value == null ? UNSET_PROPERTY : ObjectProperty.property(value, false);
    }

    @Override
    public boolean set(final long key, final Value value) {
        if (this.blocked()) {
            return false;
        }
        this.put(key, value);
        return true;
    }

    @Override
    public int memberSlot(final String name) {
        return SLOTS.index(rootHash(name));
    }

    /** Every slot reads as a member, because an unset variable reads as the unset value. */
    @Override
    public boolean has(final int slot) {
        return true;
    }

    @Override
    public float number(final int slot) {
        return this.slots.number(slot);
    }

    @Override
    public boolean test(final int slot) {
        return this.slots.test(slot);
    }

    @Override
    public Value value(final int slot) {
        final Value value = this.slots.value(slot);
        return value == null ? UNSET : value;
    }

    @Override
    public boolean set(final int slot, final Value value) {
        if (this.blocked()) {
            return false;
        }
        this.slots.set(slot, value == null ? null : copy(value));
        return true;
    }

    @Override
    public boolean set(final int slot, final float number) {
        if (this.blocked()) {
            return false;
        }
        this.slots.set(slot, number);
        return true;
    }

    boolean set(final Handle handle, final float number) {
        return handle.slot() >= 0 ? this.set(handle.slot(), number) : this.set(handle.key(), NumberValue.of(number));
    }

    void setPath(final String name, final Value value) {
        final String[] parts = name.split("\\.", -1);
        MutableObjectBinding target = this;
        for (int index = 0; index < parts.length - 1; index++) {
            final ObjectProperty property = target.getProperty(parts[index]);
            if (property == null || !(property.value() instanceof MutableObjectBinding)) {
                target.set(parts[index], new Members());
            }
            target = (MutableObjectBinding) target.getProperty(parts[index]).value();
        }
        target.set(parts[parts.length - 1], value);
    }

    private void put(final long hash, final Value value) {
        final int slot = SLOTS.index(hash);
        if (slot >= 0) {
            this.slots.set(slot, value == null ? null : copy(value));
        } else if (value == null) {
            this.overflow.remove(hash);
        } else {
            this.overflow.put(hash, ObjectProperty.property(copy(value), false));
        }
    }

    void setAllFrom(final BedrockMolangVariables source) {
        this.slots.putAll(source.slots, BedrockMolangVariables::copy);
        source.overflow.long2ObjectEntrySet().fastForEach(entry -> this.put(entry.getLongKey(), entry.getValue().value()));
    }

    void apply(final MolangVariables source) {
        // Repeated valid roots replace their previous value. Unknown typed values were skipped by core.
        for (final var entry : source.entries()) {
            this.put(MolangVariables.hash(entry.name()), convert(entry.value()));
        }
    }

    private static Value convert(final MolangVariables.Value value) {
        return switch (value) {
            case MolangVariables.Scalar scalar -> NumberValue.of(scalar.value());
            case MolangVariables.Members members -> {
                final Members binding = new Members();
                for (final var entry : members.entries()) {
                    // Native member traversal stops at the first hash match.
                    binding.properties.putIfAbsent(MolangVariables.hash(entry.name()), ObjectProperty.property(convert(entry.value()), false));
                }
                yield binding;
            }
        };
    }

    private static Value copy(final Value value) {
        if (value instanceof Members members) {
            final Members result = new Members();
            members.properties.long2ObjectEntrySet().fastForEach(entry -> result.properties.put(entry.getLongKey(),
                    ObjectProperty.property(copy(entry.getValue().value()), false)));
            return result;
        }
        if (value instanceof ObjectValue object && !object.entries().isEmpty()) {
            final Members result = new Members();
            object.entries().forEach((name, property) -> result.set(name, property.value()));
            return result;
        }
        return value;
    }

    /** A number that is also an empty struct, which native Molang uses for a variable it never assigned. */
    private static final class Unset implements ObjectValue {
        @Override
        public ObjectProperty getProperty(final String name) {
            return UNSET_PROPERTY;
        }

        @Override
        public Map<String, ObjectProperty> entries() {
            return Map.of();
        }

        @Override
        public String getAsString() {
            return "0.0";
        }
    }

    private static final class Members extends MutableObjectBinding implements MoLangEngine.KeyedMembers {
        private final Long2ObjectOpenHashMap<ObjectProperty> properties = new Long2ObjectOpenHashMap<>();

        @Override
        public ObjectProperty getProperty(final String name) {
            return this.property(memberHash(name));
        }

        @Override
        public boolean set(final String name, final Value value) {
            return this.set(memberHash(name), value);
        }

        @Override
        public long memberKey(final String name) {
            return memberHash(name);
        }

        @Override
        public ObjectProperty property(final long key) {
            return this.properties.getOrDefault(key, UNSET_PROPERTY);
        }

        @Override
        public boolean set(final long key, final Value value) {
            if (this.blocked()) {
                return false;
            }
            if (value == null) {
                this.properties.remove(key);
            } else {
                this.properties.put(key, ObjectProperty.property(copy(value), false));
            }
            return true;
        }
    }

    /** A root variable's key with its slot, or -1 when the registry was full. */
    record Handle(long key, int slot) {
    }

}
