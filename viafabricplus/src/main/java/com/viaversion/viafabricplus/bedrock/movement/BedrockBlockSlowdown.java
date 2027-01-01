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

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Native block slowdowns of a walking local player. */
public final class BedrockBlockSlowdown {

    /**
     * Native soul sand scales the ground input impulse and keeps the motion it already has. From rest, 1.26.60.5 moves
     * 0.0533110 blocks in the first tick where stone gives 0.098, and coasts with the plain 0.546 ground friction after
     * a release. The factor reproduces paired runs with no effect, Speed II and Slowness II in every tick.
     */
    public static final float SOUL_SAND_GROUND_SPEED = 0.543991F;
    /** Native 1.26.60.5 adds this float to the feet height before it floors the ground block (0x146d0b720). */
    private static final float GROUND_DEPTH = -0.1F;
    private static final double INSIDE_DEFLATION = 1.0E-5F;

    private BedrockBlockSlowdown() {
    }

    /** Applies the soul sand factor to the ground impulse. Air ticks and Soul Speed boots keep the full impulse. */
    public static float groundSpeed(final float speed, final boolean onGround, final boolean soulSandBelow, final boolean soulSpeed) {
        return onGround && soulSandBelow && !soulSpeed ? speed * SOUL_SAND_GROUND_SPEED : speed;
    }

    public static float groundSpeed(final LocalPlayer player, final float speed) {
        if (!player.onGround()) {
            return speed;
        }
        final boolean soulSand = player.level().getBlockState(groundPos(player.getX(), player.getY(), player.getZ())).is(Blocks.SOUL_SAND);
        if (!soulSand) {
            return speed;
        }
        final var enchantment = player.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SOUL_SPEED);
        final boolean soulSpeed = EnchantmentHelper.getItemEnchantmentLevel(enchantment, player.getItemBySlot(EquipmentSlot.FEET)) > 0;
        return groundSpeed(speed, true, true, soulSpeed);
    }

    /**
     * The block whose friction and soul sand factor apply to a walking player. Native takes the block 0.1 below the
     * feet under the player's center, and air there counts as the default 0.6 friction. Java takes the block 0.5 below
     * the supporting block, so a bottom slab, closed trapdoor or repeater on ice slid with ice friction, and a player
     * whose center was past an ice edge kept the ice friction.
     */
    public static BlockPos groundPos(final double x, final double feetY, final double z) {
        return BlockPos.containing(x, (float) feetY + GROUND_DEPTH, z);
    }

    /**
     * Native sticks a player in cobweb, sweet berry bush and powder snow only while its box after the move overlaps the
     * block. Java also checks the swept path and so keeps the player stuck one tick after leaving the block. For powder
     * snow, Java additionally requires the block at the player's feet position and so sticks one tick late on entry.
     */
    public static boolean touches(final AABB box, final BlockPos pos) {
        return box.deflate(INSIDE_DEFLATION).intersects(new AABB(pos));
    }

}
