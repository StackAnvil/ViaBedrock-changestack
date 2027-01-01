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
package com.viaversion.viafabricplus.bedrock.input;

import com.viaversion.viafabricplus.bedrock.MinecraftFixture;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import com.viaversion.viafabricplus.bedrock.settings.impl.BedrockSettings;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

final class BedrockItemUsePlacementTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!Items.SHULKER_BOX.builtInRegistryHolder().areComponentsBound()) {
            Items.SHULKER_BOX.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        }
    }

    @Test
    void javaUseKeepsTheClickDelayAndMissedRayUntilNativeControlsAreEnabled() {
        final var game = mock(Minecraft.class);
        final var player = mock(LocalPlayer.class);
        final var level = mock(ClientLevel.class);
        game.player = player;
        when(game.getConnection()).thenReturn(mock(ClientPacketListener.class));
        when(player.getMainHandItem()).thenReturn(ItemStack.EMPTY);
        final var addon = mock(ViaFabricPlusBedrock.class);
        final var settings = mock(BedrockSettings.class);
        when(addon.settings()).thenReturn(settings);
        try (var _ = MinecraftFixture.use(game);
             var entrypoint = mockStatic(ViaFabricPlusBedrock.class);
             var permissions = mockStatic(BedrockInputPermissions.class);
             var network = mockStatic(ClientPlayNetworking.class)) {
            entrypoint.when(ViaFabricPlusBedrock::impl).thenReturn(addon);
            permissions.when(BedrockInputPermissions::isBedrockConnection).thenReturn(true);
            network.when(() -> ClientPlayNetworking.canSend(BlockUsePayload.TYPE)).thenReturn(true);
            network.when(() -> ClientPlayNetworking.canSend(BlockUsePredictionPayload.TYPE)).thenReturn(true);
            try {
                BedrockItemUse.begin(true);
                BedrockItemUse.attempted();
                assertFalse(BedrockItemUse.repeatsFromFrames());
                when(settings.configured(FeelFeature.NATIVE_USE_CONTROLS)).thenReturn(true);
                assertTrue(BedrockItemUse.repeatsFromFrames());
            } finally {
                BedrockItemUse.release();
            }

            final var support = new BlockPos(0, 220, 0);
            final var eye = new Vec3(.5, 222.62, .5);
            final var view = Vec3.directionFromRotation(60F, 0F);
            final var end = eye.add(view.scale(4.5));
            final var miss = BlockHitResult.miss(end, Direction.UP, BlockPos.containing(end));
            when(player.level()).thenReturn(level);
            when(player.onGround()).thenReturn(true);
            when(player.getX()).thenReturn(.5);
            when(player.getY()).thenReturn(221D);
            when(player.getZ()).thenReturn(.5);
            when(player.getXRot()).thenReturn(60F);
            when(player.getEyePosition(1F)).thenReturn(eye);
            when(player.getViewVector(1F)).thenReturn(view);
            when(player.blockInteractionRange()).thenReturn(4.5);
            when(player.getMainHandItem()).thenReturn(new ItemStack(Items.SHULKER_BOX));
            when(level.getBlockState(support)).thenReturn(Blocks.STONE.defaultBlockState());
            when(level.isEmptyBlock(support.south())).thenReturn(true);
            assertEquals(support, ((BlockHitResult) BedrockItemUse.ledgeHit(miss)).getBlockPos());
            when(settings.configured(FeelFeature.NATIVE_USE_CONTROLS)).thenReturn(false);
            assertSame(miss, BedrockItemUse.ledgeHit(miss));
        }
    }

    @Test
    void forwardPlacementMatchesTheNativeSurvivalLedgeAndRejectsLongOrSteepMisses() {
        final BlockPos support = new BlockPos(0, 220, 0);
        final Vec3 eye = new Vec3(.5, 222.62, .5);
        for (final int pitch : new int[] {40, 44, 45, 47, 55, 60, 70, 75}) {
            final Vec3 end = pitch == 45 ? new Vec3(.50000035, 218.58949291, 4.53050845)
                : eye.add(Vec3.directionFromRotation(pitch, 0).scale(4.5));
            final BlockHitResult hit = BedrockItemUse.projectLedge(support, eye, end, pitch);
            if (pitch <= 44 || pitch == 75) {
                assertNull(hit);
            } else {
                assertNotNull(hit);
                assertEquals(support, hit.getBlockPos());
                assertEquals(Direction.SOUTH, hit.getDirection());
                assertEquals(1, hit.getLocation().z);
            }
        }
        assertNull(BedrockItemUse.projectLedge(support, eye, new Vec3(.5, 219, .5), 90F));
        assertNull(BedrockItemUse.projectLedge(support, eye, new Vec3(.5, 221.1, 1.5), 56F));
    }

    @Test
    void offCenterDiagonalUsesTheFacingSideEvenWhenTheRayCrossesTheOtherEdgeFirst() {
        final BlockPos support = new BlockPos(0, 220, 0);
        final Vec3 west = new Vec3(.18, 222.62, .5);
        final Vec3 south = new Vec3(.5, 222.62, .82);
        for (final int pitch : new int[] {60, 70}) {
            final Vec3 first = west.add(Vec3.directionFromRotation(pitch, 40).scale(5));
            final Vec3 second = south.add(Vec3.directionFromRotation(pitch, 50).scale(5));
            assertEquals(Direction.SOUTH, BedrockItemUse.projectLedge(support, west, first, pitch).getDirection());
            assertEquals(Direction.WEST, BedrockItemUse.projectLedge(support, south, second, pitch).getDirection());
        }
    }

    @Test
    void diagonalMissUsesTheNativeSideAtEachCornerAndKeepsTheCursorOnTheSupport() {
        final BlockPos support = new BlockPos(-1, 220, -1);
        final Vec3 eye = new Vec3(-.5, 222.62, -.5);
        final int[] yaws = {40, 45, 50, -45, 135, -135};
        final Direction[] sides = {Direction.SOUTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.NORTH, Direction.EAST};
        for (int i = 0; i < yaws.length; i++) {
            final Vec3 end = eye.add(Vec3.directionFromRotation(60, yaws[i]).scale(5.7));
            final var hit = BedrockItemUse.projectLedge(support, eye, end, 60);
            assertNotNull(hit);
            assertEquals(sides[i], hit.getDirection(), "yaw " + yaws[i]);
            assertEquals(support, hit.getBlockPos());
            assertEquals(221, hit.getLocation().y);
            final Vec3 cursor = hit.getLocation();
            assertTrue(cursor.x >= -1 && cursor.x <= 0);
            assertTrue(cursor.z >= -1 && cursor.z <= 0);
        }
    }

    @Test
    void twoForwardPlacementsStartTheHorizontalLineThatSurvivesJumpMotion() {
        final var path = new BlockPlacementPath();
        for (int x = -1; x >= -2; x--) {
            final Vec3 eye = new Vec3(x + .5, 65.62, .5);
            final var hit = BedrockItemUse.projectLedge(new BlockPos(x, 63, 0), eye, eye.add(-2, -4, 0), 63F);
            assertNotNull(hit);
            assertEquals(Direction.WEST, hit.getDirection());
            path.attempted(hit.getBlockPos().relative(hit.getDirection()), true, false, false);
        }
        final Vec3 end = new Vec3(-4.5, 62, .5);
        final var miss = BlockHitResult.miss(end, Direction.UP, BlockPos.containing(end));
        final Vec3 airborne = new Vec3(-2.3, 66.7, .5);
        final var next = path.lineHit(airborne, miss);
        assertNotNull(next);
        final var selected = path.select(airborne, next, new Vec3(-.2, .42, 0), false);
        assertEquals(new BlockPos(-3, 63, 0), selected.getBlockPos());
        assertEquals(Direction.WEST, selected.getDirection());
        path.clear();
        assertNull(path.lineHit(airborne, miss));
    }

    @Test
    void dispenserPlacementWithoutAnyPlayerIsIgnored() {
        // The integrated server can tick a dispenser that places a shulker box before the client player exists.
        final var level = mock(Level.class);
        when(level.getBlockState(any())).thenReturn(Blocks.AIR.defaultBlockState());
        final var context = new DirectionalPlaceContext(level, new BlockPos(0, 64, 0), Direction.DOWN,
                new ItemStack(Items.SHULKER_BOX), Direction.UP);
        try (var _ = MinecraftFixture.use(mock(Minecraft.class))) {
            assertDoesNotThrow(() -> BedrockItemUse.placementAttempt(context, true));
            assertDoesNotThrow(() -> BedrockItemUse.placementAttempt(context, false));
        }
    }

}
