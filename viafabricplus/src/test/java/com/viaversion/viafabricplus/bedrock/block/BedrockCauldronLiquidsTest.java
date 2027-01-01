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
package com.viaversion.viafabricplus.bedrock.block;

import net.minecraft.SharedConstants;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockCauldronLiquidsTest {

    private static final int JAVA_WATER = 0xFF3F76E4;
    private static final List<BlockTintSource> JAVA = List.of(new BlockTintSource() {
        @Override
        public int color(final BlockState state) {
            return JAVA_WATER;
        }

        @Override
        public int colorInWorld(final BlockState state, final BlockAndTintGetter level, final BlockPos pos) {
            return JAVA_WATER;
        }
    });

    @AfterEach
    void clear() {
        BedrockCauldronLiquids.clear();
    }

    @Test
    void nativeColorsReplaceTheJavaWaterTintOnlyAtTheirCauldron() {
        final BlockPos dyed = new BlockPos(-3, 64, 17);
        assertTrue(BedrockCauldronLiquids.store(dyed.asLong(), OptionalInt.of(0xFFB02E26)));
        final BlockTintSource tint = BedrockCauldronLiquids.tint(JAVA).getFirst();
        assertEquals(0xFFB02E26, tint.colorInWorld(null, null, dyed));
        assertEquals(JAVA_WATER, tint.colorInWorld(null, null, dyed.above()));
        // The wrapper reads colors when a section builds, so a cached wrapper sees later changes.
        assertSame(tint, BedrockCauldronLiquids.tint(JAVA).getFirst());
    }

    @Test
    void plainWaterRestoresTheJavaTintAndOnlyChangesRebuildSections() {
        final long key = new BlockPos(0, 70, 0).asLong();
        assertFalse(BedrockCauldronLiquids.store(key, OptionalInt.empty()));
        assertTrue(BedrockCauldronLiquids.store(key, OptionalInt.of(0xFF385DC6)));
        assertFalse(BedrockCauldronLiquids.store(key, OptionalInt.of(0xFF385DC6)));
        assertTrue(BedrockCauldronLiquids.store(key, OptionalInt.empty()));
        assertEquals(JAVA_WATER, BedrockCauldronLiquids.tint(JAVA).getFirst().colorInWorld(null, null, BlockPos.of(key)));
    }

    @Test
    void worldsBeforeOneTwentyMixTheOlderNativeEffectColors() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final List<MobEffectInstance> swiftness = List.of(new MobEffectInstance(MobEffects.SPEED, 3600));
        assertEquals(0xFF33EBFF, BedrockCauldronLiquids.mix(swiftness, false));
        assertEquals(0xFF7CAFC6, BedrockCauldronLiquids.mix(swiftness, true));
        // Haste has one native color, and strength II counts twice.
        final List<MobEffectInstance> mixed = List.of(new MobEffectInstance(MobEffects.HASTE, 3600),
            new MobEffectInstance(MobEffects.STRENGTH, 3600, 1));
        assertEquals(0xFFAA582D, BedrockCauldronLiquids.mix(mixed, true));
    }

}
