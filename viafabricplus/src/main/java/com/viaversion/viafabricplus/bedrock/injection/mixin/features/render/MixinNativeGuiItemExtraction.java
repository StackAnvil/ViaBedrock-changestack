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
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockGuiItemStyle;
import com.viaversion.viafabricplus.bedrock.screen.container.NativeInventoryItemStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GuiGraphicsExtractor.class)
public abstract class MixinNativeGuiItemExtraction implements IBedrockGuiItemStyle {

    @Unique
    private NativeInventoryItemStyle nativeItemStyle = NativeInventoryItemStyle.NORMAL;

    @Override
    public NativeInventoryItemStyle viaFabricPlusBedrock$itemStyle() {
        return this.nativeItemStyle;
    }

    @Override
    public void viaFabricPlusBedrock$itemStyle(final NativeInventoryItemStyle style) {
        this.nativeItemStyle = style;
    }

    @WrapOperation(method = "item(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;III)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/state/gui/GuiRenderState;addItem(Lnet/minecraft/client/renderer/state/gui/GuiItemRenderState;)V"))
    private void captureStyle(final GuiRenderState gui, final GuiItemRenderState item, final Operation<Void> original) {
        ((IBedrockGuiItemStyle) (Object) item).viaFabricPlusBedrock$itemStyle(this.nativeItemStyle);
        original.call(gui, item);
    }

}
