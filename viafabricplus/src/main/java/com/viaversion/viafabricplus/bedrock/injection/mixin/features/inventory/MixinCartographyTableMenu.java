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
package com.viaversion.viafabricplus.bedrock.injection.mixin.features.inventory;

import com.viaversion.viafabricplus.bedrock.render.light.BedrockRenderingMetadata;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ItemStack;
import net.raphimc.viabedrock.protocol.rewriter.ItemDataRewriter;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CartographyTableMenu.class)
public abstract class MixinCartographyTableMenu {

    @Shadow
    @Final
    private Container container;
    @Shadow
    @Final
    private ResultContainer resultContainer;

    @Inject(method = "slotsChanged", at = @At("HEAD"), cancellable = true)
    private void preserveBedrockResult(final Container changed, final CallbackInfo ci) {
        if (!BedrockRenderingMetadata.bedrockSession()) {
            return;
        }
        if (this.viaFabricPlusBedrock$nativeItem(this.container.getItem(0))
                || this.viaFabricPlusBedrock$nativeItem(this.container.getItem(1))
                || this.viaFabricPlusBedrock$nativeItem(this.resultContainer.getItem(2))) {
            ci.cancel();
        }
    }

    @Unique
    private boolean viaFabricPlusBedrock$nativeItem(final ItemStack stack) {
        final var data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().getString(ItemDataRewriter.BEDROCK_IDENTIFIER_TAG)
                .filter(identifier -> !identifier.isEmpty()).isPresent();
    }

}
