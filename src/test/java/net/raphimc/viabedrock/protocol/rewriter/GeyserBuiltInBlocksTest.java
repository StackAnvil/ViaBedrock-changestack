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
package net.raphimc.viabedrock.protocol.rewriter;

import com.viaversion.nbt.tag.CompoundTag;
import net.raphimc.viabedrock.api.model.BedrockBlockState;
import net.raphimc.viabedrock.api.model.BlockState;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GeyserBuiltInBlocksTest {

    @Test
    void mapsGeyserBuiltInBlocksToTheirJavaStates() {
        assertEquals(BlockState.fromString("minecraft:obsidian"),
                GeyserBuiltInBlocks.javaState(BlockState.fromString("geyser_custom:obsidian")));
        // Geyser sends each mushroom face as a byte property.
        assertEquals(BlockState.fromString("minecraft:brown_mushroom_block[down=false,east=true,north=false,south=true,up=true,west=false]"),
                GeyserBuiltInBlocks.javaState(new BlockState("geyser_custom", "brown_mushroom_block",
                        Map.of("down", "0", "east", "1", "north", "0", "south", "1", "up", "1", "west", "0"))));
        assertEquals(BlockState.fromString("minecraft:test_block[mode=fail]"),
                GeyserBuiltInBlocks.javaState(new BlockState("geyser_custom", "test_block", Map.of("mode", "fail"))));
    }

    @Test
    void compilesCarrierModelsOnlyForBlocksMissingTheirJavaState() {
        final BedrockBlockState obsidian = state("geyser_custom:obsidian");
        final BedrockBlockState testInstance = state("geyser_custom:test_instance_block");
        final BedrockBlockState ruby = state("geyser_custom:ruby_ore");
        // A Java mapping without test_instance_block keeps that block on a carrier.
        final Map<BlockState, Integer> javaStates = Map.of(BlockState.fromString("minecraft:obsidian"), 1);
        assertEquals(List.of(testInstance, ruby), GeyserBuiltInBlocks.needingVisuals(List.of(obsidian, testInstance, ruby), javaStates));
        assertEquals(List.of(), GeyserBuiltInBlocks.needingVisuals(List.of(obsidian), javaStates));
    }

    @Test
    void leavesServerDefinedCustomBlocksToThePackPipeline() {
        assertNull(GeyserBuiltInBlocks.javaState(BlockState.fromString("geyser_custom:ruby_ore")));
        assertNull(GeyserBuiltInBlocks.javaState(BlockState.fromString("server:obsidian")));
    }

    private static BedrockBlockState state(final String name) {
        final CompoundTag tag = new CompoundTag();
        tag.putString("name", name);
        tag.put("states", new CompoundTag());
        return BedrockBlockState.fromNbt(tag);
    }

}
