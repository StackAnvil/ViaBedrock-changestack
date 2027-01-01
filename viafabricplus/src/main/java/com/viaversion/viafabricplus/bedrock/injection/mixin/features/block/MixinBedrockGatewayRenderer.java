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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.block;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.blockentity.TheEndGatewayRenderer;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(TheEndGatewayRenderer.class)
public abstract class MixinBedrockGatewayRenderer {

    @Unique
    private static final int BEDROCK_BEAM_HEIGHT = 128;

    @ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getMaxY()I"))
    private int viaFabricPlusBedrock$spawnHeight(final int height) {
        return BedrockInputPermissions.isBedrockConnection() ? BEDROCK_BEAM_HEIGHT : height;
    }

    @ModifyConstant(method = "extractRenderState", constant = @Constant(doubleValue = 50D))
    private double viaFabricPlusBedrock$cooldownHeight(final double height) {
        return BedrockInputPermissions.isBedrockConnection() ? BEDROCK_BEAM_HEIGHT : height;
    }

    @ModifyArg(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/entity/TheEndGatewayBlockEntity;getSpawnPercent(F)F"))
    private float viaFabricPlusBedrock$spawnTick(final float partialTick) {
        return BedrockInputPermissions.isBedrockConnection() ? 0F : partialTick;
    }

    @ModifyArg(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/entity/TheEndGatewayBlockEntity;getCooldownPercent(F)F"))
    private float viaFabricPlusBedrock$cooldownTick(final float partialTick) {
        return BedrockInputPermissions.isBedrockConnection() ? 0F : partialTick;
    }

    @ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/entity/TheEndGatewayBlockEntity;isSpawning()Z"), require = 4)
    private boolean viaFabricPlusBedrock$preferCooldown(final boolean spawning, final TheEndGatewayBlockEntity gateway) {
        return spawning && !(gateway.isCoolingDown() && BedrockInputPermissions.isBedrockConnection());
    }

    @ModifyConstant(method = "submit", constant = @Constant(floatValue = 0.15F))
    private float viaFabricPlusBedrock$beamRadius(final float radius) {
        return BedrockInputPermissions.isBedrockConnection() ? BeaconRenderer.SOLID_BEAM_RADIUS : radius;
    }

    @ModifyConstant(method = "submit", constant = @Constant(floatValue = 0.175F))
    private float viaFabricPlusBedrock$glowRadius(final float radius) {
        return BedrockInputPermissions.isBedrockConnection() ? BeaconRenderer.BEAM_GLOW_RADIUS : radius;
    }

}
