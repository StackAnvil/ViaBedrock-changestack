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

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.viaversion.viafabricplus.bedrock.screen.container.NativeInventoryItemShading;
import net.minecraft.client.renderer.blockentity.BannerRenderer;
import net.minecraft.world.item.DyeColor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Bedrock dyes white banner layers in its white dye color 0xF0F0F0, also used for loom patterns and shields, instead
 * of Java's 0xF9FFFE. Paired 1.26.60.5 captures show a white banner icon at a neutral (229, 229, 229), 0xF0 times
 * banner_base, and a placed one at a neutral (120, 120, 120), where Java's color leaves green and blue 6 to 8 levels
 * above red. Other dye colors are the same in both editions.
 */
@Mixin(BannerRenderer.class)
public abstract class MixinNativeBannerColor {

    @ModifyExpressionValue(method = "submitPatternLayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/ColorCollection;pick(Lnet/minecraft/world/item/DyeColor;)Ljava/lang/Object;"))
    private static Object bedrockWhite(final Object color, @Local(argsOnly = true) final DyeColor dye) {
        return dye == DyeColor.WHITE && NativeInventoryItemShading.active() ? 0xFFF0F0F0 : color;
    }

}
