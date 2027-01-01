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
package com.viaversion.viafabricplus.bedrock.screen.container;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import net.raphimc.viabedrock.api.model.NativeCookingAction;
import net.raphimc.viabedrock.api.model.NativeCookingBundleAction;
import net.raphimc.viabedrock.api.model.NativeCookingBundleResult;
import net.raphimc.viabedrock.api.model.NativeCookingControl;
import net.raphimc.viabedrock.api.model.NativeCookingQuery;
import net.raphimc.viabedrock.api.model.NativeCookingQueryResult;
import net.raphimc.viabedrock.api.model.NativeBundleAction;
import net.raphimc.viabedrock.api.model.NativeCookingActionResult;
import net.raphimc.viabedrock.api.model.NativeCookingMessage;
import net.raphimc.viabedrock.api.model.NativeCookingHoldAction;
import net.raphimc.viabedrock.api.model.NativeCookingHoldResult;
import net.raphimc.viabedrock.api.model.NativeCookingSourceAction;
import net.raphimc.viabedrock.api.model.NativeCookingSourceResult;
import net.raphimc.viabedrock.api.resourcepack.ui.CookingUi;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class NativeCookingActionsTest {

    private static NativeCookingMessage first;
    private static final CookingUi.RecipeActionScope ALL_COMMANDS = new CookingUi.RecipeActionScope(Map.of(7,
            Set.of(NativeCookingAction.Mode.PRIMARY.button(), NativeCookingAction.Mode.SECONDARY.button(), NativeCookingAction.Mode.TERTIARY.button())));

    @Test
    void sourceDrawingRetainsItsOriginalFrameAndBlocksOtherCommandsThroughCompletion() {
        final var actions = new NativeCookingActions(first, () -> 0);
        final var sent = new ArrayList<NativeCookingSourceAction>();
        assertTrue(actions.source(0, 4, 4, NativeCookingSourceAction.Kind.DRAW, sent::add));
        final var source = sent.getFirst();
        assertEquals(NativeCookingControl.forMessage(first, NativeCookingControl.Mode.ACTIVATE), source.source());
        assertEquals(4, source.quantity());
        assertTrue(actions.sourcePending());
        assertFalse(actions.sourceAdmitted());
        assertFalse(actions.query("food", _ -> fail("The source command owns input")));
        assertFalse(actions.hold(0, NativeCookingHoldAction.Phase.START, 0, _ -> fail("The source command owns input")));
        actions.update(update(2));
        assertTrue(actions.result(new NativeCookingSourceResult(source, true, false)));
        assertTrue(actions.sourceAdmitted());
        assertFalse(actions.query("food", _ -> fail("Drawing retains its input owner")));
        assertFalse(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, _ -> fail("Drawing retains its input owner")));
        actions.finishSourceDrawing();
        final var queries = new ArrayList<NativeCookingQuery>();
        assertTrue(actions.query("food", queries::add));
        assertEquals(2, queries.getFirst().requestSequence());
        assertEquals(2, queries.getFirst().source().updateSequence());
        assertFalse(actions.result(new NativeCookingSourceResult(source, false, false)));
        assertTrue(actions.queryPending());
    }

    @Test
    void aTapWaitsForReplacementAuthorityUnlessItArrivedBeforeTheReply() {
        for (final boolean earlyFrame : new boolean[]{false, true}) {
            final var actions = new NativeCookingActions(first, () -> 0);
            final var sent = new ArrayList<NativeCookingSourceAction>();
            assertTrue(actions.source(0, 4, 1, NativeCookingSourceAction.Kind.TAP, sent::add));
            if (earlyFrame) {
                actions.update(update(2));
            }
            assertTrue(actions.result(new NativeCookingSourceResult(sent.getFirst(), true, false)));
            assertFalse(actions.sourceDrawing());
            if (!earlyFrame) {
                assertFalse(actions.idle());
                actions.update(update(2));
            }
            assertTrue(actions.idle());
        }
    }

    @Test
    void reentrantSourceRepliesCannotSendAnotherCommandBeforeDispatchReturns() {
        final var actions = new NativeCookingActions(first, () -> 0);
        assertTrue(actions.source(0, 4, 9, NativeCookingSourceAction.Kind.DRAW, action -> {
            assertTrue(actions.result(new NativeCookingSourceResult(action, true, false)));
            assertFalse(actions.source(0, 5, 9, NativeCookingSourceAction.Kind.DRAW, _ -> fail("No nested send")));
        }));
        assertTrue(actions.sourceAdmitted());
    }

    @Test
    void aReplyWithAnotherSnapshotCannotReleaseThePendingSourceCommand() {
        final var actions = new NativeCookingActions(first, () -> 0);
        final var sent = new ArrayList<NativeCookingSourceAction>();
        assertTrue(actions.source(0, 4, 9, NativeCookingSourceAction.Kind.DRAW, sent::add));
        final var forged = new NativeCookingSourceAction(NativeCookingControl.forMessage(update(2), NativeCookingControl.Mode.ACTIVATE),
                0, 4, 9, NativeCookingSourceAction.Kind.DRAW, sent.getFirst().requestSequence());
        assertFalse(actions.result(new NativeCookingSourceResult(forged, true, false)));
        assertTrue(actions.sourcePending());
        assertFalse(actions.sourceAdmitted());
    }

    @Test
    void anAmbiguousSourceSendRetainsExactlyOneTerminalDrawingRelease() {
        final var actions = new NativeCookingActions(first, () -> 0);
        final var sent = new ArrayList<NativeCookingSourceAction>();
        assertThrows(IllegalStateException.class, () -> actions.source(0, 4, 9, NativeCookingSourceAction.Kind.DRAW, action -> {
            sent.add(action);
            throw new IllegalStateException("Transport failed after dispatch");
        }));
        assertTrue(actions.cancel(_ -> fail("No recipe release"), _ -> fail("No held release"), sent::add));
        assertFalse(actions.cancel(_ -> fail("No recipe release"), _ -> fail("No held release"), sent::add));
        assertEquals(2, sent.size());
        assertTrue(sent.getLast().continues(sent.getFirst()));
        assertFalse(actions.idle());
    }

    @Test
    void aTimedOutSourceReplyCannotReviveTheRetiredPresentation() {
        final var now = new AtomicLong();
        final var actions = new NativeCookingActions(first, now::get);
        final var sent = new ArrayList<NativeCookingSourceAction>();
        assertTrue(actions.source(0, 4, 4, NativeCookingSourceAction.Kind.TAP, sent::add));
        now.set(10_000_000_000L);
        assertTrue(actions.expired());
        assertFalse(actions.result(new NativeCookingSourceResult(sent.getFirst(), true, true)));
        assertThrows(IllegalArgumentException.class, () -> actions.update(update(2)));
        assertFalse(actions.idle());
    }

    @BeforeAll
    static void bootstrap() throws Exception {
        NativeCookingPresentationTest.bootstrap();
        first = NativeCookingPresentationTest.message(CookingUi.Family.FURNACE, 1);
    }

    @Test
    void bundleRepliesWaitForFreshAuthorityAndShareSearchAndHoldRequestOrder() {
        for (final boolean snapshotFirst : new boolean[]{false, true}) {
            final var actions = new NativeCookingActions(first, () -> 0);
            final var bundles = new ArrayList<NativeCookingBundleAction>();
            final var queries = new ArrayList<NativeCookingQuery>();
            final var holds = new ArrayList<NativeCookingHoldAction>();
            actions.presented(first, ALL_COMMANDS);
            assertTrue(actions.bundle("inventory_items", 0, NativeBundleAction.Kind.SECONDARY, 2, 3, bundles::add));
            final var action = bundles.getFirst();
            assertFalse(actions.query("ore", queries::add));
            assertFalse(actions.hold(3, NativeCookingHoldAction.Phase.START, 0, holds::add));
            assertFalse(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, _ -> fail("A bundle owns the input")));
            final var source = action.source();
            final var wrong = new NativeCookingBundleAction(new NativeCookingControl(source.menuId(), source.sequence(),
                    source.updateSequence(), source.menuRevision(), source.inventoryRevision(), source.cursorRevision() + 1,
                    NativeCookingControl.Mode.ACTIVATE), action.collection(), action.index(), action.kind(),
                    action.tooltipMode(), action.selectedCell(), action.requestSequence());
            assertFalse(actions.result(NativeCookingBundleResult.reply(wrong, true, false)));
            if (snapshotFirst) {
                actions.update(update(2));
            }
            assertTrue(actions.result(NativeCookingBundleResult.reply(action, true, false)));
            if (!snapshotFirst) {
                assertFalse(actions.idle(), "An acknowledgment alone cannot renew item authority");
                actions.update(update(2));
            }
            assertTrue(actions.idle());
            assertFalse(actions.result(NativeCookingBundleResult.reply(action, true, false)));
            assertTrue(actions.query("ore", queries::add));
            assertEquals(2, queries.getFirst().requestSequence());
            assertTrue(actions.result(new NativeCookingQueryResult(queries.getFirst(), true)));
            actions.update(update(3));
            assertTrue(actions.hold(3, NativeCookingHoldAction.Phase.START, 0, holds::add));
            assertEquals(3, holds.getFirst().requestSequence());
        }
    }

    @Test
    void nonmutatingBundleResultsKeepTheCurrentFrameUsable() {
        final var actions = new NativeCookingActions(first, () -> 0);
        final var sent = new ArrayList<NativeCookingBundleAction>();
        assertTrue(actions.bundle("hotbar_items", 0, NativeBundleAction.Kind.SECONDARY, 2, -1, sent::add));
        assertTrue(actions.result(NativeCookingBundleResult.reply(sent.getFirst(), true, true)));
        assertTrue(actions.idle());
        assertTrue(actions.query("ore", _ -> {
        }));
    }

    @Test
    void missingBundlePublicationsTimeOutAndRetirementRejectsLateResults() {
        final var clock = new AtomicLong();
        final var actions = new NativeCookingActions(first, clock::get);
        final var sent = new ArrayList<NativeCookingBundleAction>();
        assertTrue(actions.bundle("hotbar_items", 0, NativeBundleAction.Kind.PRIMARY, 0, -1, sent::add));
        assertTrue(actions.result(NativeCookingBundleResult.reply(sent.getFirst(), true, false)));
        clock.set(10_000_000_000L);
        assertTrue(actions.expired());
        assertFalse(actions.bundle("hotbar_items", 0, NativeBundleAction.Kind.PRIMARY, 0, -1, sent::add));
        actions.retire();
        assertFalse(actions.result(NativeCookingBundleResult.reply(sent.getFirst(), true, false)));
        assertEquals(1, sent.size());
    }

    @Test
    void followUpPhasesRetainOriginalAuthorityAcrossNewFramesAndOutOfOrderReplies() {
        final var actions = new NativeCookingActions(first, () -> 0);
        final var sent = new ArrayList<NativeCookingAction>();
        actions.presented(first, ALL_COMMANDS);
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        final var next = update(2);
        actions.update(next);
        assertFalse(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 1, sent::add));
        assertFalse(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 1, sent::add));
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 2, sent::add));
        assertEquals(3, sent.size());
        for (int phase = 0; phase < 3; phase++) {
            assertEquals(new NativeCookingAction(first.menuId(), first.sequence(), first.updateSequence(),
                first.menuRevision(), first.inventoryRevision(), first.cursorRevision(), 7, NativeCookingAction.Mode.PRIMARY, 1, phase, phase + 1), sent.get(phase));
        }
        actions.presented(next, ALL_COMMANDS);
        assertTrue(actions.result(new NativeCookingActionResult(sent.get(2), true, false)));
        assertFalse(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        assertTrue(actions.result(new NativeCookingActionResult(sent.get(0), true, false)));
        assertFalse(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        assertTrue(actions.result(new NativeCookingActionResult(sent.get(1), true, false)));
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        assertEquals(new NativeCookingAction(next.menuId(), next.sequence(), next.updateSequence(), next.menuRevision(),
                next.inventoryRevision(), next.cursorRevision(), 7, NativeCookingAction.Mode.PRIMARY, 1, 0, 4), sent.getLast());
    }

    @Test
    void onlyPresentedCommandsCanStartInputButUpdatedScopesCannotStrandItsRelease() {
        final var actions = new NativeCookingActions(first, () -> 0);
        final var sent = new ArrayList<NativeCookingAction>();
        assertFalse(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        actions.presented(first, new CookingUi.RecipeActionScope(Map.of(7, Set.of(NativeCookingAction.Mode.PRIMARY.button()))));
        assertFalse(actions.send(8, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        assertFalse(actions.send(7, NativeCookingAction.Mode.SECONDARY, 1, 0, sent::add));
        for (final int phase : new int[]{-1, 1, 2, 3}) {
            assertFalse(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, phase, sent::add));
        }
        assertTrue(sent.isEmpty());
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        actions.update(update(2));
        assertThrows(IllegalArgumentException.class, () -> actions.presented(first, ALL_COMMANDS));
        assertFalse(actions.send(7, NativeCookingAction.Mode.SECONDARY, 1, 2, sent::add));
        assertFalse(actions.send(8, NativeCookingAction.Mode.PRIMARY, 1, 2, sent::add));
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 2, sent::add));
        assertFalse(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 2, sent::add));
        assertEquals(2, sent.size());
    }

    @Test
    void rejectedInputsRequireNewAuthorityAndForgedRepliesCannotAcknowledgeAnotherCommand() {
        final var actions = new NativeCookingActions(first, () -> 0);
        final var sent = new ArrayList<NativeCookingAction>();
        actions.presented(first, ALL_COMMANDS);
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        final var original = sent.getFirst();
        final var forged = new NativeCookingAction(original.menuId(), original.sequence(), original.updateSequence(), original.menuRevision(),
                original.inventoryRevision(), original.cursorRevision(), original.recipeId(), NativeCookingAction.Mode.SECONDARY, 1, 0, original.requestSequence());
        assertFalse(actions.result(new NativeCookingActionResult(forged, true, true)));
        assertTrue(actions.result(new NativeCookingActionResult(original, false, true)));
        assertFalse(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 2, sent::add));
        actions.presented(first, ALL_COMMANDS);
        assertFalse(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        final var next = update(2);
        actions.update(next);
        assertFalse(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        actions.presented(next, ALL_COMMANDS);
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        assertEquals(2, sent.getLast().requestSequence());
        assertFalse(actions.result(new NativeCookingActionResult(original, true, true)));
        assertFalse(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 2, sent::add));
    }

    @Test
    void acceptedInputCannotReuseAuthorityTheCoreAlreadyConsumed() {
        final var actions = new NativeCookingActions(first, () -> 0);
        final var sent = new ArrayList<NativeCookingAction>();
        actions.presented(first, ALL_COMMANDS);
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        assertTrue(actions.result(new NativeCookingActionResult(sent.getLast(), true, false)));
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 2, sent::add));
        assertTrue(actions.result(new NativeCookingActionResult(sent.getLast(), true, false)));
        assertFalse(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        final var next = update(2);
        actions.update(next);
        actions.presented(next, ALL_COMMANDS);
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
    }

    @Test
    void secondaryAndTertiaryInputsFinishButTertiaryFollowUpRetainsPrimarySelection() {
        for (final var mode : List.of(NativeCookingAction.Mode.SECONDARY, NativeCookingAction.Mode.TERTIARY)) {
            final var actions = new NativeCookingActions(first, () -> 0);
            final var sent = new ArrayList<NativeCookingAction>();
            actions.presented(first, ALL_COMMANDS);
            assertTrue(actions.send(7, mode, 1, 0, sent::add));
            assertTrue(actions.result(new NativeCookingActionResult(sent.getLast(), true, true)));
            assertTrue(actions.send(7, mode, 1, 2, sent::add));
            assertTrue(actions.result(new NativeCookingActionResult(sent.getLast(), true, true)));
            assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
            assertTrue(actions.result(new NativeCookingActionResult(sent.getLast(), true, true)));
            assertTrue(actions.send(7, NativeCookingAction.Mode.TERTIARY, 1, 2, sent::add));
            assertTrue(actions.result(new NativeCookingActionResult(sent.getLast(), true, true)));
            assertFalse(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
            assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 2, sent::add));
            assertTrue(actions.result(new NativeCookingActionResult(sent.getLast(), true, true)));
            assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        }
    }

    @Test
    void synchronousSnapshotsAndRepliesCannotRacePendingRegistrationOrReenterSending() {
        final var actions = new NativeCookingActions(first, () -> 0);
        final var next = update(2);
        final var sent = new ArrayList<NativeCookingAction>();
        actions.presented(first, ALL_COMMANDS);
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, action -> {
            sent.add(action);
            actions.update(next);
            actions.presented(next, ALL_COMMANDS);
            assertTrue(actions.result(new NativeCookingActionResult(action, true, false)));
            assertFalse(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 2, sent::add));
        }));
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 2, action -> {
            sent.add(action);
            assertTrue(actions.result(new NativeCookingActionResult(action, true, false)));
            assertFalse(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        }));
        assertEquals(first.updateSequence(), sent.getLast().updateSequence());
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        assertEquals(next.updateSequence(), sent.getLast().updateSequence());
    }

    @Test
    void failedTransportAndTimeoutCannotRetryAmbiguousInputsOrAcceptLateReplies() {
        final var clock = new AtomicLong();
        final var actions = new NativeCookingActions(first, clock::get);
        final var sent = new ArrayList<NativeCookingAction>();
        actions.presented(first, ALL_COMMANDS);
        final var error = new IllegalStateException();
        assertSame(error, assertThrows(IllegalStateException.class, () -> actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, action -> {
            sent.add(action);
            throw error;
        })));
        assertTrue(actions.expired());
        assertFalse(actions.result(new NativeCookingActionResult(sent.getLast(), true, true)));
        assertFalse(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        assertThrows(IllegalArgumentException.class, () -> actions.presented(first, ALL_COMMANDS));

        final var waiting = new NativeCookingActions(first, clock::get);
        waiting.presented(first, ALL_COMMANDS);
        assertTrue(waiting.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        clock.set(9_999_999_999L);
        assertFalse(waiting.expired());
        clock.incrementAndGet();
        assertTrue(waiting.expired());
        assertFalse(waiting.result(new NativeCookingActionResult(sent.getLast(), true, true)));
        assertFalse(waiting.send(7, NativeCookingAction.Mode.PRIMARY, 1, 2, sent::add));
    }

    @Test
    void terminalCancellationReleasesOriginalAuthorityOnceAfterTimeoutOrAmbiguousTransport() {
        for (final boolean ambiguous : List.of(false, true)) {
            final var clock = new AtomicLong();
            final var actions = new NativeCookingActions(first, clock::get);
            actions.presented(first, ALL_COMMANDS);
            final var sent = new ArrayList<NativeCookingAction>();
            if (ambiguous) {
                assertThrows(IllegalStateException.class, () -> actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, input -> {
                    sent.add(input);
                    throw new IllegalStateException();
                }));
            } else {
                assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
                actions.update(update(2));
            }
            clock.set(10_000_000_000L);
            assertTrue(actions.expired());
            actions.retire();
            assertTrue(actions.cancel(sent::add));
            assertEquals(2, sent.size());
            final var release = sent.getLast();
            assertEquals(new NativeCookingAction(first.menuId(), first.sequence(), first.updateSequence(), first.menuRevision(),
                    first.inventoryRevision(), first.cursorRevision(), 7, NativeCookingAction.Mode.PRIMARY, 1, 2, 2), release);
            assertFalse(actions.cancel(sent::add));
            assertFalse(actions.result(new NativeCookingActionResult(release, true, true)));
            assertFalse(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        }
    }

    @Test
    void releaseAcknowledgmentsRetireCleanupButFailedReleaseTransportStillPermitsOneTerminalRelease() {
        final var actions = new NativeCookingActions(first, () -> 0);
        final var sent = new ArrayList<NativeCookingAction>();
        actions.presented(first, ALL_COMMANDS);
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        assertTrue(actions.result(new NativeCookingActionResult(sent.getLast(), true, true)));
        assertThrows(IllegalStateException.class, () -> actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 2, input -> {
            sent.add(input);
            throw new IllegalStateException();
        }));
        assertTrue(actions.cancel(sent::add));
        assertEquals(3, sent.getLast().requestSequence());
        assertEquals(first.updateSequence(), sent.getLast().updateSequence());
        assertFalse(actions.cancel(sent::add));
        for (final boolean accepted : List.of(false, true)) {
            final var complete = new NativeCookingActions(first, () -> 0);
            complete.presented(first, ALL_COMMANDS);
            assertTrue(complete.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
            assertTrue(complete.result(new NativeCookingActionResult(sent.getLast(), accepted, true)));
            if (accepted) {
                assertTrue(complete.send(7, NativeCookingAction.Mode.PRIMARY, 1, 2, sent::add));
                assertTrue(complete.result(new NativeCookingActionResult(sent.getLast(), true, true)));
            }
            assertFalse(complete.cancel(sent::add));
        }
    }

    @Test
    void cancellationCannotRetryAnAmbiguousTerminalSend() {
        final var actions = new NativeCookingActions(first, () -> 0);
        actions.presented(first, ALL_COMMANDS);
        final var sent = new ArrayList<NativeCookingAction>();
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 0, sent::add));
        assertThrows(IllegalStateException.class, () -> actions.cancel(input -> {
            sent.add(input);
            throw new IllegalStateException();
        }));
        assertEquals(2, sent.size());
        assertFalse(actions.cancel(sent::add));
    }

    @Test
    void focusStartsOnlyInItsNativeContextAndReleaseKeepsTheSelectedContext() {
        final var actions = new NativeCookingActions(first, () -> 0);
        final var sent = new ArrayList<NativeCookingAction>();
        actions.presented(first, ALL_COMMANDS);
        for (final int context : new int[]{-1, 0, 1, 3, 4}) {
            assertFalse(actions.send(7, NativeCookingAction.Mode.PRIMARY, context, 1, sent::add));
        }
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 2, 1, input -> {
            sent.add(input);
            assertTrue(actions.result(new NativeCookingActionResult(input, true, true)));
        }));
        assertFalse(actions.idle());
        assertFalse(actions.send(7, NativeCookingAction.Mode.SECONDARY, 2, 0, sent::add));
        assertFalse(actions.send(7, NativeCookingAction.Mode.PRIMARY, 2, 1, sent::add));
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 2, 0, sent::add));
        final var press = sent.getLast();
        assertFalse(actions.send(7, NativeCookingAction.Mode.PRIMARY, 2, 0, sent::add));
        final var next = update(2);
        actions.update(next);
        actions.presented(next, new CookingUi.RecipeActionScope(Map.of()));
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 2, sent::add));
        final var release = sent.getLast();
        assertEquals(press.controllerInputMode(), release.controllerInputMode());
        assertEquals(press.updateSequence(), release.updateSequence());
        assertEquals(press.cursorRevision(), release.cursorRevision());
        final var forged = new NativeCookingAction(press.menuId(), press.sequence(), press.updateSequence(), press.menuRevision(),
                press.inventoryRevision(), press.cursorRevision(), press.recipeId(), press.mode(), 1, press.eventPhase(), press.requestSequence());
        assertFalse(actions.result(new NativeCookingActionResult(forged, true, true)));
        assertTrue(actions.result(new NativeCookingActionResult(release, true, false)));
        assertTrue(actions.result(new NativeCookingActionResult(press, true, false)));
        assertEquals(3, sent.size());
        assertFalse(actions.cancel(sent::add));
    }

    @Test
    void focusCancellationReleasesItsOriginalContextAfterNewFramesOrAmbiguousTransport() {
        for (final boolean ambiguous : new boolean[]{false, true}) {
            final var actions = new NativeCookingActions(first, () -> 0);
            final var sent = new ArrayList<NativeCookingAction>();
            actions.presented(first, ALL_COMMANDS);
            if (ambiguous) {
                assertThrows(IllegalStateException.class, () -> actions.send(7, NativeCookingAction.Mode.PRIMARY, 2, 1, input -> {
                    sent.add(input);
                    throw new IllegalStateException();
                }));
            } else {
                assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 2, 1, sent::add));
                actions.update(update(2));
            }
            assertTrue(actions.cancel(sent::add));
            final var focus = sent.getFirst();
            final var release = sent.getLast();
            assertEquals(2, release.eventPhase());
            assertEquals(focus.controllerInputMode(), release.controllerInputMode());
            assertEquals(focus.updateSequence(), release.updateSequence());
            assertEquals(focus.cursorRevision(), release.cursorRevision());
            assertFalse(actions.cancel(sent::add));
            assertEquals(2, sent.size());
        }
    }

    @Test
    void aLateFocusRejectionCannotStrandTheNewerSelection() {
        final var actions = new NativeCookingActions(first, () -> 0);
        final var sent = new ArrayList<NativeCookingAction>();
        actions.presented(first, ALL_COMMANDS);
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 2, 1, sent::add));
        final var focus = sent.getFirst();
        final var next = update(2);
        actions.update(next);
        actions.presented(next, ALL_COMMANDS);
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 2, 0, sent::add));
        final var press = sent.getLast();
        assertTrue(actions.result(new NativeCookingActionResult(focus, false, false)));
        assertTrue(actions.send(7, NativeCookingAction.Mode.PRIMARY, 1, 2, sent::add));
        final var release = sent.getLast();
        assertEquals(press.updateSequence(), release.updateSequence());
        assertEquals(press.controllerInputMode(), release.controllerInputMode());
        assertTrue(actions.result(new NativeCookingActionResult(release, true, false)));
        assertTrue(actions.result(new NativeCookingActionResult(press, true, false)));
        assertFalse(actions.cancel(sent::add));
    }

    @Test
    void heldTransfersShareRequestOrderingAndRetireWithTheirOriginalOpening() {
        final var actions = new NativeCookingActions(first, () -> 0);
        final var sent = new ArrayList<NativeCookingHoldAction>();
        assertTrue(actions.hold(30, NativeCookingHoldAction.Phase.START, 0, sent::add));
        final var start = sent.getFirst();
        actions.update(update(2));
        assertFalse(actions.query("iron", _ -> fail("A held source owns input")));
        assertTrue(actions.hold(30, NativeCookingHoldAction.Phase.COMPLETE, 3, sent::add));
        assertEquals(start.source(), sent.getLast().source());
        assertFalse(actions.hold(30, NativeCookingHoldAction.Phase.COMPLETE, 3, sent::add));
        assertTrue(actions.cancel(_ -> fail("No recipe owns release"), sent::add));
        assertEquals(NativeCookingHoldAction.Phase.RETIRE, sent.getLast().phase());
        assertEquals(start.source(), sent.getLast().source());
        assertEquals(List.of(1L, 2L, 3L), sent.stream().map(NativeCookingHoldAction::requestSequence).toList());
        assertFalse(actions.result(new NativeCookingHoldResult(start, true)));
        assertFalse(actions.idle());
    }

    @Test
    void anAmbiguousHeldSendRetainsOneTerminalRetirementWithoutRetryingTheTransfer() {
        final var actions = new NativeCookingActions(first, () -> 0);
        final var sent = new ArrayList<NativeCookingHoldAction>();
        assertThrows(IllegalStateException.class, () -> actions.hold(30, NativeCookingHoldAction.Phase.START, 0, action -> {
            sent.add(action);
            throw new IllegalStateException("Transport failed after dispatch");
        }));
        assertTrue(actions.cancel(_ -> fail("No recipe owns release"), sent::add));
        assertFalse(actions.cancel(_ -> fail("No recipe owns release"), sent::add));
        assertEquals(List.of(NativeCookingHoldAction.Phase.START, NativeCookingHoldAction.Phase.RETIRE),
                sent.stream().map(NativeCookingHoldAction::phase).toList());
        assertEquals(sent.getFirst().source(), sent.getLast().source());
    }

    private static NativeCookingMessage update(final long update) {
        return new NativeCookingMessage(first.context(), first.menuId(), first.sequence(), update, update + 10, update + 20, update + 30, first.snapshot(), first.recipeItems());
    }

}
