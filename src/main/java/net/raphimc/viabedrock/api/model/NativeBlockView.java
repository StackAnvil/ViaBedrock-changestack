/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model;

import java.util.HashMap;
import java.util.Map;

/** A client mirror of both native block layers and state properties, with no reverse Java mapping. */
public final class NativeBlockView {

    private final Map<Long, NativeBlockSection[][]> chunks = new HashMap<>();
    private NativeBlockIdentifiers.Reset world;
    private NativeBlockIdentifiers.Name air;
    private final Map<Integer, NativeBlockIdentifiers.Name> names = new HashMap<>();
    private int dictionaryBytes;

    public void clear() {
        this.chunks.clear();
        this.names.clear();
        this.world = null;
        this.air = null;
        this.dictionaryBytes = 0;
    }

    public boolean ready() {
        return this.world != null;
    }

    public void accept(final NativeBlockIdentifiers message) {
        if (message instanceof NativeBlockIdentifiers.Reset reset) {
            this.clear();
            this.world = reset;
            this.air = new NativeBlockIdentifiers.Name(reset.air(), "minecraft:air", Map.of());
        } else if (this.world != null && message.dimension() == this.world.dimension()) {
            if (message instanceof NativeBlockIdentifiers.Section section) {
                final long index = (long) section.sectionY() - (this.world.minY() >> 4);
                if (index < 0 || index >= this.world.height() >> 4) {
                    throw new IllegalArgumentException("Native section lies outside the world");
                }
                final long key = key(section.chunkX(), section.chunkZ());
                if (!this.chunks.containsKey(key) && this.chunks.size() >= 8192) {
                    throw new IllegalArgumentException("Native block view exceeds its chunk limit");
                }
                this.chunks.computeIfAbsent(key, ignored -> new NativeBlockSection[2][this.world.height() >> 4])[section.layer()][(int) index] = section.blocks();
            } else if (message instanceof NativeBlockIdentifiers.Update update) {
                final var position = update.position();
                final var layers = this.chunks.get(key(position.x() >> 4, position.z() >> 4));
                final int index = this.sectionIndex(position.y());
                if (layers != null && index >= 0 && index < layers[update.layer()].length) {
                    final var sections = layers[update.layer()];
                    final var previous = sections[index] != null ? sections[index]
                            : new NativeBlockSection(new int[]{this.world.air()}, new long[0]);
                    sections[index] = previous.with(NativeBlockSection.index(position.x(), position.y(), position.z()), update.state());
                }
            } else if (message instanceof NativeBlockIdentifiers.Dictionary dictionary) {
                final Map<Integer, NativeBlockIdentifiers.Name> updates = new HashMap<>();
                for (final var name : dictionary.names()) {
                    updates.put(name.state(), name);
                }
                int bytes = this.dictionaryBytes;
                int states = this.names.size();
                for (final var name : updates.values()) {
                    final var previous = this.names.get(name.state());
                    bytes += name.encodedSize() - (previous == null ? 0 : previous.encodedSize());
                    states += previous == null ? 1 : 0;
                }
                if (states > 1_000_000 || bytes > 64 * 1024 * 1024) {
                    throw new IllegalArgumentException("Native block dictionary exceeds its retained limits");
                }
                this.names.putAll(updates);
                this.dictionaryBytes = bytes;
            } else if (message instanceof NativeBlockIdentifiers.Forget forget) {
                this.chunks.remove(key(forget.chunkX(), forget.chunkZ()));
            }
        }
    }

    public String block(final int x, final int y, final int z) {
        final var state = this.state(x, y, z, 0);
        return state == null || state.identifier().isEmpty() ? null : state.identifier();
    }

    /** Returns the authoritative state, native air outside loaded data, or null before reset/for unknown IDs. */
    public NativeBlockIdentifiers.Name state(final int x, final int y, final int z, final int layer) {
        NativeBlockIdentifiers.layer(layer);
        if (this.world == null) {
            return null;
        }
        final var layers = this.chunks.get(key(x >> 4, z >> 4));
        final int index = this.sectionIndex(y);
        // ChunkTracker uses native air outside loaded sections and the dimension's vertical bounds.
        if (layers == null || index < 0 || index >= layers[layer].length || layers[layer][index] == null) {
            return this.air;
        }
        final int state = layers[layer][index].state(NativeBlockSection.index(x, y, z));
        return state == this.world.air() ? this.air : this.names.get(state);
    }

    private int sectionIndex(final int y) {
        final long offset = (long) y - this.world.minY();
        return offset < 0 || offset >= this.world.height() ? -1 : (int) (offset >> 4);
    }

    private static long key(final int x, final int z) {
        return (long) x << 32 | z & 0xFFFFFFFFL;
    }

}
