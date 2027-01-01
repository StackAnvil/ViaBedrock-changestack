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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.minecraft.BlockPosition;
import net.raphimc.viabedrock.api.model.BlockState;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConnectedBlockShapesTest {

    private static final BlockPosition CENTER = new BlockPosition(0, 64, 0);
    private static final BlockState AIR = BlockState.fromString("minecraft:air");
    private final Map<BlockPosition, BlockState> blocks = new HashMap<>();

    @Test
    void preservesEveryServerWireShapeWithoutConsultingNeighbors() {
        for (final String north : new String[]{"none", "side", "up"}) {
            for (final String east : new String[]{"none", "side", "up"}) {
                for (final String south : new String[]{"none", "side", "up"}) {
                    for (final String west : new String[]{"none", "side", "up"}) {
                        for (int power = 0; power < 16; power++) {
                            final BlockState wire = BlockState.fromString("minecraft:redstone_wire")
                                    .withProperties(Map.of("north", north, "east", east, "south", south,
                                            "west", west, "power", Integer.toString(power)));
                            assertFalse(ConnectedBlockShapes.isConnected(wire));
                            assertSame(wire, ConnectedBlockShapes.shape(CENTER, wire,
                                    position -> {
                                        throw new AssertionError("Server wire state must not query neighbors");
                                    },
                                    state -> {
                                        throw new AssertionError("Server wire state must not query conductors");
                                    }));
                        }
                    }
                }
            }
        }
    }

    @Test
    void fencesRefreshWhenMatchingNeighborsAppearAndDisappear() {
        final BlockState fence = BlockState.fromString("minecraft:oak_fence[east=false,north=false,south=false,waterlogged=false,west=false]");
        this.blocks.put(new BlockPosition(1, 64, 0), fence);
        assertEquals("true", this.shape(fence).properties().get("east"));

        this.blocks.remove(new BlockPosition(1, 64, 0));
        assertEquals("false", this.shape(fence.withProperty("east", "true")).properties().get("east"));
    }

    @Test
    void fencesConnectToGatesOnlyAcrossTheirOpening() {
        final BlockState fence = BlockState.fromString("minecraft:oak_fence[east=false,north=false,south=false,waterlogged=false,west=false]");
        this.blocks.put(new BlockPosition(1, 64, 0), BlockState.fromString("minecraft:oak_fence_gate[facing=north]"));
        this.blocks.put(new BlockPosition(0, 64, -1), BlockState.fromString("minecraft:oak_fence_gate[facing=north]"));
        assertEquals("true", this.shape(fence).properties().get("east"));
        assertEquals("false", this.shape(fence).properties().get("north"));
    }

    @Test
    void netherBrickFencesDoNotConnectToWoodenFences() {
        final BlockState nether = BlockState.fromString("minecraft:nether_brick_fence[east=false,north=false,south=false,waterlogged=false,west=false]");
        this.blocks.put(new BlockPosition(1, 64, 0), BlockState.fromString("minecraft:oak_fence"));
        assertEquals("false", this.shape(nether).properties().get("east"));

        this.blocks.put(new BlockPosition(1, 64, 0), nether);
        assertEquals("true", this.shape(nether).properties().get("east"));
    }

    @Test
    void slabMergesAndSplitsRefreshBothFenceFamilies() {
        for (final String identifier : new String[]{"oak_fence", "nether_brick_fence"}) {
            BlockState fence = BlockState.fromString(identifier);
            final BlockState slab = BlockState.fromString("minecraft:oak_slab");
            for (final var transition : List.of(Map.entry("bottom", false), Map.entry("double", true), Map.entry("top", false))) {
                this.blocks.put(new BlockPosition(1, 64, 0), slab.withProperty("type", transition.getKey()));
                fence = this.shape(fence);
                assertEquals(Boolean.toString(transition.getValue()), fence.properties().get("east"));
            }
        }
    }

    @Test
    void snowConnectsOnlyAfterItsEighthLayerAndRefreshesAfterRemoval() {
        for (final String identifier : new String[]{"oak_fence", "nether_brick_fence"}) {
            BlockState fence = BlockState.fromString(identifier);
            final BlockState snow = BlockState.fromString("minecraft:snow");
            for (final var transition : List.of(Map.entry(1, false), Map.entry(7, false), Map.entry(8, true), Map.entry(7, false))) {
                this.blocks.put(new BlockPosition(1, 64, 0), snow.withProperty("layers", Integer.toString(transition.getKey())));
                fence = this.shape(fence);
                assertEquals(Boolean.toString(transition.getValue()), fence.properties().get("east"));
            }
        }
    }

    @Test
    void snowChangesOnlyGrassSidesAndRemovingItRestoresTheGreenEdge() {
        final BlockPosition above = new BlockPosition(0, 65, 0);
        final BlockState grass = BlockState.fromString("minecraft:grass_block[snowy=false]");
        final BlockState snowy = BlockState.fromString("minecraft:grass_block[snowy=true]");
        final BlockState mycelium = BlockState.fromString("minecraft:mycelium[snowy=false]");
        final BlockState podzol = BlockState.fromString("minecraft:podzol[snowy=false]");
        assertTrue(ConnectedBlockShapes.isConnected(grass));
        for (final String cover : List.of("snow[layers=1]", "snow[layers=4]", "snow_block", "powder_snow")) {
            this.blocks.put(above, BlockState.fromString("minecraft:" + cover));
            assertEquals(snowy, this.shape(grass));
            assertEquals(mycelium, this.shape(mycelium));
            assertEquals(podzol, this.shape(podzol));

            this.blocks.remove(above);
            assertEquals(grass, this.shape(snowy));
        }
    }

    @Test
    void campfiresUseTallSmokeOnlyWhileHayIsDirectlyBelow() {
        final BlockPosition below = new BlockPosition(0, 63, 0);
        final BlockState hay = BlockState.fromString("minecraft:hay_block[axis=x]");
        this.blocks.put(new BlockPosition(1, 64, 0), hay);
        for (final String type : List.of("campfire", "soul_campfire")) {
            final BlockState ordinary = BlockState.fromString("minecraft:" + type
                    + "[facing=west,lit=true,signal_fire=false,waterlogged=false]");
            final BlockState signal = ordinary.withProperty("signal_fire", "true");
            assertTrue(ConnectedBlockShapes.isConnected(ordinary));
            assertEquals(ordinary, this.shape(ordinary));

            this.blocks.put(below, hay);
            assertEquals(signal, this.shape(ordinary));
            this.blocks.put(below, BlockState.fromString("minecraft:stone"));
            assertEquals(ordinary, this.shape(signal));
            this.blocks.remove(below);
            assertEquals(ordinary, this.shape(signal));
        }
    }

    @Test
    void stairRotationsRefreshOnlyTheConnectingFenceFace() {
        final Map<String, BlockPosition> neighbors = Map.of(
                "north", new BlockPosition(0, 64, -1), "east", new BlockPosition(1, 64, 0),
                "south", new BlockPosition(0, 64, 1), "west", new BlockPosition(-1, 64, 0));
        for (final String identifier : new String[]{"oak_fence", "nether_brick_fence"}) {
            BlockState fence = BlockState.fromString(identifier);
            for (final String half : new String[]{"bottom", "top"}) {
                for (final var rotation : List.of(Map.entry("east", "west"), Map.entry("south", "north"),
                        Map.entry("west", "east"), Map.entry("north", "south"))) {
                    final BlockState stairs = BlockState.fromString("minecraft:oak_stairs")
                            .withProperty("facing", rotation.getKey()).withProperty("half", half);
                    neighbors.values().forEach(position -> this.blocks.put(position, stairs));
                    fence = this.shape(fence);
                    for (final String direction : neighbors.keySet()) {
                        assertEquals(Boolean.toString(direction.equals(rotation.getValue())), fence.properties().get(direction));
                    }
                }
            }
        }
    }

    @Test
    void stairCornersUseNeighborFacingAndHalf() {
        final BlockState stair = BlockState.fromString("minecraft:oak_stairs[facing=north,half=bottom,shape=straight,waterlogged=false]");
        this.blocks.put(new BlockPosition(0, 64, -1), BlockState.fromString("minecraft:oak_stairs[facing=west,half=bottom]"));
        assertEquals("outer_left", this.shape(stair).properties().get("shape"));

        this.blocks.clear();
        this.blocks.put(new BlockPosition(0, 64, 1), BlockState.fromString("minecraft:oak_stairs[facing=east,half=bottom]"));
        assertEquals("inner_right", this.shape(stair).properties().get("shape"));
    }

    @Test
    void vinesKeepOnlyTheGrowingTipAndRecoverItsAgeWhenCut() {
        final BlockPosition above = new BlockPosition(0, 65, 0);
        final BlockPosition below = new BlockPosition(0, 63, 0);
        final BlockState twisting = BlockState.fromString("minecraft:twisting_vines[age=19]");
        final BlockState weeping = BlockState.fromString("minecraft:weeping_vines[age=7]");
        assertTrue(ConnectedBlockShapes.isConnected(twisting));
        assertTrue(ConnectedBlockShapes.isConnected(weeping));

        this.blocks.put(above, weeping);
        this.blocks.put(below, twisting);
        assertEquals(twisting, this.shape(twisting));
        assertEquals(weeping, this.shape(weeping));

        this.blocks.put(above, twisting.withProperty("age", "0"));
        this.blocks.put(below, weeping.withProperty("age", "25"));
        assertEquals(BlockState.fromString("minecraft:twisting_vines_plant"), this.shape(twisting));
        assertEquals(BlockState.fromString("minecraft:weeping_vines_plant"), this.shape(weeping));

        this.blocks.clear();
        assertEquals(twisting, this.shape(twisting));
        assertEquals(weeping, this.shape(weeping));
    }

    @Test
    void kelpDrawsItsStalkBelowAnotherKelpBlockAndItsSprigAtTheTop() {
        final BlockState kelp = BlockState.fromString("minecraft:kelp[age=5]");
        assertEquals(kelp, this.shape(kelp));

        this.blocks.put(new BlockPosition(0, 65, 0), kelp);
        assertEquals(BlockState.fromString("minecraft:kelp_plant"), this.shape(kelp));

        this.blocks.put(new BlockPosition(0, 65, 0), BlockState.fromString("minecraft:water[level=0]"));
        assertEquals(kelp, this.shape(kelp));
    }

    private BlockState shape(final BlockState state) {
        return ConnectedBlockShapes.shape(CENTER, state,
                position -> this.blocks.getOrDefault(position, AIR),
                block -> "stone".equals(block.identifier()));
    }

}
