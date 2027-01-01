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
import com.viaversion.viafabricplus.bedrock.screen.container.NativeInventoryBlockIcon;
import com.viaversion.viafabricplus.bedrock.screen.container.NativeInventoryIconMipmap;
import com.viaversion.viafabricplus.bedrock.screen.container.NativeInventoryItemShading;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiViewport;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Turns full block icon tops in GUI slots like native UI items, draws light-emitting blocks unshaded (see
 * {@link NativeInventoryBlockIcon}), and mipmaps minified faces (see {@link NativeInventoryIconMipmap}).
 */
@Mixin(CuboidItemModelWrapper.class)
public abstract class MixinNativeGuiBlockIcon {

    @WrapOperation(method = "update", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState$LayerRenderState;setQuads(Lnet/minecraft/client/resources/model/geometry/ItemQuads;)V"))
    private void turnNativeTop(final ItemStackRenderState.LayerRenderState layer, final ItemQuads quads, final Operation<Void> original,
                               @Local(argsOnly = true) final ItemStack stack, @Local(argsOnly = true) final ItemDisplayContext context) {
        final var transform = ((ItemLayerRenderStateAccess) (Object) layer).viaFabricPlusBedrock$itemTransform();
        if (context != ItemDisplayContext.GUI || transform == null || !NativeInventoryItemShading.active()) {
            original.call(layer, quads);
            return;
        }
        // Front lighting draws through NativeInventoryItemShading's unlit setup.
        if (NativeInventoryBlockIcon.unshaded(stack.getItem())) {
            layer.setUsesBlockLight(false);
        }
        final ItemQuads nativeQuads = NativeInventoryBlockIcon.quads(stack.getItem(), transform.rotation(), quads);
        // Mipmapped faces use their own textures, which the glint render types cannot sample.
        final ItemQuads drawn = stack.hasFoil() ? nativeQuads : NativeInventoryIconMipmap.quads(transform,
                ((ItemLayerRenderStateAccess) (Object) layer).viaFabricPlusBedrock$localTransform(), NativeUiViewport.current().scale(), nativeQuads);
        NativeInventoryBlockIcon.keepBlockShading(nativeQuads, drawn);
        original.call(layer, drawn);
    }

}
