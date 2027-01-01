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

import com.viaversion.viafabricplus.bedrock.render.BedrockPlayerSkins;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockEmotePlayback;
import com.viaversion.viafabricplus.bedrock.render.CustomEntityRenderStore;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MixinMinecraftSkinLifecycle {

    @Inject(method = "tick", at = @At("TAIL"))
    private void tickBedrockEmotes(final CallbackInfo ci) {
        BedrockEmotePlayback.tick();
        final Minecraft client = (Minecraft) (Object) this;
        if (client.level != null && !client.isPaused()) {
            BedrockActorState.tick();
        }
    }

    @Inject(method = "setLevel", at = @At("HEAD"))
    private void clearBedrockSkinsOnDisconnect(final ClientLevel level, final CallbackInfo ci) {
        if (level == null) {
            BedrockPlayerSkins.clear();
            CustomEntityRenderStore.clear();
            BedrockActorState.clear();
        }
    }

}
