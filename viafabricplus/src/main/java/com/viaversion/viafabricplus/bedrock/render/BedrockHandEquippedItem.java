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
package com.viaversion.viafabricplus.bedrock.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/**
 * Places a centered Java tool icon on the native rightItem bone. Six views of a stationary
 * Bedrock 1.26.70.3 player constrain the offset and pitch in Java model space. The scale
 * combines the hand transform with the icon enlargement before mesh submission.
 */
public final class BedrockHandEquippedItem {

    private static boolean placing;

    private BedrockHandEquippedItem() {
    }

    /** Draws the held item at the native bone, or returns false to keep Java's placement. */
    public static boolean submit(final Object model, final ArmedEntityRenderState state, final ItemStackRenderState item,
                                 final ItemStack stack, final HumanoidArm arm, final PoseStack poses,
                                 final SubmitNodeCollector collector, final int light) {
        if (!(model instanceof BedrockPlayerModel player) || arm != HumanoidArm.RIGHT || item.isEmpty()
                || state.ticksUsingItem(arm) != 0F || !handEquipped(stack)) {
            return false;
        }
        poses.pushPose();
        if (!player.translateToItemBone(arm, poses)) {
            poses.popPose();
            return false;
        }
        poses.mulPose(transform());
        placing = true;
        try {
            item.submit(poses, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
        } finally {
            placing = false;
            poses.popPose();
        }
        return true;
    }

    /** True while the native transform replaces the item model's own third-person display transform. */
    public static boolean placing() {
        return placing;
    }

    /** The native hand-equipped transform in Java model space, from the item bone to the centered item mesh. */
    static Matrix4f transform() {
        return new Matrix4f()
                .translate(0F, 0F, -.5F)
                .rotate(Axis.XP.rotationDegrees(-53F))
                .rotate(Axis.YP.rotationDegrees(90F))
                .scale(.625F * 1.5F);
    }

    private static boolean handEquipped(final ItemStack stack) {
        return stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES) || stack.is(ItemTags.PICKAXES)
                || stack.is(ItemTags.SHOVELS) || stack.is(ItemTags.HOES);
    }

}
