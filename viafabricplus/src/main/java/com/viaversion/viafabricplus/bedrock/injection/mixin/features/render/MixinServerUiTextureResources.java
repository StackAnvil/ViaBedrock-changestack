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

import com.viaversion.viafabricplus.bedrock.render.BedrockServerUiTextures;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.FallbackResourceManager;
import net.minecraft.server.packs.resources.Resource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Resolves native UI images from accepted sources where every texture and UI lookup reads one namespace's packs. */
@Mixin(FallbackResourceManager.class)
public abstract class MixinServerUiTextureResources {

    @Shadow
    @Final
    private PackType type;
    @Unique
    private final BedrockServerUiTextures viaFabricPlusBedrock$uiTextures = new BedrockServerUiTextures();

    @Inject(method = "getResource", at = @At("RETURN"), cancellable = true)
    private void resolveSharedUiTexture(final Identifier id, final CallbackInfoReturnable<Optional<Resource>> cir) {
        if (this.type != PackType.CLIENT_RESOURCES) {
            return;
        }
        final Optional<Resource> found = cir.getReturnValue();
        final Optional<Resource> resolved = this.viaFabricPlusBedrock$uiTextures.lookup(id, found, (FallbackResourceManager) (Object) this);
        if (resolved != found) {
            cir.setReturnValue(resolved);
        }
    }

}
