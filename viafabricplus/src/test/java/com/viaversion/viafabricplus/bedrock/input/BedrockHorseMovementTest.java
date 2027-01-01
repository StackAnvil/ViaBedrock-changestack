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

import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.entity.animal.equine.Mule;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class BedrockHorseMovementTest {

    private static final BlockPos FEET = new BlockPos(3, 64, -2);
    private static final BlockPos BELOW = FEET.below();

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void horseExitJumpStartsAtTheSupportedExitAndCannotJumpFromAir() {
        final LocalPlayer player = mock(LocalPlayer.class);
        final ClientLevel level = mock(ClientLevel.class);
        final AABB body = new AABB(0, 82, 0, 0.6, 83.8, 0.6);
        when(player.level()).thenReturn(level);
        when(player.getBoundingBox()).thenReturn(body);
        when(player.getY()).thenReturn(82D);
        when(level.noCollision(eq(player), any(AABB.class))).thenReturn(true);
        BedrockHorseMovement.restoreJumpExit(player);
        verify(player, never()).setOnGround(true);
        when(level.noCollision(eq(player), any(AABB.class))).thenAnswer(call -> call.<AABB>getArgument(1).minY >= 82);
        BedrockHorseMovement.restoreJumpExit(player);
        verify(player).setPos(0D, 82.001, 0D);
        verify(player).setOnGround(true);
    }

    @Test
    void riddenHorseStepsHigherThanJavaExceptOnJumpReducingBlocks() {
        assertEquals(1.0625F, BedrockHorseMovement.maxUpStep(horseOn(Blocks.AIR, Blocks.STONE)));
        assertEquals(0.5625F, BedrockHorseMovement.maxUpStep(horseOn(Blocks.HONEY_BLOCK, Blocks.STONE)));
        assertEquals(0.5625F, BedrockHorseMovement.maxUpStep(horseOn(Blocks.AIR, Blocks.HONEY_BLOCK)));
    }

    @Test
    void jumpReducingBlocksAlsoReduceTheRiddenJumpBoost() {
        final float onStone = BedrockHorseMovement.jumpPower(jumpingHorse(horseOn(Blocks.AIR, Blocks.STONE)), 0.5F);
        final float onHoney = BedrockHorseMovement.jumpPower(jumpingHorse(horseOn(Blocks.AIR, Blocks.HONEY_BLOCK)), 0.5F);
        assertEquals(0.7F * 0.5F + 0.2F, onStone, 1.0E-6F);
        assertEquals(Blocks.HONEY_BLOCK.getJumpFactor() * onStone, onHoney, 1.0E-6F);
    }

    @Test
    void easesSmallTurnsFasterThanLargeTurns() {
        assertEquals(10F * (35F / 90F) * 0.7F, BedrockHorseMovement.easeYaw(0F, 10F), 1.0E-5F);
        assertEquals(90F * 0.18F * 0.7F, BedrockHorseMovement.easeYaw(0F, 90F), 1.0E-5F);
        assertEquals(-90F * 0.18F * 0.7F, BedrockHorseMovement.easeYaw(0F, -90F), 1.0E-5F);
        assertEquals(30F, BedrockHorseMovement.easeYaw(30F, 30F));
    }

    @Test
    void turnsThroughTheShortestWrappedArc() {
        final float step = 20F * (25F / 90F) * 0.7F;
        assertEquals(-170F - step, BedrockHorseMovement.easeYaw(-170F, 170F), 1.0E-4F);
        assertEquals(170F + step, BedrockHorseMovement.easeYaw(170F, -170F), 1.0E-4F);
        assertEquals(-80F, BedrockHorseMovement.easeYaw(280F, 1000F), 1.0E-4F);
    }

    @Test
    void approachesRiderYawOverSeveralTicksWithoutOvershooting() {
        float yaw = 0F;
        for (int tick = 0; tick < 40; tick++) {
            final float next = BedrockHorseMovement.easeYaw(yaw, 120F);
            assertTrue(next >= yaw && next <= 120F);
            yaw = next;
        }
        assertEquals(120F, yaw, 0.01F);
    }

    @Test
    void releasingTheHeldJumpLaunchesWithTheChargedPowerOnTheReleaseTick() {
        BedrockHorseMovement.RidingJump jump = BedrockHorseMovement.stepRidingJump(0, 0F, false, true);
        for (int tick = 0; tick < 12; tick++) {
            assertFalse(jump.released());
            jump = BedrockHorseMovement.stepRidingJump(jump.ticks(), jump.scale(), true, true);
        }
        jump = BedrockHorseMovement.stepRidingJump(jump.ticks(), jump.scale(), true, false);
        assertTrue(jump.released());
        assertEquals(86, jump.power());
        assertEquals(-10, jump.ticks());
    }

    @Test
    void aJumpPressedDuringTheCooldownChargesFromTheCooldownAndLaunchesNothing() {
        BedrockHorseMovement.RidingJump jump = BedrockHorseMovement.stepRidingJump(-10, 0.5F, false, true);
        assertEquals(-9, jump.ticks());
        jump = BedrockHorseMovement.stepRidingJump(jump.ticks(), jump.scale(), true, true);
        jump = BedrockHorseMovement.stepRidingJump(jump.ticks(), jump.scale(), true, false);
        assertTrue(jump.released());
        assertTrue(jump.power() < 0);
    }

    @Test
    void theCooldownEndsAfterTenTicksAndClearsTheCharge() {
        BedrockHorseMovement.RidingJump jump = new BedrockHorseMovement.RidingJump(-10, 0.5F, true, 50);
        for (int tick = 0; tick < 10; tick++) {
            jump = BedrockHorseMovement.stepRidingJump(jump.ticks(), jump.scale(), false, false);
        }
        assertEquals(0, jump.ticks());
        assertEquals(0F, jump.scale());
    }

    @Test
    void horsesDonkeysAndMulesStopAgainstTheWallAtTheNativeDistance() {
        // Ridden into a wall face at x 8, native horses, donkeys and mules stopped with their center at x 7.3.
        for (final EntityType<?> type : List.of(EntityTypes.HORSE, EntityTypes.DONKEY, EntityTypes.MULE)) {
            final var box = BedrockHorseMovement.nativeShape(type, type.getDimensions()).makeBoundingBox(7.3, 201, 0.5);
            assertEquals(8D, box.maxX, 1.0E-6, type.toString());
            assertEquals(type.getDimensions().height(), box.getYsize(), 1.0E-6, type.toString());
        }
        assertEquals(EntityTypes.SKELETON_HORSE.getDimensions(),
                BedrockHorseMovement.nativeShape(EntityTypes.SKELETON_HORSE, EntityTypes.SKELETON_HORSE.getDimensions()));
    }

    @Test
    void limitsNativeRiddenMovementToBedrockHorseTypes() {
        assertTrue(BedrockHorseMovement.isNativeHorse(mock(Horse.class)));
        assertTrue(BedrockHorseMovement.isNativeHorse(mock(Mule.class)));
        assertFalse(BedrockHorseMovement.isNativeHorse(mock(Camel.class)));
        assertFalse(BedrockHorseMovement.isNativeHorse(mock(Llama.class)));
    }

    private static AbstractHorse jumpingHorse(final AbstractHorse horse) {
        when(horse.getAttributeValue(Attributes.JUMP_STRENGTH)).thenReturn(0.7D);
        when(horse.getJumpBoostPower()).thenReturn(0.2F);
        return horse;
    }

    private static AbstractHorse horseOn(final Block feet, final Block below) {
        final AbstractHorse horse = mock(Horse.class);
        final Level level = mock(Level.class);
        when(horse.level()).thenReturn(level);
        when(horse.blockPosition()).thenReturn(FEET);
        when(horse.getBlockPosBelowThatAffectsMyMovement()).thenReturn(BELOW);
        when(level.getBlockState(FEET)).thenReturn(feet.defaultBlockState());
        when(level.getBlockState(BELOW)).thenReturn(below.defaultBlockState());
        return horse;
    }

}
