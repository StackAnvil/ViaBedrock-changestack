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
package com.viaversion.viafabricplus.bedrock.movement.replay;

import java.util.Map;
import java.util.UUID;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.minecraft.client.player.ClientInput;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.phys.Vec2;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

final class PhysicalReplayContextTest {

    @Test
    void laterCrawlingAndNameChangesPreserveReplayedGravityAndScale() {
        final UUID id = UUID.randomUUID();
        final UUID lifetime = UUID.randomUUID();
        final var before = new NativeActorMessage.Snapshot(id, lifetime, true, 1, "minecraft:player", "old",
                1F, Set.of(ActorFlags.HAS_GRAVITY), 0, 0, null, Map.of());
        final var after = new NativeActorMessage.Snapshot(id, lifetime, true, 1, "minecraft:player", "new",
                1F, Set.of(ActorFlags.HAS_GRAVITY, ActorFlags.CRAWLING), 0, 0, null, Map.of());
        final var historical = new NativeActorMessage.Snapshot(id, lifetime, true, 1, "minecraft:player", "old",
                .5F, Set.of(), 0, 0, null, Map.of());
        try (var _ = PhysicalReplayContext.enter(null, null, Set.of())) {
            PhysicalReplayContext.actor(id, historical);
            PhysicalReplayContext.changeActor(id, before, after);
            final var updated = PhysicalReplayContext.actor(id, () -> after);
            assertEquals("new", updated.name());
            assertEquals(Set.of(ActorFlags.CRAWLING), updated.flags());
            assertEquals(.5F, updated.scale());
        }
        assertSame(after, PhysicalReplayContext.actor(id, () -> after));
    }

    @Test
    void retainsHistoricalSprintEligibilityWithoutRewindingLaterMeals() {
        final FoodData food = new FoodData();
        food.setFoodLevel(5);
        final var step = new PhysicalReplayContext.PhysicalStep(44, Set.of(), null, List.of(), () -> {
            if (PhysicalReplayContext.replaying()) {
                assertFalse(PhysicalReplayContext.foodEligibility(food, food.hasEnoughFood()));
            } else {
                PhysicalReplayContext.recordFoodEligibility(food);
            }
        });
        step.record();
        food.setFoodLevel(10);
        try (var _ = PhysicalReplayContext.enter(null, null, Set.of())) {
            step.replay();
            assertEquals(10, food.getFoodLevel());
            food.setFoodLevel(20);
            step.replay();
            assertEquals(20, food.getFoodLevel());
        }
        assertTrue(PhysicalReplayContext.foodEligibility(food, food.hasEnoughFood()));
    }

    @Test
    void confinesNetworkAndWorldOverridesToTheReplayThreadAndClosesOnFailure() throws Exception {
        assertFalse(PhysicalReplayContext.replaying());
        final Connection owned = new Connection(PacketFlow.CLIENTBOUND);
        final Connection other = new Connection(PacketFlow.CLIENTBOUND);
        try (var _ = PhysicalReplayContext.enter(null, owned, Set.of())) {
            PhysicalReplayContext.frame(8);
            assertTrue(PhysicalReplayContext.suppressesNetwork(owned));
            assertFalse(PhysicalReplayContext.suppressesNetwork(other));
            assertEquals(7, PhysicalReplayContext.completedFrame(20));
            assertFalse(CompletableFuture.supplyAsync(() -> PhysicalReplayContext.suppressesNetwork(owned))
                    .get(5, TimeUnit.SECONDS));
            assertThrows(IllegalStateException.class, () -> PhysicalReplayContext.enter(null, null, Set.of()));
        }
        assertFalse(PhysicalReplayContext.replaying());
        assertFalse(PhysicalReplayContext.suppressesNetwork(null));
        assertEquals(20, PhysicalReplayContext.completedFrame(20));
    }

    @Test
    void reusesRecordedInputAndWorldTimeWithoutPollingHardwareAgain() {
        final TestInput input = new TestInput();
        final AtomicInteger polls = new AtomicInteger();
        final var step = new PhysicalReplayContext.PhysicalStep(44, Set.of(), null, List.of(), () -> {
            PhysicalReplayContext.poll(input, () -> {
                polls.incrementAndGet();
                input.set(new Input(true, false, true, false, false, true, false), .25F, .75F);
            });
            if (PhysicalReplayContext.replaying()) {
                assertEquals(44L, PhysicalReplayContext.gameTime(null));
            }
        });
        step.record();
        final PhysicalInput expected = PhysicalInput.capture(input);
        input.set(new Input(false, true, false, true, true, false, true), -1, -1);
        try (var _ = PhysicalReplayContext.enter(null, null, Set.of())) {
            PhysicalReplayContext.frame(3);
            step.replay();
            assertEquals(expected, PhysicalInput.capture(input));
            input.set(new Input(false, false, false, false, false, false, false), 0, 0);
            step.replay();
            assertEquals(expected, PhysicalInput.capture(input));
            assertNull(PhysicalReplayContext.gameTime(null));
        }
        assertEquals(1, polls.get());
    }

    @Test
    void replaysKeyboardTurnsAtTheirInputPollWithoutTurningAgainOnRelease() {
        final TestInput input = new TestInput();
        final AtomicInteger yaw = new AtomicInteger();
        final var step = new PhysicalReplayContext.PhysicalStep(44, Set.of(), null, List.of(), () -> {
            PhysicalReplayContext.poll(input, () -> PhysicalReplayContext.applyInputRotation(() -> yaw.set(10)));
            assertEquals(10, yaw.get());
            yaw.set(15);
            PhysicalReplayContext.poll(input, () -> {
            });
            assertEquals(15, yaw.get());
        });
        step.record();
        yaw.set(0);
        try (var _ = PhysicalReplayContext.enter(null, null, Set.of())) {
            step.replay();
        }
    }

    @Test
    void failsBeforePollingHardwareWhenPhysicsRequestsAnUnrecordedInput() {
        final TestInput input = new TestInput();
        final AtomicInteger polls = new AtomicInteger();
        try (var _ = PhysicalReplayContext.enter(null, null, Set.of())) {
            assertThrows(IllegalStateException.class, () -> PhysicalReplayContext.poll(input, polls::incrementAndGet));
            assertEquals(0, polls.get());
        }
    }

    private static final class TestInput extends ClientInput implements PhysicalStateAccess.Input {
        private void set(final Input input, final float strafe, final float forward) {
            this.keyPresses = input;
            this.moveVector = new Vec2(strafe, forward);
        }

        @Override
        public void restorePhysicalInput(final PhysicalInput value) {
            this.set(value.keys(), value.strafe(), value.forward());
        }
    }

}
