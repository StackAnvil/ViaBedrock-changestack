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

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import net.minecraft.client.Minecraft;
import net.minecraft.network.PacketProcessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MixinMinecraftPacketDispatch {

    @Unique
    private PacketProcessor viaFabricPlusBedrock$deferredPackets;

    @Inject(method = "runTick", at = @At("HEAD"), require = 1)
    private void beginPacketFrame(final boolean tick, final CallbackInfo ci) {
        this.viaFabricPlusBedrock$deferredPackets = null;
    }

    @WrapOperation(method = "runTick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/network/PacketProcessor;processQueuedPackets()V"), require = 1)
    private void admitBedrockPacketsAfterPhysics(final PacketProcessor processor, final Operation<Void> original) {
        final Minecraft client = (Minecraft) (Object) this;
        if (client.level != null && client.player != null && BedrockInputPermissions.isBedrockConnection()) {
            // Native runEvents follows the whole tick group, including catch-up ticks.
            this.viaFabricPlusBedrock$deferredPackets = processor;
        } else {
            original.call(processor);
        }
    }

    @Inject(method = "runTick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/extract/LevelExtractor;collectPerFrameMainThreadGizmos()Lnet/minecraft/gizmos/Gizmos$TemporaryCollection;"), require = 1)
    private void processBedrockPacketsBeforeRendering(final boolean tick, final CallbackInfo ci) {
        final PacketProcessor processor = this.viaFabricPlusBedrock$deferredPackets;
        this.viaFabricPlusBedrock$deferredPackets = null;
        if (processor != null) {
            processor.processQueuedPackets();
        }
    }

}
