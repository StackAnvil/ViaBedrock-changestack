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
package net.raphimc.viabedrock.protocol.data;

import com.viaversion.nbt.io.NBTIO;
import com.viaversion.nbt.limiter.TagLimiter;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.FloatTag;
import com.viaversion.nbt.tag.IntArrayTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import org.junit.jupiter.api.Test;

import java.io.DataInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;

import static org.junit.jupiter.api.Assertions.*;

class CollisionShapeDataTest {

    @Test
    void collisionShapeTableHasConsistentStateAndBoxIndices() throws Exception {
        final CompoundTag root = load();
        final int[] stateIds = ((IntArrayTag) root.get("state_ids")).getValue();
        final int[] boxStarts = ((IntArrayTag) root.get("box_starts")).getValue();
        final ListTag<?> boxes = (ListTag<?>) root.get("boxes");

        assertEquals(stateIds.length + 1, boxStarts.length);
        assertEquals(0, boxStarts[0]);
        assertEquals(boxes.size(), boxStarts[boxStarts.length - 1] * 6);
        assertEquals(0, boxes.size() % 6);
        for (int i = 1; i < stateIds.length; i++) {
            assertTrue(stateIds[i] > stateIds[i - 1], "state ids must be ascending");
        }
        for (int i = 1; i < boxStarts.length; i++) {
            assertTrue(boxStarts[i] >= boxStarts[i - 1], "box starts must be ascending");
        }
    }

    @Test
    void collisionShapeTableMatchesRepresentativeJavaStates() throws Exception {
        final CompoundTag root = load();
        final JsonArray states;
        try (var input = CollisionShapeDataTest.class.getResourceAsStream("/assets/viabedrock/data/java/via_mappings.json")) {
            assertNotNull(input);
            states = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("blockstates");
        }
        assertEquals(states.size(), ((IntArrayTag) root.get("state_ids")).getValue().length);
        assertArrayEquals(new float[]{0F, 0F, 0F, 1F, 1F, 1F}, boxes(root, states, "stone"), 0F);
        assertArrayEquals(new float[]{0F, 0.5F, 0F, 1F, 1F, 1F}, boxes(root, states, "stone_slab[type=top,waterlogged=false]"), 0F);
        assertArrayEquals(new float[]{0F, 0F, 0F, 1F, 0.5F, 1F}, boxes(root, states, "stone_slab[type=bottom,waterlogged=false]"), 0F);
        assertArrayEquals(new float[]{0F, 0F, 0F, 1F, 0.125F, 1F}, boxes(root, states, "snow[layers=2]"), 0F);
        assertArrayEquals(new float[]{0.375F, 0F, 0.375F, 0.625F, 1.5F, 0.625F},
                boxes(root, states, "oak_fence[east=false,north=false,south=false,waterlogged=false,west=false]"), 0F);
    }

    private static CompoundTag load() throws Exception {
        try (var input = CollisionShapeDataTest.class.getResourceAsStream("/assets/viabedrock/data/java/collision_shapes.nbt")) {
            assertNotNull(input, "collision_shapes.nbt");
            try (var data = new DataInputStream(new GZIPInputStream(input))) {
                return NBTIO.readTag(data, TagLimiter.noop(), true, CompoundTag.class);
            }
        }
    }

    private static float[] boxes(final CompoundTag root, final JsonArray states, final String state) {
        final int stateId = states.asList().indexOf(new JsonPrimitive(state));
        assertTrue(stateId >= 0, state);
        final int[] stateIds = ((IntArrayTag) root.get("state_ids")).getValue();
        final int[] boxStarts = ((IntArrayTag) root.get("box_starts")).getValue();
        final ListTag<?> boxes = (ListTag<?>) root.get("boxes");
        final int index = Arrays.binarySearch(stateIds, stateId);
        assertTrue(index >= 0, "state " + stateId);
        final int start = boxStarts[index];
        final int end = boxStarts[index + 1];
        final float[] result = new float[(end - start) * 6];
        for (int i = 0; i < result.length; i++) {
            result[i] = ((FloatTag) boxes.get(start * 6 + i)).asFloat();
        }
        return result;
    }

}
