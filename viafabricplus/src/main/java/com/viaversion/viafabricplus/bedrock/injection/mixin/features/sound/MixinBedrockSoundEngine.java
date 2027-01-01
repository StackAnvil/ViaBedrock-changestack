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

import com.viaversion.viafabricplus.bedrock.appearance.BedrockSoundPlayback;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockSoundEngine;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SoundEngine.class)
public abstract class MixinBedrockSoundEngine implements IBedrockSoundEngine {

    @Accessor("loaded")
    public abstract boolean viaFabricPlusBedrock$isLoaded();

    @Accessor("channelAccess")
    public abstract ChannelAccess viaFabricPlusBedrock$channels();

    @Invoker("calculateVolume")
    public abstract float viaFabricPlusBedrock$categoryGain(float volume, SoundSource source);

    @Inject(method = "stopAll", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sounds/ChannelAccess;clear()V", shift = At.Shift.AFTER))
    private void clearBedrockBuffers(final CallbackInfo ci) {
        BedrockSoundPlayback.cleared((SoundEngine) (Object) this);
    }

    @Inject(method = "emergencyShutdown", at = @At("TAIL"))
    private void abandonBedrockBuffers(final CallbackInfo ci) {
        BedrockSoundPlayback.abandoned((SoundEngine) (Object) this);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void tickBedrockSounds(final boolean paused, final CallbackInfo ci) {
        BedrockSoundPlayback.tick((SoundEngine) (Object) this);
    }

    @Inject(method = "pauseAllExcept", at = @At("TAIL"))
    private void pauseBedrockSounds(final SoundSource[] except, final CallbackInfo ci) {
        BedrockSoundPlayback.pause((SoundEngine) (Object) this, except);
    }

    @Inject(method = "resume", at = @At("TAIL"))
    private void resumeBedrockSounds(final CallbackInfo ci) {
        BedrockSoundPlayback.resume((SoundEngine) (Object) this);
    }

}
