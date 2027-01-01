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

import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalInput;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalReplayContext;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalStateAccess;
import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec2;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class BedrockBoatInputTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void landPaddlingReproducesTheTracedNativeVelocities() {
        // Velocities the native friction system read on packed ice while paddling forward from rest.
        final float slip = 0.98F;
        final float[] traced = {0.08085F, 0.155803F, 0.227789F, 0.296923F, 0.36332F, 0.427087F, 0.48833F, 0.547147F, 0.603635F, 0.657886F, 0.712684F};
        float velocity = 0F;
        for (int tick = 0; tick < traced.length; tick++) {
            // Java keeps slip, the native friction keeps slip again, and then the paddles push.
            velocity = velocity * slip * BedrockBoatInput.nativeFriction(slip, slip) + BedrockBoatInput.landForwardForce(slip, tick, false);
            assertEquals(traced[tick], velocity, 1.0E-5F);
        }
    }

    @Test
    void landTurningAndReversingFollowTheNativeSeries() {
        // Turn speeds and reverse speeds per tick from rest, from the client's own positions.
        assertTurns(0.6F, new float[]{1.188F, 1.576F, 1.716F, 1.766F, 1.784F, 1.791F}, true);
        assertTurns(0.98F, new float[]{1.94F, 3.74F, 5.467F}, true);
        // Turning a boat that already moves at 1.0 block per tick on packed ice.
        assertTurns(0.98F, new float[]{1.213F, 2.337F, 3.417F, 4.454F, 5.45F, 6.406F, 7.325F}, false);
        assertSeries(0.6F, BedrockBoatInput.landReverseForce(0.6F), new float[]{0.0074F, 0.0085F, 0.0088F, 0.0089F, 0.009F});
        assertSeries(0.98F, BedrockBoatInput.landReverseForce(0.98F), new float[]{0.0121F, 0.0211F, 0.0297F, 0.0379F, 0.0459F});
    }

    @Test
    void aPlayerPlacedOnTheNativeBoatStandsOnItsBox() {
        // BDS put the player's feet on the native top of a boat at native y 100.93, which is 0.375 above its bottom.
        final double bottom = 100.93 - 0.375;
        final var boat = BedrockBoatInput.nativeShape(EntityTypes.OAK_BOAT.getDimensions()).makeBoundingBox(60.5, bottom, 85.5);
        final var player = EntityTypes.PLAYER.getDimensions().makeBoundingBox(60.5, boat.maxY, 85.5);
        assertFalse(boat.intersects(player), "the player starts above the boat, so collision holds it up");
        assertTrue(EntityTypes.OAK_BOAT.getDimensions().makeBoundingBox(60.5, bottom, 85.5).intersects(player), "Java's taller box let it fall in");
    }

    @Test
    void waterPaddlingReachesTheNativeSpeeds() {
        // Native 1.26.60.5 per-tick distances while paddling forward on still water from rest.
        final float slip = BedrockBoatInput.NATIVE_WATER_SLIP;
        final float[] nativeSpeeds = {0.07425F, 0.13192F, 0.17863F, 0.21646F, 0.24711F, 0.27193F, 0.29204F, 0.30833F, 0.32152F, 0.33221F};
        float speed = 0F;
        for (int tick = 0; tick < nativeSpeeds.length; tick++) {
            speed = speed * BedrockBoatInput.JAVA_AIR_FRICTION * BedrockBoatInput.nativeFriction(BedrockBoatInput.JAVA_AIR_FRICTION, slip)
                    + BedrockBoatInput.landForwardForce(slip, tick, false);
            assertEquals(nativeSpeeds[tick], speed, 1.0E-4F);
        }
    }

    @Test
    void boatsLeavingAnEdgeFlyOnAtTheNativeSpeed() {
        // Native packed-ice edge: the last ground tick moved 1.47975, then every tick in the air moved 1.27037.
        float speed = 1.47975F;
        final float takeoffSlip = BedrockBoatInput.nativeSlip(Blocks.AIR.defaultBlockState());
        speed = speed * BedrockBoatInput.JAVA_AIR_FRICTION * BedrockBoatInput.nativeFriction(BedrockBoatInput.JAVA_AIR_FRICTION, takeoffSlip)
                + BedrockBoatInput.landForwardForce(takeoffSlip, 5, false);
        assertEquals(1.27037F, speed, 1.0E-5F);
        for (int tick = 0; tick < 3; tick++) {
            speed *= BedrockBoatInput.JAVA_AIR_FRICTION * BedrockBoatInput.nativeFriction(BedrockBoatInput.JAVA_AIR_FRICTION, 1F);
            assertEquals(1.27037F, speed, 1.0E-5F);
        }
        double fall = 0;
        for (final double nativeFall : new double[]{-0.0392, -0.07761, -0.11526, -0.15216}) {
            fall = BedrockBoatInput.nativeFall(fall - 0.04);
            assertEquals(nativeFall, fall, 1.0E-5);
        }
        assertEquals(0.98F, BedrockBoatInput.nativeSlip(Blocks.PACKED_ICE.defaultBlockState()));
    }

    private static void assertTurns(final float slip, final float[] nativeTurns, final boolean slow) {
        for (int tick = 1; tick < nativeTurns.length; tick++) {
            final float turn = nativeTurns[tick - 1] * slip * BedrockBoatInput.nativeFriction(slip, slip) + BedrockBoatInput.landTurnRate(slip, tick, slow);
            assertEquals(nativeTurns[tick], turn, 0.01F);
        }
    }

    private static void assertSeries(final float slip, final float force, final float[] nativeValues) {
        for (int tick = 1; tick < nativeValues.length; tick++) {
            assertEquals(nativeValues[tick], nativeValues[tick - 1] * slip * BedrockBoatInput.nativeFriction(slip, slip) + force, 0.003F);
        }
    }

    @Test
    void boatReceivesFreshInputBeforeMovementAndReplaysItAfterLiveKeysChange() {
        final var fixture = new Fixture();
        final var step = fixture.step(() -> {
            assertTrue(BedrockBoatInput.prepare(fixture.boat, fixture.player, true));
            verify(fixture.boat).setInput(true, false, true, false);
            PhysicalReplayContext.poll(fixture.input, fixture.input::tick);
        });
        step.record();
        assertEquals(1, fixture.input.polls);
        fixture.input.next = Input.EMPTY;
        clearInvocations(fixture.boat);
        try (var _ = PhysicalReplayContext.enter(fixture.level, null, Set.of(fixture.boat))) {
            step.replay();
        }
        assertEquals(1, fixture.input.polls);
        verify(fixture.boat).setInput(true, false, true, false);
    }

    @Test
    void unrelatedOrInactiveVehicleLeavesThePassengerPollUntouched() {
        final var fixture = new Fixture();
        assertFalse(BedrockBoatInput.prepare(fixture.boat, fixture.player, true));
        fixture.step(() -> {
            assertFalse(BedrockBoatInput.prepare(fixture.boat, fixture.player, false));
            when(fixture.boat.getControllingPassenger()).thenReturn(null);
            assertFalse(BedrockBoatInput.prepare(fixture.boat, fixture.player, true));
            when(fixture.boat.getControllingPassenger()).thenReturn(fixture.player);
            when(fixture.boat.isLocalInstanceAuthoritative()).thenReturn(false);
            assertFalse(BedrockBoatInput.prepare(fixture.boat, fixture.player, true));
            when(fixture.boat.isLocalInstanceAuthoritative()).thenReturn(true);
            when(fixture.boat.level()).thenReturn(mock(ClientLevel.class));
            assertFalse(BedrockBoatInput.prepare(fixture.boat, fixture.player, true));
            assertEquals(0, fixture.input.polls);
            PhysicalReplayContext.poll(fixture.input, fixture.input::tick);
        }).record();
        assertEquals(1, fixture.input.polls);
        verify(fixture.boat, never()).setInput(anyBoolean(), anyBoolean(), anyBoolean(), anyBoolean());
    }

    private static final class Fixture {
        private final ClientLevel level = mock(ClientLevel.class);
        private final LocalPlayer player = mock(LocalPlayer.class);
        private final AbstractBoat boat = mock(AbstractBoat.class);
        private final Inputs input = new Inputs();

        private Fixture() {
            this.player.input = this.input;
            when(this.player.isAlive()).thenReturn(true);
            when(this.player.level()).thenReturn(this.level);
            when(this.player.getVehicle()).thenReturn(this.boat);
            when(this.player.getRootVehicle()).thenReturn(this.boat);
            when(this.boat.isAlive()).thenReturn(true);
            when(this.boat.level()).thenReturn(this.level);
            when(this.boat.getControllingPassenger()).thenReturn(this.player);
            when(this.boat.isLocalInstanceAuthoritative()).thenReturn(true);
        }

        private PhysicalReplayContext.PhysicalStep step(final Runnable run) {
            return new PhysicalReplayContext.PhysicalStep(3, Set.of(this.boat), null, List.of(), run);
        }
    }

    private static final class Inputs extends ClientInput implements PhysicalStateAccess.Input {
        private Input next = new Input(true, false, true, false, false, false, false);
        private int polls;

        @Override
        public void tick() {
            this.polls++;
            this.keyPresses = this.next;
            this.moveVector = this.next == Input.EMPTY ? Vec2.ZERO : new Vec2(1F, 1F);
        }

        @Override
        public void restorePhysicalInput(final PhysicalInput value) {
            this.keyPresses = value.keys();
            this.moveVector = new Vec2(value.strafe(), value.forward());
        }
    }

}
