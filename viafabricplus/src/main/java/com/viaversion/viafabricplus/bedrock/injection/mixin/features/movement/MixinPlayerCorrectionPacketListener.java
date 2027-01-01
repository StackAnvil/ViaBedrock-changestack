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

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.viaversion.viafabricplus.bedrock.input.BedrockPlayerCorrections;
import com.viaversion.viafabricplus.bedrock.input.BedrockPhysicalReplay;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.raphimc.viabedrock.api.model.PlayerCorrection;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.Set;

@Mixin(ClientPacketListener.class)
public abstract class MixinPlayerCorrectionPacketListener {

    @Unique
    private boolean viaFabricPlusBedrock$playerCorrection;
    @Unique
    private boolean viaFabricPlusBedrock$historicalTeleport;
    @Unique
    private boolean viaFabricPlusBedrock$vehicleCorrection;

    @WrapMethod(method = "handleMovePlayer")
    private void queuePlayerCorrection(final ClientboundPlayerPositionPacket packet, final Operation<Void> original) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            original.call(packet);
            return;
        }
        final Minecraft client = Minecraft.getInstance();
        PacketUtils.ensureRunningOnSameThread(packet, (ClientPacketListener) (Object) this, client.packetProcessor());
        final PlayerCorrection correction = client.getConnection() == (Object) this ? BedrockPlayerCorrections.consumePlayer(packet.id()) : null;
        final boolean paired = correction != null;
        final boolean previous = this.viaFabricPlusBedrock$playerCorrection;
        final boolean previousTeleport = this.viaFabricPlusBedrock$historicalTeleport;
        this.viaFabricPlusBedrock$playerCorrection = paired;
        this.viaFabricPlusBedrock$historicalTeleport = paired && correction.teleport();
        try {
            original.call(packet);
        } finally {
            this.viaFabricPlusBedrock$playerCorrection = previous;
            this.viaFabricPlusBedrock$historicalTeleport = previousTeleport;
        }
        if (!paired && client.getConnection() == (Object) this && BedrockInputPermissions.isBedrockConnection()) {
            BedrockPhysicalReplay.teleport(packet.id());
        }
    }

    @WrapOperation(method = "handleMovePlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;setValuesFromPositionPacket(Lnet/minecraft/world/entity/PositionMoveRotation;Ljava/util/Set;Lnet/minecraft/world/entity/Entity;Z)Z"))
    private boolean deferPlayerTransform(final PositionMoveRotation change, final Set<Relative> relatives, final Entity entity,
                                         final boolean teleport, final Operation<Boolean> original) {
        if (this.viaFabricPlusBedrock$historicalTeleport) {
            // History replay places the body; the teleport still turns the live view at once.
            final var absolute = PositionMoveRotation.calculateAbsolute(PositionMoveRotation.of(entity), change, relatives);
            entity.setYRot(absolute.yRot());
            entity.setXRot(absolute.xRot());
            entity.yRotO = entity.getYRot();
            entity.xRotO = entity.getXRot();
        }
        return !this.viaFabricPlusBedrock$playerCorrection && original.call(change, relatives, entity, teleport);
    }

    @Inject(method = "handleUpdateAttributes", at = @At("TAIL"))
    private void placeLocalAttributesAtTheirServerTick(final ClientboundUpdateAttributesPacket packet, final CallbackInfo ci) {
        if (Minecraft.getInstance().getConnection() == (Object) this && BedrockInputPermissions.isBedrockConnection()) {
            BedrockPhysicalReplay.attributes(packet);
        }
    }

    @Inject(method = "handleUpdateMobEffect", at = @At("TAIL"))
    private void placeLocalEffectAtItsServerTick(final ClientboundUpdateMobEffectPacket packet, final CallbackInfo ci) {
        if (Minecraft.getInstance().getConnection() == (Object) this && BedrockInputPermissions.isBedrockConnection()) {
            BedrockPhysicalReplay.update(packet.getEntityId(), player -> {
                // The same instance as the vanilla handler creates.
                final MobEffectInstance effect = new MobEffectInstance(packet.getEffect(), packet.getEffectDurationTicks(),
                        packet.getEffectAmplifier(), packet.isEffectAmbient(), packet.isEffectVisible(), packet.effectShowsIcon(), null);
                if (!packet.shouldBlend()) {
                    effect.skipBlending();
                }
                player.forceAddEffect(effect, null);
            });
        }
    }

    @Inject(method = "handleRemoveMobEffect", at = @At("TAIL"))
    private void placeLocalEffectRemovalAtItsServerTick(final ClientboundRemoveMobEffectPacket packet, final CallbackInfo ci) {
        if (Minecraft.getInstance().getConnection() == (Object) this && BedrockInputPermissions.isBedrockConnection()) {
            BedrockPhysicalReplay.update(packet.entityId(), player -> player.removeEffectNoUpdate(packet.effect()));
        }
    }

    @WrapMethod(method = "handleMoveVehicle")
    private void queueVehicleCorrection(final ClientboundMoveVehiclePacket packet, final Operation<Void> original) {
        if (!BedrockInputPermissions.isBedrockConnection()) {
            original.call(packet);
            return;
        }
        final Minecraft client = Minecraft.getInstance();
        PacketUtils.ensureRunningOnSameThread(packet, (ClientPacketListener) (Object) this, client.packetProcessor());
        final boolean paired = client.getConnection() == (Object) this && BedrockPlayerCorrections.consumeVehicle(packet);
        final boolean previous = this.viaFabricPlusBedrock$vehicleCorrection;
        this.viaFabricPlusBedrock$vehicleCorrection = paired;
        try {
            original.call(packet);
        } finally {
            this.viaFabricPlusBedrock$vehicleCorrection = previous;
        }
        if (!paired && client.getConnection() == (Object) this && BedrockInputPermissions.isBedrockConnection()) {
            BedrockPhysicalReplay.clear();
        }
    }

    @WrapWithCondition(method = "handleMoveVehicle", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;absSnapTo(DDDFF)V"))
    private boolean deferVehicleTransform(final Entity actor, final double x, final double y, final double z, final float yaw, final float pitch) {
        return !this.viaFabricPlusBedrock$vehicleCorrection;
    }

    @WrapWithCondition(method = "handleMoveVehicle", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/InterpolationHandler;cancel()V"))
    private boolean preserveVehicleInterpolation(final InterpolationHandler interpolation) {
        return !this.viaFabricPlusBedrock$vehicleCorrection;
    }

}
