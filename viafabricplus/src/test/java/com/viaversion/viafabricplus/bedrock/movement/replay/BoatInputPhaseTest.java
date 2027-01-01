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

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.client.player.ClientInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec2;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class BoatInputPhaseTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void vehicleAndPassengerShareOnePollAndReplayUsesTheRecordedInput() {
        final var input = new Inputs();
        final var boat = mock(Entity.class);
        input.next = new Vec2(0F, 1F);
        final var step = new PhysicalReplayContext.PhysicalStep(3, Set.of(boat), null, List.of(), () -> {
            assertTrue(PhysicalReplayContext.pollBeforeVehicle(boat, input, input::tick));
            assertTrue(PhysicalReplayContext.pollBeforeVehicle(boat, input, input::tick));
            assertEquals(new Vec2(0F, 1F), input.getMoveVector());
            PhysicalReplayContext.poll(input, input::tick);
            assertEquals(new Vec2(0F, 1F), input.getMoveVector());
        });
        step.record();
        assertEquals(1, input.polls);
        input.next = new Vec2(-1F, 0F);
        try (var _ = PhysicalReplayContext.enter(null, null, Set.of(boat))) {
            step.replay();
            step.replay();
        }
        assertEquals(1, input.polls);
        PhysicalReplayContext.poll(input, input::tick);
        assertEquals(2, input.polls);
        assertEquals(new Vec2(-1F, 0F), input.getMoveVector());
    }

    @Test
    void earlyPollDoesNotSuppressTheNextStepWhenThePassengerTickIsAbsent() {
        final var input = new Inputs();
        final var boat = mock(Entity.class);
        input.next = new Vec2(0F, 1F);
        final var vehicleOnly = new PhysicalReplayContext.PhysicalStep(3, Set.of(boat), null, List.of(),
                () -> assertTrue(PhysicalReplayContext.pollBeforeVehicle(boat, input, input::tick)));
        vehicleOnly.record();
        input.next = new Vec2(1F, 0F);
        final var next = new PhysicalReplayContext.PhysicalStep(4, Set.of(boat), null, List.of(),
                () -> PhysicalReplayContext.poll(input, input::tick));
        next.record();
        assertEquals(2, input.polls);
        try (var _ = PhysicalReplayContext.enter(null, null, Set.of(boat))) {
            vehicleOnly.replay();
            assertEquals(new Vec2(0F, 1F), input.getMoveVector());
            next.replay();
            assertEquals(new Vec2(1F, 0F), input.getMoveVector());
        }
        assertEquals(2, input.polls);
    }

    @Test
    void unrecordedVehicleInputLeavesTheNormalPollAvailable() {
        final var input = new Inputs();
        final var boat = mock(Entity.class);
        assertFalse(PhysicalReplayContext.pollBeforeVehicle(boat, input, input::tick));
        assertEquals(0, input.polls);
        PhysicalReplayContext.poll(input, input::tick);
        assertEquals(1, input.polls);
    }

    private static final class Inputs extends ClientInput implements PhysicalStateAccess.Input {
        private Vec2 next = Vec2.ZERO;
        private int polls;

        @Override
        public void tick() {
            this.polls++;
            this.moveVector = this.next;
            this.keyPresses = new Input(this.next.y > 0, this.next.y < 0,
                    this.next.x > 0, this.next.x < 0, false, false, false);
        }

        @Override
        public void restorePhysicalInput(final PhysicalInput value) {
            this.keyPresses = value.keys();
            this.moveVector = new Vec2(value.strafe(), value.forward());
        }
    }

}
