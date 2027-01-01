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

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.Lighting;
import com.viaversion.viafabricplus.bedrock.screen.container.NativeInventoryBlockIcon;
import com.viaversion.viafabricplus.bedrock.screen.container.NativeInventoryItemShading;
import net.minecraft.client.gui.render.GuiItemAtlas;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Shades block items in the GUI item atlas like native UI items, with the block face shades for dedicated block shapes;
 * see {@link NativeInventoryItemShading}.
 */
@Mixin(GuiItemAtlas.class)
public abstract class MixinNativeGuiItemShading {

    @WrapOperation(method = "drawToSlot", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/platform/Lighting;setupFor(Lcom/mojang/blaze3d/platform/Lighting$Entry;)V"))
    private void shadeLikeNative(final Lighting lighting, final Lighting.Entry entry, final Operation<Void> original,
                                 @Local(argsOnly = true) final ItemStackRenderState item) {
        final var layers = ((ItemStackRenderStateAccess) item).viaFabricPlusBedrock$layers();
        final var layer = layers.length == 0 ? null : (ItemLayerRenderStateAccess) (Object) layers[0];
        final var transform = layer == null ? null : layer.viaFabricPlusBedrock$itemTransform();
        if (entry == Lighting.Entry.ITEMS_FLAT && NativeInventoryItemShading.active()) {
            // Front-lit models: flat sprites, and the shield mesh that ViaBedrock draws like the unlit ui_shield.
            NativeInventoryItemShading.setupUnlit();
            return;
        }
        final boolean blockShaded = layer != null && NativeInventoryBlockIcon.blockShaded(layer.viaFabricPlusBedrock$quads());
        if (entry != Lighting.Entry.ITEMS_3D || transform == null || !NativeInventoryItemShading.active()
                || !NativeInventoryItemShading.setup(transform.rotation(), blockShaded)) {
            original.call(lighting, entry);
            return;
        }
        NativeInventoryItemShading.setFaceShadeOverrides(blockShaded);
    }

    @Inject(method = "drawToSlot", at = @At("RETURN"))
    private void endFaceShadeOverrides(final CallbackInfo ci) {
        NativeInventoryItemShading.setFaceShadeOverrides(false);
    }

}
