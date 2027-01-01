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

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.api.model.NativeActorBoundsMessage;
import net.raphimc.viabedrock.api.model.NativeMovementSources;
import net.pistonmaster.stackanvil.movement.CollisionContact;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;

/** Native cat variables advance on actor ticks, independently of render sampling. */
public final class BedrockCatAnimation {

    private UUID lifetime;
    private float body;
    private float previousBody;
    private float tail;
    private float previousTail;

    public void tick(final NativeActorMessage.Snapshot snapshot) {
        if (!this.accept(snapshot)) {
            return;
        }
        this.previousBody = this.body;
        this.previousTail = this.tail;
        if (snapshot.flags().contains(ActorFlags.RESTING)) {
            this.body = Math.min(this.body + .15F, 1F);
            this.tail = Math.min(this.tail + .08F, 1F);
        } else {
            this.body = Math.max(this.body - .22F, 0F);
            this.tail = Math.max(this.tail - .13F, 0F);
        }
    }

    public Map<String, Float> variables(final NativeActorMessage.Snapshot snapshot, final float partial,
                                         final boolean lieOnPlayer) {
        if (!this.accept(snapshot)) {
            return Map.of();
        }
        return Map.of("state", state(snapshot.flags()),
                "liedownamount", this.previousBody + (this.body - this.previousBody) * partial,
                "liedownamounttail", this.previousTail + (this.tail - this.previousTail) * partial,
                "lieonplayer", lieOnPlayer ? 1F : 0F);
    }

    public static CollisionContact.Box playerSearchBounds(final Position3f position,
            final NativeActorMessage.Snapshot snapshot, final NativeActorBoundsMessage dimensions) {
        if (dimensions == null || !dimensions.uuid().equals(snapshot.uuid()) || !dimensions.lifetime().equals(snapshot.lifetime())) {
            throw new IllegalArgumentException("Native cat physical dimensions are unavailable");
        }
        final var box = NativeMovementSources.bounds(position,
                NativeActorBoundsMessage.scaledDimension(dimensions.width(), snapshot.scale()),
                NativeActorBoundsMessage.scaledDimension(dimensions.height(), snapshot.scale()), 0F);
        return new CollisionContact.Box(box.minX() - 2F, box.minY() - 2F, box.minZ() - 2F,
                box.maxX() + 2F, box.maxY() + 2F, box.maxZ() + 2F);
    }

    static float state(final Set<ActorFlags> flags) {
        if (flags.contains(ActorFlags.SNEAKING)) {
            return 0F;
        }
        if (flags.contains(ActorFlags.SPRINTING)) {
            return 1F;
        }
        if (flags.contains(ActorFlags.SITTING)) {
            return 2F;
        }
        return flags.contains(ActorFlags.RESTING) ? 4F : 3F;
    }

    private boolean accept(final NativeActorMessage.Snapshot snapshot) {
        final UUID lifetime = snapshot != null && snapshot.identifier().equals("minecraft:cat") ? snapshot.lifetime() : null;
        if (!Objects.equals(this.lifetime, lifetime)) {
            this.lifetime = lifetime;
            this.body = this.previousBody = this.tail = this.previousTail = 0F;
        }
        return lifetime != null;
    }

}
