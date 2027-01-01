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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.particle;

import com.viaversion.viafabricplus.bedrock.appearance.BedrockSquidInk;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SimpleAnimatedParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.SquidInkParticle;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SquidInkParticle.class)
public abstract class MixinSquidInkParticle extends SimpleAnimatedParticle implements BedrockSquidInk.Particle {

    @Unique
    private BedrockSquidInk.Motion bedrockMotion;

    protected MixinSquidInkParticle(final ClientLevel level, final double x, final double y, final double z,
                                    final SpriteSet sprites, final float gravity) {
        super(level, x, y, z, sprites, gravity);
    }

    @Override
    public void viaFabricPlusBedrock$setInkMotion(final BedrockSquidInk.Motion motion) {
        this.bedrockMotion = motion;
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void tickBedrockInk(final CallbackInfo ci) {
        if (this.bedrockMotion == null) {
            return;
        }
        final var delta = this.bedrockMotion.advance(this.level, new Vec3(this.x, this.y, this.z));
        this.setParticleSpeed(delta.x, delta.y, delta.z);
        // Keep sprite animation and aging, but skip Java's extra gravity check against the current block.
        super.tick();
        ci.cancel();
    }

}
