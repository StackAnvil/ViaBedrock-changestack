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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.sound;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockEndFlash;
import com.viaversion.viafabricplus.bedrock.render.light.BedrockEndFlash;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.EndFlashState;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

/**
 * Plays the End flash sound where and when the native End tick plays it. Java delays a camera-following sound by 30
 * ticks; native plays LevelSoundEvent 556 at once at a fixed point 50 blocks from the player.
 */
@Mixin(ClientLevel.class)
public abstract class MixinBedrockEndFlashSound {

    // The vanilla ambient.weather.the_end_light_flash definition.
    @Unique
    private static final float VOLUME = 6.25F;
    @Unique
    private static final float MIN_PITCH = 0.8F;
    @Unique
    private static final float MAX_PITCH = 1F;

    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    public abstract EndFlashState endFlashState();

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sounds/SoundManager;playDelayed(Lnet/minecraft/client/resources/sounds/SoundInstance;I)V"))
    private void skipJavaFlashSound(final SoundManager soundManager, final SoundInstance sound, final int delay, final Operation<Void> original) {
        if (this.viaFabricPlusBedrock$schedule() == null) {
            original.call(soundManager, sound, delay);
        }
    }

    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EndFlashState;tick(J)V", shift = At.Shift.AFTER))
    private void playNativeFlashSound(final BooleanSupplier hasTimeLeft, final CallbackInfo ci) {
        final var schedule = this.viaFabricPlusBedrock$schedule();
        final var player = this.minecraft.player;
        if (schedule == null || player == null || !schedule.soundThisTick()) {
            return;
        }
        final double[] offset = schedule.soundOffset();
        final RandomSource random = player.getRandom();
        // Bedrock actor positions of a player are at eye height.
        this.minecraft.getSoundManager().play(new SimpleSoundInstance(SoundEvents.WEATHER_END_FLASH, SoundSource.WEATHER, VOLUME,
                Mth.randomBetween(random, MIN_PITCH, MAX_PITCH), random,
                player.getX() + offset[0], player.getEyeY() + offset[1], player.getZ() + offset[2]));
    }

    @Unique
    private BedrockEndFlash viaFabricPlusBedrock$schedule() {
        final EndFlashState state = this.endFlashState();
        return (Object) state instanceof IBedrockEndFlash flash ? flash.viaFabricPlusBedrock$nativeSchedule() : null;
    }

}
