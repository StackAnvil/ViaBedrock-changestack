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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.movement;

import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalState;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalStateAccess;
import net.minecraft.world.entity.WalkAnimationState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(WalkAnimationState.class)
public abstract class MixinWalkPhysicsState implements PhysicalStateAccess.MotionAnimation {

    @Shadow
    private float speedOld;
    @Shadow
    private float speed;
    @Shadow
    private float position;
    @Shadow
    private float positionScale;

    @Override
    public void captureMotionAnimation(final PhysicalState.Builder state) {
        state.capture(Field.SPEED_OLD, this.speedOld, value -> this.speedOld = value);
        state.capture(Field.SPEED, this.speed, value -> this.speed = value);
        state.capture(Field.POSITION, this.position, value -> this.position = value);
        state.capture(Field.POSITION_SCALE, this.positionScale, value -> this.positionScale = value);
    }

    private enum Field {
        SPEED_OLD, SPEED, POSITION, POSITION_SCALE
    }

}
