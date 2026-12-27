/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.rewriter;

import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.data.enums.java.EntityEvent;
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;
import net.raphimc.viabedrock.protocol.storage.EntityReferenceTracker;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;

import java.util.List;

/** Bedrock advertises persistent actions. Java uses poses for some and one-shot events for others. */
public final class MobActionRewriter {

    private static final int STANDING = 0;
    private static final int LONG_JUMPING = 6;
    private static final int CROAKING = 8;
    private static final int USING_TONGUE = 9;
    private static final int ROARING = 11;
    private static final int SNIFFING = 12;
    private static final int EMERGING = 13;
    private static final int DIGGING = 14;

    public static void update(final Entity entity, final EntityData previousFlags, final EntityData previousTarget, final List<EntityData> data) {
        final EntityData flags = entity.entityData().get(ActorDataIds.RESERVED_092);
        final EntityData target = entity.entityData().get(ActorDataIds.TARGET);
        if (entity.javaType() == null || flags == previousFlags && target == previousTarget) {
            return;
        }

        final long before = value(previousFlags);
        final long now = value(flags);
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
            case GOAT -> {
                if (active(before ^ now, ActorFlags.RAM_ATTACK)) {
                    PacketFactory.sendJavaEntityEvent(entity.user(), entity, active(now, ActorFlags.RAM_ATTACK) ? EntityEvent.START_RAM : EntityEvent.END_RAM);
                }
            }
        }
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
        // These actions all reside in the second 64-bit flags field.
        return (flags & (1L << (flag.getValue() - Long.SIZE))) != 0;
    }

    private MobActionRewriter() {
    }

}
