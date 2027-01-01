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
package com.viaversion.viafabricplus.bedrock.movement;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class BedrockFluidPhysics {

    private BedrockFluidPhysics() {
    }

    public static float bubbleColumnY(final double motionY, final boolean descending, final boolean surface) {
        // Native InsideBubbleColumn rounds each contact before the next cell reads motion.
        final float accelerated = (float) motionY + (descending ? -0.03F : surface ? 0.1F : 0.06F);
        return descending ? Math.max(surface ? -0.9F : -0.3F, accelerated)
                : Math.min(surface ? 1.8F : 0.7F, accelerated);
    }

    public static BlockPos aboveBodyCenter(final AABB box) {
        // The native trigger calculates its center in single precision before flooring each coordinate.
        final float x = (float) box.minX + ((float) box.maxX - (float) box.minX) * 0.5F;
        final float y = (float) box.minY + ((float) box.maxY - (float) box.minY) * 0.5F;
        final float z = (float) box.minZ + ((float) box.maxZ - (float) box.minZ) * 0.5F;
        return BlockPos.containing(x, y, z).above();
    }

    public static boolean shouldCapSwimming(final double lookY, final boolean breathingInLiquid) {
        return lookY > 0 && !breathingInLiquid;
    }

    public static boolean isHeadInWater(final BlockGetter level, final Vec3 breathingPoint) {
        final BlockPos position = BlockPos.containing((float) breathingPoint.x, (float) breathingPoint.y, (float) breathingPoint.z);
        final FluidState fluid = level.getFluidState(position);
        if (!fluid.is(FluidTags.WATER)) {
            return false;
        }
        final int depth = fluid.isFalling() ? 8 : 8 - fluid.getAmount();
        return (float) breathingPoint.y < waterSurface(position.getY(), depth);
    }

    public static float waterSurface(final int blockY, final int depth) {
        final int effectiveDepth = depth < 8 ? depth + 1 : 1;
        // Native adds the block top after the depth division and offset, with float rounding at each step.
        return (float) (blockY + 1) - (effectiveDepth / 9F - 1F / 9F);
    }

    public static boolean shouldSuppressLiquidJump(final float swimAmount, final boolean swimming, final boolean headInWater) {
        return swimming && !headInWater || swimAmount > 0F && swimAmount < 1F;
    }

    public static boolean canRemainSwimmingAtSurface(final Vec3 look) {
        final float x = (float) look.x;
        final float z = (float) look.z;
        final float angle = (float) Math.acos(x * x + z * z) * Mth.RAD_TO_DEG;
        return angle <= 45F || look.y <= 0;
    }

    public static boolean canStartSwimming(final double lookY, final boolean breathingInAir, final boolean airAboveBodyCenter) {
        return lookY < 0.15F || (!breathingInAir && !airAboveBodyCenter);
    }

    /** Native lava travel queries block materials in a float-contracted body, independently of water sensing. */
    public static boolean isInLava(final BlockGetter level, final AABB body) {
        final AABB box = lavaInteractionBox(body);
        for (final BlockPos position : BlockPos.betweenClosed(Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ),
                Mth.floor(box.maxX), Mth.floor(box.maxY), Mth.floor(box.maxZ))) {
            if (level.getFluidState(position).is(FluidTags.LAVA)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns the cells whose flow pushes the body, or null when native applies no liquid push.
     * Native 1.26.60.5 0x14ad2c200 collects lava in the lava body first and lets water collect only without lava.
     */
    @Nullable
    public static CurrentContact currentContact(final BlockGetter level, final AABB body, final AABB waterBox) {
        final FluidCells lava = fluidCells(level, lavaInteractionBox(body), FluidTags.LAVA);
        if (!lava.cells().isEmpty()) {
            return lava.flowing() ? new CurrentContact(FluidTags.LAVA, lava.cells()) : null;
        }
        final FluidCells water = fluidCells(level, waterBox, FluidTags.WATER);
        return water.flowing() ? new CurrentContact(FluidTags.WATER, water.cells()) : null;
    }

    private static FluidCells fluidCells(final BlockGetter level, final AABB box, final TagKey<Fluid> fluid) {
        final int minX = Mth.floor(box.minX);
        final int minY = Mth.floor(box.minY);
        final int minZ = Mth.floor(box.minZ);
        final int maxX = Mth.floor(box.maxX);
        final int maxY = Mth.floor(box.maxY);
        final int maxZ = Mth.floor(box.maxZ);
        final List<BlockPos> cells = new ArrayList<>();
        boolean flowing = false;
        // Collector 0x14ad354e0 visits Y, then Z, then X. The float flow sum depends on this order.
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    final BlockPos position = new BlockPos(x, y, z);
                    final FluidState state = level.getFluidState(position);
                    if (!state.is(fluid)) {
                        continue;
                    }
                    cells.add(position);
                    // The push needs liquid_depth != 0 in a contacted cell or in a same-fluid outward neighbor of an edge cell.
                    flowing = flowing || !state.isSource()
                            || x == minX && isFlowing(level, position.west(), fluid) || x == maxX && isFlowing(level, position.east(), fluid)
                            || z == minZ && isFlowing(level, position.north(), fluid) || z == maxZ && isFlowing(level, position.south(), fluid);
                }
            }
        }
        return new FluidCells(cells, flowing);
    }

    private static boolean isFlowing(final BlockGetter level, final BlockPos position, final TagKey<Fluid> fluid) {
        final FluidState state = level.getFluidState(position);
        return state.is(fluid) && !state.isSource();
    }

    public static AABB lavaInteractionBox(final AABB box) {
        float minX = (float) box.minX + 0.1F;
        float maxX = (float) box.maxX - 0.1F;
        float minY = (float) box.minY + 0.4F;
        float maxY = (float) box.maxY - 0.4F;
        float minZ = (float) box.minZ + 0.1F;
        float maxZ = (float) box.maxZ - 0.1F;
        // The original helper collapses short axes at (min + max) * 0.5F before voxel iteration.
        if (minX > maxX) {
            minX = maxX = ((float) box.minX + (float) box.maxX) * 0.5F;
        }
        if (minY > maxY) {
            minY = maxY = ((float) box.minY + (float) box.maxY) * 0.5F;
        }
        if (minZ > maxZ) {
            minZ = maxZ = ((float) box.minZ + (float) box.maxZ) * 0.5F;
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    public static AABB interactionBox(final AABB box) {
        final double inset = Math.min(0.4, box.getYsize() * 0.5);
        return new AABB(box.minX, box.minY + inset, box.minZ, box.maxX, box.maxY - inset, box.maxZ);
    }

    public record CurrentContact(TagKey<Fluid> fluid, List<BlockPos> cells) {
    }

    private record FluidCells(List<BlockPos> cells, boolean flowing) {
    }

}
