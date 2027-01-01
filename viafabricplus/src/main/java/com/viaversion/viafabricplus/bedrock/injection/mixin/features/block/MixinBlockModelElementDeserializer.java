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

import com.google.gson.JsonObject;
import com.viaversion.viafabricplus.bedrock.block.BedrockBlockModelBounds;
import net.minecraft.client.resources.model.cuboid.CuboidRotation;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.client.resources.model.cuboid.CuboidModelElement$Deserializer")
public abstract class MixinBlockModelElementDeserializer {

    @Inject(method = "getPosition", at = @At("HEAD"), cancellable = true)
    private static void readNativePosition(final JsonObject element, final String key, final CallbackInfoReturnable<Vector3f> cir) {
        final Vector3f position = BedrockBlockModelBounds.position(element, key);
        if (position != null) {
            cir.setReturnValue(position);
        }
    }

    @Inject(method = "getRotation", at = @At("RETURN"), cancellable = true)
    private void readNativeTransform(final JsonObject element, final CallbackInfoReturnable<CuboidRotation> cir) {
        cir.setReturnValue(BedrockBlockModelBounds.rotation(element, cir.getReturnValue()));
    }

}
