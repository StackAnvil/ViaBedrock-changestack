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

import org.junit.jupiter.api.Test;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.HitResult;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class ItemUseStateTest {

    @Test
    void componentChargeAfterReleaseConsumesOnePressAndNeverTransfersAcrossSlots() {
        final var state = new ItemUseState();
        state.finishComponentCharge(0, "test:launcher", false);
        state.release();
        assertTrue(state.consumeComponentCharge(0, "test:launcher"));
        assertTrue(state.consumeComponentCharge(0, "test:launcher"));
        state.release();
        assertFalse(state.consumeComponentCharge(0, "test:launcher"));

        state.finishComponentCharge(0, "test:launcher", false);
        state.checkComponentCharge(1, "test:launcher");
        assertFalse(state.consumeComponentCharge(0, "test:launcher"));
        state.finishComponentCharge(0, "test:launcher", false);
        assertFalse(state.consumeComponentCharge(0, "test:other"));
        state.finishComponentCharge(0, "test:launcher", true);
        state.release();
        assertFalse(state.hasComponentCharge());
        state.finishComponentCharge(0, "test:launcher", false);
        state.clear();
        assertFalse(state.hasComponentCharge());
    }

    @Test
    void serverChargeStopsRepeatsBeforeLocalUseEndsAndReleaseRetiresBothSignals() {
        final var state = new ItemUseState();
        state.observeCrossbowUse(true);
        state.finishCrossbowCharge();
        assertFalse(state.admitsHeldUse(false, true));
        assertTrue(state.admitsHeldUse(false, false));
        assertTrue(state.admitsHeldUse(true, true));
        state.release();
        state.observeCrossbowUse(false);
        assertTrue(state.admitsHeldUse(false, true));
    }

    @Test
    void aHoldThatLoadedTheCrossbowNeedsTheNewPressToFireIt() {
        final ItemUseState state = new ItemUseState();
        state.observeCrossbowUse(true);
        assertTrue(state.admitsHeldUse(false, true), "the hold admits uses while it loads");
        state.observeCrossbowUse(false);
        assertFalse(state.admitsHeldUse(false, true));
        assertTrue(state.admitsHeldUse(true, true));
        assertTrue(state.admitsHeldUse(false, false), "another held item keeps its own repeat");
        state.release();
        assertTrue(state.admitsHeldUse(false, true));
    }

    @Test
    void shortTimedUsesRepeatOnlyAfterTheAirDeadlineAndLongUsesWaitForCompletion() {
        final var input = new ItemUseState();
        assertTrue(input.admitAirUse(0, InteractionHand.MAIN_HAND));
        input.airResult(false, true, true);
        input.armRelease(0, "fixture:short", 3);
        for (int tick = 0; tick < 3; tick++) {
            input.tickUse(0, "fixture:short");
        }
        assertFalse(input.frameReady(200_000_000L));
        assertTrue(input.frameReady(200_000_001L));
        assertFalse(input.takeRelease(0, "fixture:short"), "completed uses do not release again");

        assertTrue(input.admitAirUse(250_000_000L, InteractionHand.MAIN_HAND));
        input.armRelease(0, "fixture:long", 30);
        for (int tick = 0; tick < 29; tick++) {
            input.tickUse(0, "fixture:long");
        }
        assertFalse(input.frameReady(1_700_000_000L));
        input.tickUse(0, "fixture:long");
        assertTrue(input.frameReady(1_750_000_000L));
    }

    @Test
    void stoppingTheTimedUseReleasesOnlyTheOriginalUnfinishedCycle() {
        final var input = new ItemUseState();
        input.armRelease(0, "fixture:short", 3);
        input.tickUse(0, "fixture:short");
        input.release();
        assertTrue(input.takeRelease(0, "fixture:short"));
        assertFalse(input.takeRelease(0, "fixture:short"));
        assertFalse(input.timedUseActive());

        input.armRelease(0, "fixture:long", 30);
        input.tickUse(1, "fixture:long");
        assertFalse(input.timedUseActive());
        assertFalse(input.takeRelease(0, "fixture:long"));
        input.armRelease(0, "fixture:instant", 0);
        assertFalse(input.takeRelease(0, "fixture:instant"));
    }

    @Test
    void nativeReleaseSurvivesRouteRetirementAndIsConsumedOnce() {
        final var input = new ItemUseState();
        input.armRelease(0, "fixture:shooter", null);
        input.release();
        assertTrue(input.takeRelease(0, "fixture:shooter"));
        assertFalse(input.takeRelease(0, "fixture:shooter"));
    }

    @Test
    void nativeReleaseCannotTargetTheReplacedSlotDefinitionOrSession() {
        final var input = new ItemUseState();
        input.armRelease(0, "fixture:shooter", null);
        assertFalse(input.takeRelease(1, "fixture:shooter"));
        assertFalse(input.takeRelease(0, "fixture:shooter"));
        input.armRelease(0, "fixture:shooter", null);
        assertFalse(input.takeRelease(0, "fixture:other"));
        input.armRelease(0, "fixture:shooter", null);
        input.clear();
        assertFalse(input.takeRelease(0, "fixture:shooter"));
    }

    @Test
    void admittedProjectileOwnsTheDeadlineAndAirRouteEvenWithoutAnActiveUseCycle() {
        final var input = new ItemUseState();
        assertTrue(input.admitAirUse(1_000_000_000L, InteractionHand.MAIN_HAND));
        input.airResult(false, true, true);
        assertEquals(HitResult.Type.MISS, input.hitType(1_500_000_000L, HitResult.Type.BLOCK, InteractionHand.MAIN_HAND));
        assertFalse(input.frameReady(1_200_000_000L));
        assertTrue(input.frameReady(1_200_000_001L));
        input.release();
        assertFalse(input.admitAirUse(1_100_000_000L, InteractionHand.MAIN_HAND));
    }

    @Test
    void rejectedFreshProjectileHoldDoesNotResumeAirUseAfterTheDeadline() {
        final var input = new ItemUseState();
        assertTrue(input.admitAirUse(1_000_000_000L, InteractionHand.MAIN_HAND));
        input.airResult(false, true, true);
        input.release();
        assertFalse(input.admitAirUse(1_100_000_000L, InteractionHand.MAIN_HAND));
        assertEquals(HitResult.Type.BLOCK, input.hitType(1_300_000_000L, HitResult.Type.BLOCK, InteractionHand.MAIN_HAND));
        assertTrue(input.frameReady(1_300_000_000L));
        assertFalse(input.admitAirUse(1_300_000_000L, InteractionHand.MAIN_HAND));
        input.release();
        assertTrue(input.admitAirUse(1_300_000_001L, InteractionHand.MAIN_HAND));
        input.airResult(false, true, true);
        assertEquals(HitResult.Type.MISS, input.hitType(1_600_000_000L, HitResult.Type.BLOCK, InteractionHand.MAIN_HAND));
    }

    @Test
    void unusedMainHandPassesTheHoldToOffhandFoodUntilRelease() {
        final var input = new ItemUseState();
        assertTrue(input.admitAirUse(1_000_000_000L, InteractionHand.MAIN_HAND));
        input.airResult(false, true, false, true);
        assertTrue(input.admitOffhandFood(1_000_000_000L, false));
        assertFalse(input.frameReady(1_100_000_000L));
        assertTrue(input.frameReady(2_600_000_000L));
        assertTrue(input.admitAirUse(2_600_000_000L, InteractionHand.MAIN_HAND));
        input.airResult(false, true, false, true);
        assertTrue(input.admitOffhandFood(2_600_000_000L, false));

        input.release();
        assertTrue(input.admitAirUse(3_000_000_000L, InteractionHand.MAIN_HAND));
        input.airResult(true, true, false, true);
        assertFalse(input.admitOffhandFood(3_000_000_000L, false));
    }

    @Test
    void emptyMainHandRepeatsOnlyTheOffhandFoodAfterItsDeadline() {
        final var input = new ItemUseState();
        assertTrue(input.admitOffhandFood(1_000_000_000L, true));
        assertFalse(input.admitOffhandFood(1_010_000_000L, true));
        assertFalse(input.admitAirUse(2_600_000_000L, InteractionHand.OFF_HAND));
        assertTrue(input.admitOffhandFood(2_600_000_000L, true));
    }

    @Test
    void projectileHoldKeepsAirRoutingAfterSwitchingToAnOrdinaryBlock() {
        final var input = new ItemUseState();
        assertTrue(input.admitAirUse(1_000_000_000L, InteractionHand.MAIN_HAND));
        input.airResult(false, true, true);
        assertTrue(input.admitAirUse(1_250_000_000L, InteractionHand.MAIN_HAND));
        input.airResult(false, true, false);
        assertFalse(input.blockActive());
        assertFalse(input.admitAirUse(1_250_000_001L, InteractionHand.OFF_HAND));
        assertEquals(HitResult.Type.MISS, input.hitType(1_600_000_000L, HitResult.Type.BLOCK, InteractionHand.MAIN_HAND));
    }

    @Test
    void activeUseCanRetainAirWithoutTheThrowablePredicateButAnOrdinaryResultCannot() {
        final var active = new ItemUseState();
        assertTrue(active.admitAirUse(1_000_000_000L, InteractionHand.MAIN_HAND));
        active.airResult(true, true, false);
        assertEquals(HitResult.Type.MISS, active.hitType(1_500_000_000L, HitResult.Type.BLOCK, InteractionHand.MAIN_HAND));
        final var ordinary = new ItemUseState();
        assertTrue(ordinary.admitAirUse(1_000_000_000L, InteractionHand.MAIN_HAND));
        ordinary.airResult(false, true, false);
        assertEquals(HitResult.Type.BLOCK, ordinary.hitType(1_500_000_000L, HitResult.Type.BLOCK, InteractionHand.MAIN_HAND));
        assertFalse(ordinary.admitAirUse(1_500_000_000L, InteractionHand.MAIN_HAND));
    }

    @Test
    void aMissingRetainedStackDoesNotAcquireAirFromItsItemPredicate() {
        final var input = new ItemUseState();
        assertTrue(input.admitAirUse(1_000_000_000L, InteractionHand.MAIN_HAND));
        input.airResult(false, false, true);
        assertTrue(input.blockActive());
        input.release();
        assertFalse(input.admitAirUse(1_200_000_000L, InteractionHand.MAIN_HAND));
        input.clear();
        assertTrue(input.admitAirUse(1_200_000_000L, InteractionHand.MAIN_HAND));
    }

    @Test
    void releasedFoodKeepsItsDeadlineForFreshClicksUntilConnectionReplacement() {
        final var timing = new ItemUseState();
        assertTrue(timing.admitLegacyAirUse(1_000_000_000L, InteractionHand.MAIN_HAND, true, false, true));
        timing.release();
        assertFalse(timing.admitLegacyAirUse(1_131_000_000L, InteractionHand.MAIN_HAND, true, false, true));
        timing.release();
        assertFalse(timing.admitLegacyAirUse(1_200_000_000L, InteractionHand.MAIN_HAND, true, false, true));
        timing.release();
        assertTrue(timing.admitLegacyAirUse(1_616_000_000L, InteractionHand.MAIN_HAND, true, false, true));
        assertFalse(timing.canAttempt(1_700_000_000L));
        timing.clear();
        assertTrue(timing.admitLegacyAirUse(1_700_000_000L, InteractionHand.MAIN_HAND, true, false, true));
    }

    @Test
    void heldFoodUsesTheFirstEligibleInputFrameInsteadOfTheRepeatedTickCount() {
        final var timing = new ItemUseState();
        final List<Integer> usedAt = new ArrayList<>();
        assertFalse(timing.frameReady(1_000_000_000L));
        assertTrue(timing.admitLegacyAirUse(1_000_000_000L, InteractionHand.MAIN_HAND, true, false, true));
        usedAt.add(0);
        for (final int milliseconds : new int[] {47, 94, 141, 188, 236, 284, 332, 380, 428, 475, 542, 609, 676}) {
            final long now = 1_000_000_000L + milliseconds * 1_000_000L;
            if (timing.frameReady(now) && timing.admitLegacyAirUse(now, InteractionHand.MAIN_HAND, true, false, true)) {
                usedAt.add(milliseconds);
            }
        }
        assertEquals(List.of(0, 236, 475, 676), usedAt);
    }

    @Test
    void heldUseRepeatsNeverInteractWithTheTargetedActorAgain() {
        final var input = new ItemUseState();
        input.beginAttempt(true);
        assertEquals(HitResult.Type.ENTITY, input.hitType(1_000_000_000L, HitResult.Type.ENTITY, InteractionHand.MAIN_HAND));
        input.retainBlockUse();
        input.beginAttempt(false);
        assertEquals(HitResult.Type.MISS, input.hitType(1_050_000_000L, HitResult.Type.ENTITY, InteractionHand.MAIN_HAND));
        assertEquals(HitResult.Type.BLOCK, input.hitType(1_050_000_000L, HitResult.Type.BLOCK, InteractionHand.MAIN_HAND));
        input.release();
        input.beginAttempt(true);
        assertEquals(HitResult.Type.ENTITY, input.hitType(1_100_000_000L, HitResult.Type.ENTITY, InteractionHand.MAIN_HAND));
    }

    @Test
    void foodHoldKeepsAirUseAcrossBlockAndEntityTargetsUntilRelease() {
        final var input = new ItemUseState();
        assertTrue(input.admitLegacyAirUse(1_000_000_000L, InteractionHand.MAIN_HAND, true, false, true));
        assertEquals(HitResult.Type.MISS, input.hitType(1_500_000_000L, HitResult.Type.BLOCK, InteractionHand.MAIN_HAND));
        assertEquals(HitResult.Type.MISS, input.hitType(1_500_000_000L, HitResult.Type.ENTITY, InteractionHand.MAIN_HAND));
        input.attemptedBlock(1_100_000_000L, true);
        assertFalse(input.frameReady(1_200_000_000L));
        assertTrue(input.frameReady(1_200_000_001L));
        assertTrue(input.admitLegacyAirUse(1_200_000_001L, InteractionHand.MAIN_HAND, false, false, true));
        assertFalse(input.admitLegacyAirUse(1_300_000_000L, InteractionHand.OFF_HAND, false, false, true));
        input.cancelPlacement();
        assertEquals(HitResult.Type.MISS, input.hitType(1_500_000_000L, HitResult.Type.BLOCK, InteractionHand.MAIN_HAND));
        input.release();
        assertEquals(HitResult.Type.BLOCK, input.hitType(1_500_000_000L, HitResult.Type.BLOCK, InteractionHand.MAIN_HAND));
        assertFalse(input.canAttempt(1_400_000_001L));
        assertTrue(input.canAttempt(1_400_000_002L));
    }

    @Test
    void placementHoldDoesNotStartEatingWhenTheSelectedItemChanges() {
        final var input = new ItemUseState();
        input.attemptedBlock(1_000_000_000L, true);
        assertFalse(input.frameReady(1_200_000_001L));
        assertFalse(input.frameReady(1_300_000_000L));
        assertTrue(input.frameReady(1_300_000_001L));
        assertEquals(HitResult.Type.BLOCK, input.hitType(1_500_000_000L, HitResult.Type.BLOCK, InteractionHand.MAIN_HAND));
        assertEquals(HitResult.Type.MISS, input.hitType(1_500_000_000L, HitResult.Type.BLOCK, InteractionHand.OFF_HAND));
        assertFalse(input.admitLegacyAirUse(1_300_000_000L, InteractionHand.MAIN_HAND, true, false, true));
        input.attemptedBlock(1_310_000_000L, false);
        assertTrue(input.frameReady(1_311_000_000L));
        input.attemptedBlock(1_320_000_000L, true);
        assertFalse(input.frameReady(1_619_999_999L));
        assertFalse(input.frameReady(1_620_000_000L));
        assertTrue(input.frameReady(1_620_000_001L));
        input.release();
        assertTrue(input.admitLegacyAirUse(1_630_000_000L, InteractionHand.MAIN_HAND, true, false, true));
        assertFalse(input.canAttempt(1_800_000_000L));
        input.clear();
        assertEquals(HitResult.Type.ENTITY, input.hitType(1_500_000_000L, HitResult.Type.ENTITY, InteractionHand.MAIN_HAND));
        assertTrue(input.admitLegacyAirUse(1_800_000_000L, InteractionHand.MAIN_HAND, true, false, true));
    }

    @Test
    void initiallyRefusedFoodKeepsUntimedBlockRepeatsWhileFreshCallsKeepTheAirDeadline() {
        final var input = new ItemUseState();
        assertTrue(input.admitLegacyAirUse(1_000_000_000L, InteractionHand.MAIN_HAND, true, false, false));
        input.attemptedBlock(1_010_000_000L, false);
        assertEquals(HitResult.Type.BLOCK, input.hitType(1_500_000_000L, HitResult.Type.BLOCK, InteractionHand.MAIN_HAND));
        assertTrue(input.frameReady(1_052_000_000L));
        assertFalse(input.admitLegacyAirUse(1_052_000_000L, InteractionHand.MAIN_HAND, true, false, true));
        input.attemptedBlock(1_105_000_000L, true);
        assertFalse(input.frameReady(1_404_999_999L));
        assertFalse(input.frameReady(1_405_000_000L));
        assertTrue(input.frameReady(1_405_000_001L));
        input.release();
        assertTrue(input.admitLegacyAirUse(1_500_000_000L, InteractionHand.MAIN_HAND, true, false, true));
    }

    @Test
    void foodThatBecomesRefusedDuringAnAirHoldRetainsItsAirRouteAndDeadline() {
        final var input = new ItemUseState();
        assertTrue(input.admitLegacyAirUse(1_000_000_000L, InteractionHand.MAIN_HAND, true, false, true));
        assertTrue(input.admitLegacyAirUse(1_201_000_000L, InteractionHand.MAIN_HAND, true, false, false));
        assertEquals(HitResult.Type.MISS, input.hitType(1_500_000_000L, HitResult.Type.BLOCK, InteractionHand.MAIN_HAND));
        assertFalse(input.frameReady(1_401_000_000L));
        assertTrue(input.frameReady(1_401_000_001L));
    }

    @Test
    void deniedBucketStillUsesAirOnceAndWaitsForReleaseBeforeAnotherAttempt() {
        final var input = new ItemUseState();
        input.denyBucketPickup();
        assertTrue(input.admitAirUse(1_000_000_000L, InteractionHand.MAIN_HAND));
        input.airResult(false, true, false, false);
        assertTrue(input.repeatsFromFrames());
        assertFalse(input.frameReady(1_650_000_000L));
        input.release();
        assertTrue(input.admitAirUse(1_700_000_000L, InteractionHand.MAIN_HAND));
        input.airResult(false, true, false, false);
        assertTrue(input.frameReady(1_710_000_000L));
    }

    @Test
    void rejectedBlockStartsUntimedFrameContinuationAndOnlyOneAirUse() {
        final var input = new ItemUseState();
        assertTrue(input.admitLegacyAirUse(1_000_000_000L, InteractionHand.MAIN_HAND, false, true, false));
        input.attemptedBlock(1_001_000_000L, false);
        assertTrue(input.blockActive());
        assertTrue(input.frameReady(1_016_000_000L));
        assertFalse(input.admitLegacyAirUse(1_016_000_000L, InteractionHand.MAIN_HAND, false, true, false));
        assertFalse(input.admitLegacyAirUse(1_016_000_000L, InteractionHand.OFF_HAND, true, false, true));
        input.attemptedBlock(1_080_000_000L, false);
        assertTrue(input.frameReady(1_096_000_000L));
        input.attemptedBlock(1_100_000_000L, true);
        assertFalse(input.frameReady(1_400_000_000L));
        assertTrue(input.frameReady(1_400_000_001L));
    }

    @Test
    void successfulFirstPlacementSharesItsAirDeadlineButHeldPlacementDoesNotRestartIt() {
        final var input = new ItemUseState();
        input.placedBlock(1_000_000_000L, true);
        assertFalse(input.canAttempt(1_000_500_000L));
        input.attemptedBlock(1_001_000_000L, true);
        input.placedBlock(1_350_000_000L, true);
        input.attemptedBlock(1_351_000_000L, true);
        input.release();
        assertTrue(input.admitLegacyAirUse(1_400_000_000L, InteractionHand.MAIN_HAND, true, false, true));
    }

    @Test
    void placingTheLastBlockDoesNotCreateAnAirDeadline() {
        final var input = new ItemUseState();
        input.placedBlock(1_000_000_000L, false);
        input.attemptedBlock(1_001_000_000L, true);
        input.release();
        assertTrue(input.admitLegacyAirUse(1_050_000_000L, InteractionHand.MAIN_HAND, true, false, true));
    }

    @Test
    void freshSuccessfulBlockBeforeTheAirDeadlineDoesNotRefreshOrAdmitThatAirPhase() {
        final var input = new ItemUseState();
        input.placedBlock(1_000_000_000L, true);
        input.attemptedBlock(1_001_000_000L, true);
        input.release();
        input.placedBlock(1_172_000_000L, true);
        input.attemptedBlock(1_173_000_000L, true);
        assertFalse(input.frameReady(1_200_000_000L));
        input.release();
        assertTrue(input.admitLegacyAirUse(1_201_000_000L, InteractionHand.MAIN_HAND, true, false, true));
    }

    @Test
    void freshAirSuppressionRetainsUntimedBlockContinuationUntilRelease() {
        final var input = new ItemUseState();
        assertTrue(input.admitLegacyAirUse(1_000_000_000L, InteractionHand.MAIN_HAND, true, false, true));
        input.release();
        assertFalse(input.admitLegacyAirUse(1_172_000_000L, InteractionHand.MAIN_HAND, true, false, true));
        assertTrue(input.frameReady(1_173_000_000L));
        assertFalse(input.admitLegacyAirUse(1_201_000_000L, InteractionHand.MAIN_HAND, true, false, true));
        input.attemptedBlock(1_202_000_000L, false);
        assertTrue(input.frameReady(1_203_000_000L));
        input.release();
        assertTrue(input.admitLegacyAirUse(1_204_000_000L, InteractionHand.MAIN_HAND, true, false, true));
    }

    @Test
    void emptyHandContinuationUsesFramesWithoutTakingAnExistingAirHold() {
        final var input = new ItemUseState();
        input.retainBlockUse();
        input.attemptedBlock(1_000_000_000L, false);
        assertTrue(input.frameReady(1_001_000_000L));
        assertFalse(input.admitLegacyAirUse(1_002_000_000L, InteractionHand.MAIN_HAND, true, false, true));
        input.release();
        assertFalse(input.frameReady(1_003_000_000L));
        assertTrue(input.admitLegacyAirUse(1_010_000_000L, InteractionHand.MAIN_HAND, true, false, true));
        input.retainBlockUse();
        assertEquals(HitResult.Type.MISS, input.hitType(1_500_000_000L, HitResult.Type.BLOCK, InteractionHand.MAIN_HAND));
        assertFalse(input.frameReady(1_210_000_000L));
        assertTrue(input.frameReady(1_210_000_001L));
    }

    @Test
    void freshBlockDispatchDoesNotBypassTheExistingEntityAndAirDeadline() {
        final var input = new ItemUseState();
        assertTrue(input.admitLegacyAirUse(1_000_000_000L, InteractionHand.MAIN_HAND, true, false, true));
        input.release();
        assertEquals(HitResult.Type.BLOCK, input.hitType(1_172_000_000L, HitResult.Type.BLOCK, InteractionHand.MAIN_HAND));
        assertEquals(HitResult.Type.MISS, input.hitType(1_172_000_000L, HitResult.Type.ENTITY, InteractionHand.MAIN_HAND));
        assertFalse(input.admitLegacyAirUse(1_172_000_000L, InteractionHand.MAIN_HAND, true, false, true));
        input.release();
        assertEquals(HitResult.Type.MISS, input.hitType(1_200_000_000L, HitResult.Type.ENTITY, InteractionHand.MAIN_HAND));
        assertEquals(HitResult.Type.ENTITY, input.hitType(1_200_000_001L, HitResult.Type.ENTITY, InteractionHand.MAIN_HAND));
        assertTrue(input.admitLegacyAirUse(1_200_000_001L, InteractionHand.MAIN_HAND, true, false, true));
    }

    @Test
    void sneakingKeepsTheFirstBuildDelayOnAnEstablishedLine() {
        final var input = new ItemUseState();
        input.attemptedBlock(1_000_000_000L, true);
        input.pace(true, true, 0F, false);
        assertFalse(input.frameReady(1_300_000_000L));
        assertTrue(input.frameReady(1_300_000_001L));
        input.pace(true, true, 36F, false);
        assertFalse(input.frameReady(1_300_000_000L));
    }

    @Test
    void movingLineRepeatsFollowTheirPreviousDeadlineAtMostOneHundredEightyMillisecondsBehind() {
        final var input = new ItemUseState();
        input.attemptedBlock(1_000_000_000L, true);
        // Six blocks per second: 900 / 6 = 150 ms.
        input.pace(true, false, 36F, false);
        assertFalse(input.frameReady(1_150_000_000L));
        assertTrue(input.frameReady(1_150_000_001L));
        input.attemptedBlock(1_170_000_000L, true);
        assertFalse(input.frameReady(1_300_000_000L));
        assertTrue(input.frameReady(1_300_000_001L));
        input.attemptedBlock(1_700_000_000L, true);
        assertFalse(input.frameReady(1_670_000_000L));
        assertTrue(input.frameReady(1_670_000_001L));
    }

    @Test
    void movingDelayIsCappedAtOneHundredEightyAndFloorsAtOneHundredOutsideCreative() {
        final var input = new ItemUseState();
        input.attemptedBlock(1_000_000_000L, true);
        input.pace(true, false, 1F, false);
        assertFalse(input.frameReady(1_180_000_000L));
        assertTrue(input.frameReady(1_180_000_001L));
        input.pace(true, false, 400F, false);
        assertFalse(input.frameReady(1_100_000_000L));
        assertTrue(input.frameReady(1_100_000_001L));
        input.pace(true, false, 400F, true);
        assertFalse(input.frameReady(1_045_000_000L));
        assertTrue(input.frameReady(1_045_000_001L));
    }

    @Test
    void movingBeforeTheLineKeepsTheFirstBuildDelay() {
        final var input = new ItemUseState();
        input.attemptedBlock(1_000_000_000L, true);
        input.pace(false, false, 36F, false);
        assertFalse(input.frameReady(1_300_000_000L));
        assertTrue(input.frameReady(1_300_000_001L));
    }

    @Test
    void monotonicClockRolloverKeepsBothDeadlines() {
        final var timing = new ItemUseState();
        final long start = Long.MAX_VALUE - 150_000_000L;
        timing.attemptedBlock(start, true);
        timing.release();
        assertTrue(timing.admitLegacyAirUse(start, InteractionHand.MAIN_HAND, true, false, true));
        assertFalse(timing.frameReady(start + 200_000_000L));
        assertTrue(timing.frameReady(start + 200_000_001L));
        timing.release();
        timing.attemptedBlock(start, true);
        assertFalse(timing.frameReady(start + 299_999_999L));
        assertFalse(timing.frameReady(start + 300_000_000L));
        assertTrue(timing.frameReady(start + 300_000_001L));
    }

}
