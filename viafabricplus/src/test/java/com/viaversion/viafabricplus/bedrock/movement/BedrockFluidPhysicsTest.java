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

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BedrockFluidPhysicsTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void bubbleContactsRoundBeforeTheNextContactAndCancelExactly() {
        // Original 1.26.60.5 callback 0x145dcf4e0, supplied at the installed entry-frame motion.
        final float entering = Float.intBitsToFloat(0xBDA0902E);
        assertEquals(0x3CB0F27C, Float.floatToRawIntBits(BedrockFluidPhysics.bubbleColumnY(entering, false, true)));
        final float firstInside = BedrockFluidPhysics.bubbleColumnY(entering, false, false);
        assertEquals(0x3D2A64C2, Float.floatToRawIntBits(BedrockFluidPhysics.bubbleColumnY(firstInside, false, false)));
        assertEquals(0, Float.floatToRawIntBits(BedrockFluidPhysics.bubbleColumnY(-0.1F, false, true)));
        assertEquals(0, Float.floatToRawIntBits(BedrockFluidPhysics.bubbleColumnY(-0.06F, false, false)));
        assertEquals(0x3FE66666, Float.floatToRawIntBits(BedrockFluidPhysics.bubbleColumnY(1.75F, false, true)));
        assertEquals(0x3F333333, Float.floatToRawIntBits(BedrockFluidPhysics.bubbleColumnY(0.69F, false, false)));
        assertEquals(0xBF666666, Float.floatToRawIntBits(BedrockFluidPhysics.bubbleColumnY(-0.89F, true, true)));
        assertEquals(0xBE99999A, Float.floatToRawIntBits(BedrockFluidPhysics.bubbleColumnY(-0.29F, true, false)));
    }

    @Test
    void lavaContactUsesItsOwnBodyInsetAtSourceEntryAndExit() {
        final BlockGetter level = mock(BlockGetter.class);
        final FluidState dry = mock(FluidState.class);
        final FluidState lava = mock(FluidState.class);
        when(lava.is(FluidTags.LAVA)).thenReturn(true);
        when(level.getFluidState(any(BlockPos.class))).thenAnswer(invocation -> {
            final BlockPos p = invocation.getArgument(0);
            return p.getX() == 0 && p.getY() == 65 && p.getZ() == 3 ? lava : dry;
        });

        // Exact native fixture boxes: full-width fluid tracking already overlaps at the first boundary.
        assertFalse(BedrockFluidPhysics.isInLava(level, new AABB(.35F, 65, 2.4651823F, .95F, 66.8F, 3.0651822F)));
        assertTrue(BedrockFluidPhysics.isInLava(level, new AABB(.35F, 65, 2.6808898F, .95F, 66.8F, 3.2808897F)));
        assertFalse(BedrockFluidPhysics.isInLava(level, new AABB(.35F, 65, 3.935642F, .95F, 66.8F, 4.535642F)));
        assertTrue(BedrockFluidPhysics.isInLava(level, new AABB(0, 65, 2.5F, .6F, 66.8F, 3.1F)),
                "The native material query includes the cell at an exact maximum edge");
        when(lava.is(FluidTags.LAVA)).thenReturn(false);
        when(lava.is(FluidTags.WATER)).thenReturn(true);
        assertFalse(BedrockFluidPhysics.isInLava(level, new AABB(.35F, 65, 2.6808898F, .95F, 66.8F, 3.2808897F)));
    }

    @Test
    void lavaContactCollapsesShortBodiesAndFloorsNegativeCellBounds() {
        final BlockGetter level = mock(BlockGetter.class);
        final FluidState dry = mock(FluidState.class);
        final FluidState lava = mock(FluidState.class);
        when(lava.is(FluidTags.LAVA)).thenReturn(true);
        when(level.getFluidState(any(BlockPos.class))).thenAnswer(invocation -> {
            final BlockPos p = invocation.getArgument(0);
            return p.getY() == 64 || p.getX() == -1 && p.getY() == 65 && p.getZ() == -4 ? lava : dry;
        });

        assertFalse(BedrockFluidPhysics.isInLava(level, new AABB(-.3F, 64.75F, -.3F, .3F, 65.25F, .3F)),
                "A collapsed Y range at 65 must not query the adjacent lava layer at 64");
        assertTrue(BedrockFluidPhysics.isInLava(level, new AABB(-.95F, 65, -3.28F, -.35F, 66.8F, -2.68F)));
    }

    @Test
    void lavaInTheNarrowBodySuppressesTheWaterCurrent() {
        // Native 0x14ad2c200: the lava query runs first, and a lava hit gives water no output cells.
        final AABB body = new AABB(.2F, 64, .2F, .8F, 65.8F, .8F);
        final BlockPos lavaCell = new BlockPos(0, 65, 0);
        final BedrockFluidPhysics.CurrentContact contact = currentContact(body, Map.of(
                lavaCell, fluid(FluidTags.LAVA, false),
                new BlockPos(0, 64, 0), fluid(FluidTags.WATER, false)));
        assertEquals(FluidTags.LAVA, contact.fluid());
        assertEquals(List.of(lavaCell), contact.cells());

        assertNull(currentContact(body, Map.of(
                lavaCell, fluid(FluidTags.LAVA, true),
                new BlockPos(0, 64, 0), fluid(FluidTags.WATER, false))),
                "Still lava still claims the contact, so flowing water beside it does not push");
    }

    @Test
    void lavaOutsideTheNarrowBodyLeavesTheWaterCurrent() {
        // The water body (0.001 inset) reaches cell x = 0. The lava body (0.1 inset) starts at x = 1.05.
        final AABB body = new AABB(.95F, 64, .2F, 1.55F, 65.8F, .8F);
        final BlockPos waterCell = new BlockPos(1, 64, 0);
        final BedrockFluidPhysics.CurrentContact contact = currentContact(body, Map.of(
                new BlockPos(0, 64, 0), fluid(FluidTags.LAVA, false),
                waterCell, fluid(FluidTags.WATER, false)));
        assertEquals(FluidTags.WATER, contact.fluid());
        assertEquals(List.of(waterCell), contact.cells());
    }

    @Test
    void stillContactPushesOnlyWithFlowingLiquidBehindAnEdge() {
        final AABB body = new AABB(.95F, 64, .2F, 1.55F, 65.8F, .8F);
        final BlockPos lower = new BlockPos(1, 64, 0);
        final BlockPos upper = new BlockPos(1, 65, 0);
        assertNull(currentContact(body, Map.of(lower, fluid(FluidTags.WATER, true), upper, fluid(FluidTags.WATER, true),
                new BlockPos(2, 64, 0), fluid(FluidTags.WATER, true))));
        assertNull(currentContact(body, Map.of(lower, fluid(FluidTags.WATER, true), upper, fluid(FluidTags.WATER, true),
                new BlockPos(2, 64, 1), fluid(FluidTags.WATER, false))), "A diagonal cell is not an edge neighbor");
        assertNull(currentContact(body, Map.of(lower, fluid(FluidTags.WATER, true), upper, fluid(FluidTags.WATER, true),
                new BlockPos(2, 64, 0), fluid(FluidTags.LAVA, false))), "The neighbor must hold the same liquid");

        final BedrockFluidPhysics.CurrentContact contact = currentContact(body, Map.of(lower, fluid(FluidTags.WATER, true),
                upper, fluid(FluidTags.WATER, true), new BlockPos(2, 64, 0), fluid(FluidTags.WATER, false)));
        assertEquals(FluidTags.WATER, contact.fluid());
        assertEquals(List.of(lower, upper), contact.cells(), "The flowing neighbor gates the push but adds no flow");
    }

    private static BedrockFluidPhysics.CurrentContact currentContact(final AABB body, final Map<BlockPos, FluidState> fluids) {
        final BlockGetter level = mock(BlockGetter.class);
        final FluidState dry = mock(FluidState.class);
        when(level.getFluidState(any(BlockPos.class))).thenAnswer(invocation -> fluids.getOrDefault(invocation.getArgument(0), dry));
        return BedrockFluidPhysics.currentContact(level, body, BedrockFluidPhysics.interactionBox(body.deflate(0.001)));
    }

    private static FluidState fluid(final TagKey<Fluid> tag, final boolean source) {
        final FluidState state = mock(FluidState.class);
        when(state.is(tag)).thenReturn(true);
        when(state.isSource()).thenReturn(source);
        return state;
    }

    @Test
    void breathingProbeRecognizesTheSourceWaterOnTheEntryFrame() {
        final BlockGetter level = mock(BlockGetter.class);
        final FluidState dry = mock(FluidState.class);
        final FluidState water = mock(FluidState.class);
        when(water.is(FluidTags.WATER)).thenReturn(true);
        when(water.isFalling()).thenReturn(false);
        when(water.getAmount()).thenReturn(8);
        when(level.getFluidState(any(BlockPos.class))).thenAnswer(invocation -> {
            final BlockPos position = invocation.getArgument(0);
            return position.getX() == 0 && position.getY() == 66 && position.getZ() == 3 ? water : dry;
        });

        // Native entry: previous position is in the open gate, current position has crossed into source water.
        assertFalse(BedrockFluidPhysics.isHeadInWater(level, new Vec3(0.65, 66.62, 2.8395243)));
        assertTrue(BedrockFluidPhysics.isHeadInWater(level, new Vec3(0.65, 66.62, 3.0116806)));
        assertFalse(BedrockFluidPhysics.isHeadInWater(level, new Vec3(0.65, 67, 3.0116806)));
    }

    @Test
    void liquidJumpSuppressionIncludesTheHeadBoundaryAndBothBlendTransitions() {
        for (final float blend : new float[]{0F, 0.1F, 0.5F, 0.9F, 1F}) {
            assertTrue(BedrockFluidPhysics.shouldSuppressLiquidJump(blend, true, false));
            assertEquals(blend > 0F && blend < 1F, BedrockFluidPhysics.shouldSuppressLiquidJump(blend, true, true));
            assertEquals(blend > 0F && blend < 1F, BedrockFluidPhysics.shouldSuppressLiquidJump(blend, false, false));
            assertEquals(blend > 0F && blend < 1F, BedrockFluidPhysics.shouldSuppressLiquidJump(blend, false, true));
        }
    }

    @Test
    void waterSurfaceUsesTheNativeDepthOffsetForSourceFlowingAndFallingWater() {
        for (final int blockY : new int[]{-64, -1, 0, 104, 319}) {
            assertEquals((float) (blockY + 1), BedrockFluidPhysics.waterSurface(blockY, 0));
            for (int depth = 8; depth < 16; depth++) {
                assertEquals(BedrockFluidPhysics.waterSurface(blockY, 0), BedrockFluidPhysics.waterSurface(blockY, depth));
            }
            for (int depth = 1; depth < 8; depth++) {
                final float surface = BedrockFluidPhysics.waterSurface(blockY, depth);
                assertTrue(surface > blockY);
                assertTrue(surface < BedrockFluidPhysics.waterSurface(blockY, depth - 1));
                assertEquals(blockY + 1 - depth / 9D, surface, 0.000016);
            }
        }
    }

    @Test
    void everyUpwardDirectionCapsOutsideLiquidEvenWhenThePoseCannotChange() {
        for (final double lookY : new double[]{Double.MIN_VALUE, 0.5, 0.57357644, 0.70710677, 1}) {
            assertTrue(BedrockFluidPhysics.shouldCapSwimming(lookY, false));
            assertFalse(BedrockFluidPhysics.shouldCapSwimming(lookY, true));
        }
        for (final double lookY : new double[]{-1, -0.5, 0}) {
            assertFalse(BedrockFluidPhysics.shouldCapSwimming(lookY, false));
            assertFalse(BedrockFluidPhysics.shouldCapSwimming(lookY, true));
        }
    }

    @Test
    void surfaceRetentionUsesTheNativeHorizontalDotProduct() {
        for (final double lookY : new double[]{0, 0.5, 0.54, -0.70710677, -1}) {
            assertTrue(BedrockFluidPhysics.canRemainSwimmingAtSurface(new Vec3(0, lookY, Math.sqrt(1 - lookY * lookY))));
        }
        for (final double lookY : new double[]{0.545, 0.57357644, 0.70710677, 1}) {
            assertFalse(BedrockFluidPhysics.canRemainSwimmingAtSurface(new Vec3(0, lookY, Math.sqrt(1 - lookY * lookY))));
        }
        assertEquals(BedrockFluidPhysics.canRemainSwimmingAtSurface(new Vec3(0.5, 0.6, Math.sqrt(0.39))),
                BedrockFluidPhysics.canRemainSwimmingAtSurface(new Vec3(Math.sqrt(0.39), 0.6, 0.5)));
    }

    @Test
    void upwardSwimmingRequiresBothBreathingAndBodyProbesBelowAir() {
        for (final double lookY : new double[]{0.15F, 0.5, 0.70710677}) {
            assertTrue(BedrockFluidPhysics.canStartSwimming(lookY, false, false));
            assertFalse(BedrockFluidPhysics.canStartSwimming(lookY, true, false));
            assertFalse(BedrockFluidPhysics.canStartSwimming(lookY, false, true));
            assertFalse(BedrockFluidPhysics.canStartSwimming(lookY, true, true));
        }
        for (final double lookY : new double[]{-1, 0, Math.nextDown(0.15F)}) {
            assertTrue(BedrockFluidPhysics.canStartSwimming(lookY, true, true));
        }
    }

    @Test
    void standingBodyProbeCrossesTheWaterBoundaryAtTheNativeCenter() {
        assertEquals(new BlockPos(-7, 105, 15), BedrockFluidPhysics.aboveBodyCenter(new AABB(-6.8, 103.17427, 15.2, -6.2, 104.97427, 15.8)));
        assertEquals(new BlockPos(-7, 104, 15), BedrockFluidPhysics.aboveBodyCenter(new AABB(-6.8, 103.06353, 15.2, -6.2, 104.86353, 15.8)));
        assertEquals(new BlockPos(-1, 0, -1), BedrockFluidPhysics.aboveBodyCenter(new AABB(-0.6, -1.9, -0.6, 0, -0.1, 0)));
    }

    @Test
    void verticalInsetPreservesTheCenterAndNeverExpandsShortBoxes() {
        for (final double height : new double[]{0, 0.2, 0.6, 0.8, 1.0, 1.8}) {
            final AABB original = new AABB(-0.3, 104.7, -0.3, 0.3, 104.7 + height, 0.3);
            final AABB adjusted = BedrockFluidPhysics.interactionBox(original);
            assertEquals(original.getCenter().y, adjusted.getCenter().y, 1E-12);
            assertEquals(Math.max(0, height - 0.8), adjusted.getYsize(), 1E-12);
            assertTrue(adjusted.minY >= original.minY);
            assertTrue(adjusted.maxY <= original.maxY);
            assertEquals(original.minX, adjusted.minX);
            assertEquals(original.maxX, adjusted.maxX);
            assertEquals(original.minZ, adjusted.minZ);
            assertEquals(original.maxZ, adjusted.maxZ);
        }
    }

}
