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

import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockEndFlash;
import com.viaversion.viafabricplus.bedrock.render.light.BedrockEndFlash;
import com.viaversion.viafabricplus.bedrock.render.light.BedrockLightmapExtractor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EndFlashState;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EndFlashState.class)
public abstract class MixinBedrockEndFlash implements IBedrockEndFlash {

    @Shadow
    private float intensity;
    @Shadow
    private float oldIntensity;

    @Unique
    private final RandomSource viaFabricPlusBedrock$random = RandomSource.create();
    @Unique
    private BedrockEndFlash viaFabricPlusBedrock$schedule;
    @Unique
    private boolean viaFabricPlusBedrock$native;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void nativeSchedule(final long clockTime, final CallbackInfo ci) {
        final Minecraft minecraft = Minecraft.getInstance();
        this.viaFabricPlusBedrock$native = BedrockLightmapExtractor.lightingDimension(minecraft) == Dimension.END;
        if (!this.viaFabricPlusBedrock$native) {
            this.viaFabricPlusBedrock$schedule = null;
            return;
        }
        if (this.viaFabricPlusBedrock$schedule == null) {
            this.viaFabricPlusBedrock$schedule = new BedrockEndFlash(this.viaFabricPlusBedrock$random::nextFloat);
        }
        this.viaFabricPlusBedrock$schedule.tick();
        this.oldIntensity = this.intensity;
        this.intensity = this.viaFabricPlusBedrock$schedule.intensity(viaFabricPlusBedrock$dragon(minecraft));
        ci.cancel();
    }

    @Inject(method = "getIntensity", at = @At("HEAD"), cancellable = true)
    private void currentIntensity(final float partialTicks, final CallbackInfoReturnable<Float> cir) {
        if (this.viaFabricPlusBedrock$native) {
            cir.setReturnValue(this.intensity);
        }
    }

    @Override
    public BedrockEndFlash viaFabricPlusBedrock$nativeSchedule() {
        return this.viaFabricPlusBedrock$native ? this.viaFabricPlusBedrock$schedule : null;
    }

    @Unique
    private static boolean viaFabricPlusBedrock$dragon(final Minecraft minecraft) {
        if (minecraft.level == null) {
            return false;
        }
        for (final Entity entity : minecraft.level.entitiesForRendering()) {
            if (entity instanceof EnderDragon && !entity.isRemoved()) {
                return true;
            }
        }
        return false;
    }

}
