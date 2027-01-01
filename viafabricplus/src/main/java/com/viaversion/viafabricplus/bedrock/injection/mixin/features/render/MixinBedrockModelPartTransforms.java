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

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.viaversion.viafabricplus.bedrock.render.BedrockModelTransforms;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ModelPart.class)
public abstract class MixinBedrockModelPartTransforms implements BedrockModelTransforms.Bound {

    @Unique
    private volatile Object viaFabricPlusBedrock$transformBinding;

    @Override
    public Object viaFabricPlusBedrock$transformBinding() {
        return this.viaFabricPlusBedrock$transformBinding;
    }

    @Override
    public void viaFabricPlusBedrock$transformBinding(final Object binding) {
        this.viaFabricPlusBedrock$transformBinding = binding;
    }

    @WrapMethod(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V")
    private void nativeDrawing(final PoseStack poses, final VertexConsumer vertices, final int light,
                               final int overlay, final int color, final Operation<Void> original) {
        BedrockModelTransforms.visit((ModelPart) (Object) this, poses,
                () -> original.call(poses, vertices, light, overlay, color));
    }

    @WrapMethod(method = "visit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/model/geom/ModelPart$Visitor;)V")
    private void nativeBounds(final PoseStack poses, final ModelPart.Visitor visitor, final Operation<Void> original) {
        BedrockModelTransforms.visit((ModelPart) (Object) this, poses, () -> original.call(poses, visitor));
    }

    @WrapMethod(method = "translateAndRotate")
    private void nativeTransform(final PoseStack poses, final Operation<Void> original) {
        BedrockModelTransforms.transform((ModelPart) (Object) this, poses, () -> original.call(poses));
    }

}
