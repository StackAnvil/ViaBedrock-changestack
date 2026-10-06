/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongFunction;

/** Keeps native references while their targets are outside the Java client's entity set. */
public final class EntityReferenceTracker {

    private final LongFunction<Entity> lookup;
    private final Map<Entity, EnumMap<Kind, Binding>> sources = new HashMap<>();
    private final Map<Long, Set<Binding>> targets = new HashMap<>();

    public EntityReferenceTracker(final LongFunction<Entity> lookup) {
        this.lookup = lookup;
    }

    public EntityData update(final Entity source, final Kind kind, final long targetId) {
        final EnumMap<Kind, Binding> bindings = this.sources.computeIfAbsent(source, ignored -> new EnumMap<>(Kind.class));
        final Binding previous = bindings.remove(kind);
        if (previous != null) {
            this.detach(previous);
        }
        Entity target = null;
        if (targetId != kind.emptyId) {
            target = this.lookup.apply(targetId);
            final Binding binding = new Binding(source, kind, targetId, target);
            bindings.put(kind, binding);
            this.targets.computeIfAbsent(targetId, ignored -> new LinkedHashSet<>()).add(binding);
        }
        if (bindings.isEmpty()) {
            this.sources.remove(source);
        }
        return metadata(source, kind, target);
    }

    /** Call only after the target's Java spawn packet has been sent. */
    public Map<Entity, List<EntityData>> actorSpawned(final Entity target) {
        final Map<Entity, List<EntityData>> updates = new LinkedHashMap<>();
        if (this.lookup.apply(target.uniqueId()) != target) {
            return updates;
        }
        for (final Binding binding : this.targets.getOrDefault(target.uniqueId(), Set.of())) {
            if (binding.resolved != target) {
                binding.resolved = target;
                updates.computeIfAbsent(binding.source, ignored -> new ArrayList<>()).add(metadata(binding.source, binding.kind, target));
            }
        }
        return updates;
    }

    public Map<Entity, List<EntityData>> actorRemoved(final Entity actor) {
        final EnumMap<Kind, Binding> owned = this.sources.remove(actor);
        if (owned != null) {
            owned.values().forEach(this::detach);
        }
        final Map<Entity, List<EntityData>> updates = new LinkedHashMap<>();
        for (final Binding binding : this.targets.getOrDefault(actor.uniqueId(), Set.of())) {
            if (binding.resolved == actor) {
                binding.resolved = null;
                updates.computeIfAbsent(binding.source, ignored -> new ArrayList<>()).add(metadata(binding.source, binding.kind, null));
            }
        }
        return updates;
    }

    public static void sendUpdates(final UserConnection user, final Map<Entity, List<EntityData>> updates) {
        updates.forEach((entity, data) -> {
            final PacketWrapper metadata = PacketWrapper.create(ClientboundPackets26_3.SET_ENTITY_DATA, user);
            metadata.write(Types.VAR_INT, entity.javaId());
            metadata.write(VersionedTypes.V26_3.entityDataList, data);
            metadata.send(BedrockProtocol.class);
        });
    }

    private void detach(final Binding binding) {
        final Set<Binding> dependents = this.targets.get(binding.targetId);
        dependents.remove(binding);
        if (dependents.isEmpty()) {
            this.targets.remove(binding.targetId);
        }
    }

    private static EntityData metadata(final Entity source, final Kind kind, final Entity target) {
        return kind.uuid
                ? new EntityData(source.getJavaEntityDataIndex(kind.field), VersionedTypes.V26_3.entityDataTypes().optionalUUIDType,
                target == null ? null : target.javaUuid())
                : new EntityData(source.getJavaEntityDataIndex(kind.field), VersionedTypes.V26_3.entityDataTypes().varIntType,
                target == null ? 0 : target.javaId());
    }

    public enum Kind {
        OWNER(EntityDataFields.OWNERUUID, -1L, true),
        GUARDIAN_TARGET(EntityDataFields.ATTACK_TARGET, 0L, false),
        WITHER_TARGET_A(EntityDataFields.TARGET_A, -1L, false),
        WITHER_TARGET_B(EntityDataFields.TARGET_B, -1L, false),
        WITHER_TARGET_C(EntityDataFields.TARGET_C, -1L, false);

        private final String field;
        private final long emptyId;
        private final boolean uuid;

        Kind(final String field, final long emptyId, final boolean uuid) {
            this.field = field;
            this.emptyId = emptyId;
            this.uuid = uuid;
        }
    }

    private static final class Binding {
        private final Entity source;
        private final Kind kind;
        private final long targetId;
        private Entity resolved;

        private Binding(final Entity source, final Kind kind, final long targetId, final Entity resolved) {
            this.source = source;
            this.kind = kind;
            this.targetId = targetId;
            this.resolved = resolved;
        }
    }

}
