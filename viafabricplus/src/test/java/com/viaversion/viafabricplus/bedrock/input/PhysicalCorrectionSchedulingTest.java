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

import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockTeleportTravel;
import com.viaversion.viafabricplus.bedrock.movement.BedrockTeleportTravel;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalActorState;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalGraphState;
import net.pistonmaster.stackanvil.movement.PhysicalReplayHistory;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.Bootstrap;
import net.pistonmaster.stackanvil.movement.MovementCorrectionTiming;
import net.raphimc.viabedrock.api.model.PlayerCorrection;
import net.raphimc.viabedrock.protocol.model.Position2f;
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

import java.lang.reflect.Method;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.*;

final class PhysicalCorrectionSchedulingTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @ParameterizedTest
    @EnumSource(CorrectionCase.class)
    void discardsMatchingCorrectionsOnCleanHistoryWhileRetainingFutureCommands(final CorrectionCase example) throws ReflectiveOperationException {
        try (var fixture = new Fixture()) {
            fixture.schedule(example.tick, example.position, example.ground);
            assertEquals(example.replay, fixture.history.needsReplay());
            // A discarded command must also stay absent from a later rewind.
            fixture.history.markDirty(15);
            assertTrue(fixture.history.replay());
            if (example.replay || example.tick > 105) {
                verify(fixture.player).setPos((double) example.position, 1D, 2D);
            } else {
                verify(fixture.player, never()).setPos(anyDouble(), anyDouble(), anyDouble());
            }
            clearInvocations(fixture.player);
            fixture.history.complete(21);
            fixture.history.begin(22);
            assertEquals(example.deferred, fixture.history.needsReplay());
            assertEquals(example.deferred, fixture.history.replay());
            if (example.deferred) {
                verify(fixture.player).setPos((double) example.position, 1D, 2D);
            } else {
                verify(fixture.player, never()).setPos(anyDouble(), anyDouble(), anyDouble());
            }
        }
    }

    @ParameterizedTest
    @ValueSource(longs = {100, 105, 106})
    void keepsCompletedAndOpenCommandMasksSeparateAcrossRewinds(final long priorTick) throws ReflectiveOperationException {
        try (var fixture = new Fixture()) {
            fixture.schedule(priorTick, 200.25F, false);
            fixture.schedule(105, 200F, false);
            assertEquals(priorTick == 100, fixture.history.replay());
            if (priorTick == 100) {
                verify(fixture.player).setPos(200.25D, 1D, 2D);
                verify(fixture.player, times(1)).setPos(anyDouble(), anyDouble(), anyDouble());
            } else {
                verify(fixture.player, never()).setPos(anyDouble(), anyDouble(), anyDouble());
            }
            fixture.history.complete(21);
            fixture.history.begin(22);
            assertTrue(fixture.history.replay());
            if (priorTick == 100) {
                final var order = inOrder(fixture.player);
                order.verify(fixture.player).setPos(200.25D, 1D, 2D);
                order.verify(fixture.player).setPos(200D, 1D, 2D);
            } else {
                // Only the command retained for the now-completed input runs here.
                verify(fixture.player).setPos(priorTick == 105 ? 200.25D : 200D, 1D, 2D);
            }
            verify(fixture.player, times(priorTick == 100 ? 2 : 1)).setPos(anyDouble(), anyDouble(), anyDouble());
        }
    }

    @Test
    void completingTheNextInputDoesNotRestoreTheComparisonMaskClearedByReplay() throws ReflectiveOperationException {
        try (var fixture = new Fixture()) {
            fixture.schedule(105, 200.25F, false);
            assertFalse(fixture.history.replay());
            fixture.history.complete(21);
            fixture.history.begin(22);
            assertTrue(fixture.history.replay());
            clearInvocations(fixture.player);
            fixture.schedule(106, 200F, false);
            assertFalse(fixture.history.needsReplay());
            fixture.history.complete(22);
            fixture.history.begin(23);
            fixture.schedule(107, 200F, false);
            assertFalse(fixture.history.needsReplay());
            verify(fixture.player, never()).setPos(anyDouble(), anyDouble(), anyDouble());
            fixture.history.clear();
            fixture.seedHistory();
            fixture.schedule(105, 200F, false);
            assertFalse(fixture.history.needsReplay());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void historicalReplayClearsOnlyMasksWhoseCommandsWereEligible(final boolean currentCommand) throws ReflectiveOperationException {
        try (var fixture = new Fixture()) {
            fixture.schedule(100, 200.25F, false);
            if (currentCommand) {
                fixture.schedule(105, 200F, false);
            }
            assertTrue(fixture.history.replay());
            fixture.history.complete(21);
            fixture.history.begin(22);
            clearInvocations(fixture.player);
            fixture.schedule(106, 200F, false);
            assertEquals(currentCommand, fixture.history.needsReplay());
            if (currentCommand) {
                assertTrue(fixture.history.replay());
                verify(fixture.player).setPos(200D, 1D, 2D);
                assertFalse(fixture.history.needsReplay());
            } else {
                fixture.history.markDirty(22);
                assertTrue(fixture.history.replay());
                verify(fixture.player, never()).setPos(anyDouble(), anyDouble(), anyDouble());
            }
        }
    }

    // Tick 105 is the last input. A late teleport can rewind several ticks of travel before the acknowledgment.
    @ParameterizedTest
    @ValueSource(longs = {100, 104, 105, 106})
    void acknowledgesTheTeleportTargetEvenAfterReplayingMovement(final long tick) throws ReflectiveOperationException {
        try (var fixture = new Fixture()) {
            fixture.scheduleTeleport(tick, 200.25F);
            if (fixture.history.needsReplay()) {
                assertTrue(fixture.history.replay());
            }
            fixture.applyLiveCommands();
            assertEquals(200.25D, fixture.playerX);
            assertTrue(fixture.travel.skipsTravel());
            fixture.history.complete(21);
            fixture.history.begin(22);
            assertFalse(fixture.history.needsReplay());
        }
    }

    @Test
    void teleportToTheMatchingRetainedPositionStillStopsCurrentTravel() throws ReflectiveOperationException {
        try (var fixture = new Fixture(Position3f.ZERO)) {
            fixture.scheduleTeleport(100, 200F);
            if (fixture.history.needsReplay()) {
                assertTrue(fixture.history.replay());
            }
            fixture.applyLiveCommands();
            assertEquals(200D, fixture.playerX);
            assertTrue(fixture.travel.skipsTravel());
        }
    }

    private static final class Fixture implements AutoCloseable {
        private final LocalPlayer player = mock(LocalPlayer.class, withSettings().extraInterfaces(IBedrockTeleportTravel.class));
        private final BedrockTeleportTravel travel = new BedrockTeleportTravel();
        private final ClientLevel level = mock(ClientLevel.class);
        private final UUID uuid = UUID.randomUUID();
        private final UUID lifetime = UUID.randomUUID();
        private final MockedStatic<BedrockActorState> nativeState = mockStatic(BedrockActorState.class);
        private final PhysicalReplayHistory<PhysicalGraphState> history;
        private final Object session;
        private final Method schedule;
        private final Method applyLiveCommands;

        private double playerX = 200D;

        private Fixture() throws ReflectiveOperationException {
            this(new Position3f(.25F, .5F, .75F));
        }

        private Fixture(final Position3f motion) throws ReflectiveOperationException {
            doAnswer(call -> {
                this.playerX = call.getArgument(0);
                return null;
            }).when(this.player).setPos(anyDouble(), anyDouble(), anyDouble());
            when(((IBedrockTeleportTravel) this.player).viaFabricPlusBedrock$teleportTravel()).thenReturn(this.travel);
            when(this.player.level()).thenReturn(this.level);
            when(this.player.getId()).thenReturn(1);
            when(this.player.getUUID()).thenReturn(this.uuid);
            this.nativeState.when(() -> BedrockActorState.liveLifetime(this.uuid)).thenReturn(this.lifetime);
            final var values = new PhysicalActorState.CorrectionValues(new Position3f(200F, 1F, 2F),
                    motion, false, new Position2f(20F, 70F), null, false, false, null);
            final var target = mock(PhysicalActorState.class);
            when(target.correction()).thenReturn(values);
            final var graph = mock(PhysicalGraphState.class);
            when(graph.correctionTarget(eq(this.player), eq(this.player), any(), anyLong())).thenReturn(target);
            this.history = new PhysicalReplayHistory<>(8, () -> graph, state -> state,
                    _ -> {
                    }, (_, _) -> () -> {
                    }, _ -> true, _ -> {
                    }, _ -> {
                    });
            this.seedHistory();
            // Keep the production scheduler and journal together; supply only the captured actor graph.
            final var sessionType = Class.forName(BedrockPhysicalReplay.class.getName() + "$Session");
            final var constructor = sessionType.getDeclaredConstructor(LocalPlayer.class);
            constructor.setAccessible(true);
            this.session = constructor.newInstance(this.player);
            final var historyField = sessionType.getDeclaredField("history");
            historyField.setAccessible(true);
            historyField.set(this.session, this.history);
            this.schedule = sessionType.getDeclaredMethod("scheduleCorrection", PlayerCorrection.class);
            this.schedule.setAccessible(true);
            this.applyLiveCommands = sessionType.getDeclaredMethod("applyLiveCommands");
            this.applyLiveCommands.setAccessible(true);
        }

        private void seedHistory() {
            for (long frame = 15; frame <= 20; frame++) {
                this.history.begin(frame);
                // Each retained frame is one physical tick, which ends the travel filter.
                this.history.record(() -> this.travel.runTick(() -> {
                    if (!this.travel.skipsTravel()) {
                        this.playerX += .25D;
                    }
                }));
                this.history.complete(frame);
            }
            this.history.begin(21);
        }

        private void schedule(final long tick, final float position, final boolean ground) throws ReflectiveOperationException {
            this.schedule.invoke(this.session, new PlayerCorrection(1, this.uuid, this.lifetime, 1, -1,
                    new MovementCorrectionTiming(tick, 105, 20, 100, -1),
                    new Position3f(position, 1F, 2F), new Position3f(.25F, .5F, .75F),
                    new Position2f(20F, 70F), null, 0F, 0F, ground));
        }

        private void scheduleTeleport(final long tick, final float position) throws ReflectiveOperationException {
            this.schedule.invoke(this.session, PlayerCorrection.teleport(1, this.uuid, this.lifetime, 1,
                    new MovementCorrectionTiming(tick, 105, 20, 100, -1), new Position3f(position, 1F, 2F), 0F, false));
        }

        private void applyLiveCommands() throws ReflectiveOperationException {
            this.applyLiveCommands.invoke(this.session);
        }

        @Override
        public void close() {
            this.nativeState.close();
        }
    }

    private enum CorrectionCase {
        CURRENT_MATCH(105, 200F, false, false, false),
        CURRENT_POSITION(105, 200.25F, false, false, true),
        CURRENT_GROUND(105, 200F, true, false, true),
        HISTORICAL_MATCH(100, 200F, false, false, false),
        HISTORICAL_POSITION(100, 200.25F, false, true, false),
        FUTURE_POSITION(106, 200.25F, false, false, false),
        FUTURE_MATCH(106, 200F, false, false, false);

        private final long tick;
        private final float position;
        private final boolean ground;
        private final boolean replay;
        private final boolean deferred;

        CorrectionCase(final long tick, final float position, final boolean ground, final boolean replay, final boolean deferred) {
            this.tick = tick;
            this.position = position;
            this.ground = ground;
            this.replay = replay;
            this.deferred = deferred;
        }
    }

}
