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
package net.raphimc.viabedrock.protocol.rewriter;

import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.data.enums.java.EntityEvent;
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;
import net.raphimc.viabedrock.protocol.packet.WorldPackets;
import net.raphimc.viabedrock.protocol.storage.EntityReferenceTracker;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;

import java.util.List;

/** Bedrock advertises persistent actions. Java uses poses for some and one-shot events for others. */
public final class MobActionRewriter {

    private static final int STANDING = 0;
    private static final int LONG_JUMPING = 6;
    private static final int CROAKING = 8;
    private static final int USING_TONGUE = 9;
    private static final int SITTING = 10;
    private static final int ROARING = 11;
    private static final int SNIFFING = 12;
    private static final int EMERGING = 13;
    private static final int DIGGING = 14;

    public static void update(final Entity entity, final EntityData previousBaseFlags, final EntityData previousActions,
                              final EntityData previousTarget, final List<EntityData> data) {
        final EntityData baseFlags = entity.entityData().get(ActorDataIds.RESERVED_0);
        final EntityData actions = entity.entityData().get(ActorDataIds.RESERVED_092);
        final EntityData target = entity.entityData().get(ActorDataIds.TARGET);
        if (entity.javaType() == null || baseFlags == previousBaseFlags && actions == previousActions && target == previousTarget) {
            return;
        }

        final long before = value(previousActions);
        final long now = value(actions);
        switch (entity.javaType()) {
            case FROG -> {
                final int oldPose = frogPose(before);
                final int pose = frogPose(now);
                updatePose(entity, data, oldPose, pose);
                // Several frogs can target the same slime while only one eats it.
                final long oldPrey = oldPose == USING_TONGUE ? value(previousTarget) : 0L;
                final long prey = pose == USING_TONGUE ? value(target) : 0L;
                if (oldPrey != prey) {
                    data.add(entity.user().get(EntityTracker.class).references().update(entity, EntityReferenceTracker.Kind.FROG_TONGUE, prey));
                }
            }
            case WARDEN -> {
                updatePose(entity, data, wardenPose(before), wardenPose(now));
                if (active(now & ~before, ActorFlags.SONIC_BOOM)) {
                    PacketFactory.sendJavaEntityEvent(entity.user(), entity, EntityEvent.SONIC_CHARGE);
                }
            }
            case RAVAGER -> {
                // Java follows the stun with the roar on its own.
                if (active(now & ~before, ActorFlags.STUNNED)) {
                    PacketFactory.sendJavaEntityEvent(entity.user(), entity, EntityEvent.RAVAGER_STUNNED);
                }
            }
            case CAMEL, CAMEL_HUSK, NAUTILUS, ZOMBIE_NAUTILUS -> {
                // Java starts cooldown on a DASH update even for false. It clears the dash locally.
                if (active(now & ~before, ActorFlags.HAS_DASH_COOLDOWN)) {
                    data.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.DASH),
                            VersionedTypes.V26_4.entityDataTypes().booleanType, true));
                }
                if (entity.javaType().isOrHasParent(EntityTypes26_4.CAMEL) && baseFlags != previousBaseFlags) {
                    updateCamelPose(entity, value(previousBaseFlags), value(baseFlags), data);
                }
            }
            case GOAT -> {
                if (active(before ^ now, ActorFlags.RAM_ATTACK)) {
                    PacketFactory.sendJavaEntityEvent(entity.user(), entity, active(now, ActorFlags.RAM_ATTACK) ? EntityEvent.START_RAM : EntityEvent.END_RAM);
                }
            }
        }
    }

    private static void updateCamelPose(final Entity entity, final long before, final long now, final List<EntityData> data) {
        if (!active(before ^ now, ActorFlags.SITTING)) {
            return;
        }
        // Java uses the sign for the direction of the transition and the magnitude for its start tick.
        final boolean sitting = active(now, ActorFlags.SITTING);
        final long tick = Math.max(1L, WorldPackets.currentJavaGameTime(entity.user()));
        data.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.POSE),
                VersionedTypes.V26_4.entityDataTypes().poseType, sitting ? SITTING : STANDING));
        data.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.LAST_POSE_CHANGE_TICK),
                VersionedTypes.V26_4.entityDataTypes().longType, sitting ? -tick : tick));
    }

    private static int frogPose(final long flags) {
        if (active(flags, ActorFlags.EAT_MOB)) {
            return USING_TONGUE;
        }
        if (active(flags, ActorFlags.JUMP_GOAL_JUMP)) {
            return LONG_JUMPING;
        }
        return active(flags, ActorFlags.CROAKING) ? CROAKING : STANDING;
    }

    private static int wardenPose(final long flags) {
        if (active(flags, ActorFlags.EMERGING)) {
            return EMERGING;
        }
        if (active(flags, ActorFlags.DIGGING)) {
            return DIGGING;
        }
        if (active(flags, ActorFlags.ROARING)) {
            return ROARING;
        }
        return active(flags, ActorFlags.SNIFFING) ? SNIFFING : STANDING;
    }

    private static void updatePose(final Entity entity, final List<EntityData> data, final int before, final int now) {
        if (before != now) {
            data.add(new EntityData(entity.getJavaEntityDataIndex(EntityDataFields.POSE), VersionedTypes.V26_4.entityDataTypes().poseType, now));
        }
    }

    private static long value(final EntityData data) {
        return data != null && data.value() instanceof Long value ? value : 0L;
    }

    private static boolean active(final long flags, final ActorFlags flag) {
        // Each word stores 64 consecutive flags.
        return (flags & (1L << (flag.getValue() % Long.SIZE))) != 0;
    }

    private MobActionRewriter() {
    }

}
