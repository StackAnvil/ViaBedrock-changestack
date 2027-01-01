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
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(LivingEntity.SwingState.class)
public abstract class MixinSwingPhysicsState implements PhysicalStateAccess.MotionAnimation {

    @Shadow
    private LivingEntity.SwingDescription currentSwing;
    @Shadow
    private int ticks;
    @Shadow
    private float oldAnimation;
    @Shadow
    private float animation;

    @Override
    public void captureMotionAnimation(final PhysicalState.Builder state) {
        state.capture(Field.CURRENT_SWING, this.currentSwing, value -> this.currentSwing = value);
        state.capture(Field.TICKS, this.ticks, value -> this.ticks = value);
        state.capture(Field.OLD_ANIMATION, this.oldAnimation, value -> this.oldAnimation = value);
        state.capture(Field.ANIMATION, this.animation, value -> this.animation = value);
    }

    private enum Field {
        CURRENT_SWING, TICKS, OLD_ANIMATION, ANIMATION
    }

}
