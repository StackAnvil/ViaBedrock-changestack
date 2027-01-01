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
import com.viaversion.viafabricplus.bedrock.render.BedrockJavaHeldItemModel;
import java.util.List;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemModelResolver.class)
public abstract class MixinBedrockJavaHeldItemModel {

    @ModifyExpressionValue(method = "appendItemLayers", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/item/ItemStack;get(Lnet/minecraft/core/component/DataComponentType;)Ljava/lang/Object;",
        ordinal = 0), require = 1)
    private Object bedrockItemModel(final Object model, @Local(argsOnly = true) final ItemStack stack,
                                    @Local(argsOnly = true) final ItemDisplayContext context) {
        if (!(model instanceof Identifier id) || !id.getNamespace().equals("viabedrock")) {
            return model;
        }
        final var data = context == ItemDisplayContext.GUI ? stack.get(DataComponents.CUSTOM_MODEL_DATA) : null;
        return BedrockJavaHeldItemModel.select(id, BuiltInRegistries.ITEM.getKey(stack.getItem()),
            stack.getPrototype().get(DataComponents.ITEM_MODEL), context, data == null ? List.of() : data.strings());
    }

}
