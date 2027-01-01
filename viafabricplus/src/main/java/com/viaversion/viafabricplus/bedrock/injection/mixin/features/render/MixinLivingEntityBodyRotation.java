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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.render;

import com.viaversion.viafabricplus.bedrock.movement.RemotePlayerInterpolationHandler;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import com.viaversion.viafabricplus.bedrock.render.BlockSeatPayload;
import com.viaversion.viafabricplus.bedrock.render.SpawnBodyYawPayload;
import net.pistonmaster.stackanvil.actors.BedrockPlayerBodyRotation;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityBodyRotation implements SpawnBodyYawPayload.BodyControl {

    @Unique
    private BedrockPlayerBodyRotation nativeBodyRotation;
    @Unique
    private boolean explicitBodyYaw;

    @Override
    public void viaFabricPlusBedrock$initializeBodyYaw() {
        this.explicitBodyYaw = true;
    }

    @Override
    public boolean viaFabricPlusBedrock$hasSpawnBodyYaw() {
        return this.explicitBodyYaw;
    }

    @Inject(method = "tickHeadTurn", at = @At("HEAD"), cancellable = true)
    private void nativePlayerBodyRotation(final float javaTarget, final CallbackInfo ci) {
        if (!((Object) this instanceof RemotePlayer player)) {
            return;
        }
        if (this.nativeBodyRotation == null) {
            this.nativeBodyRotation = new BedrockPlayerBodyRotation();
        }
        final boolean nativeActor = BedrockActorState.state(player.getUUID()) != null;
        final float body = this.nativeBodyRotation.beginTick(nativeActor && !this.explicitBodyYaw, player.yBodyRot);
        if (nativeActor) {
            final var interpolation = player.getInterpolation() instanceof RemotePlayerInterpolationHandler handler ? handler : null;
            final var displacement = interpolation == null ? null : interpolation.bodyDisplacement();
            if (body != player.yBodyRot) {
                player.yBodyRotO = body;
            }
            player.yBodyRot = BedrockPlayerBodyRotation.tick(body, player.getYRot(),
                    displacement == null ? (float) player.getX() - (float) player.xo : displacement.x(),
                    displacement == null ? (float) player.getZ() - (float) player.zo : displacement.z(),
                    player.getSwingAnimation(1F) > 0F, player.isPassenger() || BlockSeatPayload.seated(player));
            if (interpolation != null) {
                interpolation.finishBodyTick();
            }
            ci.cancel();
        }
    }

}
