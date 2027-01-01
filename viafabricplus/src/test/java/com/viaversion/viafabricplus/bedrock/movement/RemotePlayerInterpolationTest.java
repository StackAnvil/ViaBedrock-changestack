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

import net.raphimc.viabedrock.api.model.RemotePlayerMovement;
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RemotePlayerInterpolationTest {

    @Test
    void followsTheThreeCurrentNativeStateVectorStepsAcrossTheLargeMove() {
        final var interpolation = new RemotePlayerInterpolation();
        interpolation.receive(movement(0, new Position3f(1.5F, 73.24002F, 5.5F), 0, 3));
        Position3f position = new Position3f(0, 0, 5.5F);
        final Position3f[] expected = {
            new Position3f(.5F, 24.413341522216797F, 5.5F),
            new Position3f(1F, 48.826683044433594F, 5.5F),
            new Position3f(1.5F, 73.24002075195312F, 5.5F)
        };
        for (final var nativePosition : expected) {
            final var step = interpolation.tick(position, 0, 0, 0, 0, 0);
            assertEquals(nativePosition, step.position());
            assertTrue(step.clearMotion());
            position = step.position();
        }
        assertFalse(interpolation.active());
        assertFalse(interpolation.tick(position, 0, 0, 0, 0, 0).clearMotion());
    }

    @Test
    void preservesFloatRoundingThroughTheObservedSmallMove() {
        final var interpolation = new RemotePlayerInterpolation();
        interpolation.receive(movement(0, new Position3f(1.5F, 73.24002F, 4.5F), 0, 3));
        Position3f position = new Position3f(2.5F, 73.24002F, 4.5F);
        for (final float x : new float[]{2.1666667461395264F, 1.8333333730697632F, 1.5F}) {
            position = interpolation.tick(position, 0, 0, 0, 0, 0).position();
            assertEquals(x, position.x());
        }
    }

    @Test
    void finishesTheForcedActorTargetBeforeApplyingTheAgedQueuedTarget() {
        final var interpolation = new RemotePlayerInterpolation();
        interpolation.receive(movement(RemotePlayerMovement.ACTOR, new Position3f(9, 0, 0), 8, 3));
        Position3f position = interpolation.tick(Position3f.ZERO, 0, 0, 0, 0, 0).position();
        assertEquals(3F, position.x());
        interpolation.receive(movement(RemotePlayerMovement.ACTOR, new Position3f(12, 0, 0), 0, 5));
        for (final float x : new float[]{6F, 9F, 9.75F, 10.5F, 11.25F, 12F}) {
            position = interpolation.tick(position, 0, 0, 0, 0, 0).position();
            assertEquals(x, position.x());
        }
        assertFalse(interpolation.active());
    }

    @Test
    void queuedMovementSurvivesRespawnAndTeleportAfterTheirActiveCountersAreCleared() {
        for (int mode : new int[]{1, 2}) {
            final var interpolation = new RemotePlayerInterpolation();
            interpolation.receive(movement(RemotePlayerMovement.ACTOR, new Position3f(9, 0, 0), 8, 6));
            interpolation.receive(movement(RemotePlayerMovement.ACTOR, new Position3f(12, 0, 0), 0, 6));
            interpolation.receive(movement(mode, new Position3f(1, 0, 0), 0, 3));
            assertTrue(interpolation.active());
            Position3f position = new Position3f(1, 0, 0);
            final var handoff = interpolation.tick(position, 0, 0, 0, 0, 90);
            assertEquals(position, handoff.position());
            assertEquals(90F, handoff.headYaw());
            assertFalse(handoff.clearMotion());
            for (int i = 0; i < 6; i++) {
                position = interpolation.tick(position, 0, 0, 0, 0, 90).position();
            }
            assertEquals(new Position3f(12, 0, 0), position);
            assertFalse(interpolation.active());
        }
    }

    @Test
    void takesTheShortRotationArcAndDoesNotMoveForTheNegativeNativeCounter() {
        final var interpolation = new RemotePlayerInterpolation();
        final var source = movement(RemotePlayerMovement.ACTOR, new Position3f(9, 0, 0), 0, -1L);
        interpolation.receive(new RemotePlayerMovement(source.entityId(), source.uuid(), source.lifetime(), source.mode(), false,
                source.position(), new Position3f(10, 10, 10), source.originOffset(), source.flags(), source.duration(), false, source.javaTarget()));
        float yaw = 350F;
        float pitch = 350F;
        for (int i = 0; i < 3; i++) {
            final var step = interpolation.tick(Position3f.ZERO, pitch, yaw, pitch, yaw, 0);
            assertEquals(Position3f.ZERO, step.position());
            assertFalse(step.clearMotion());
            assertTrue(Math.abs(step.yaw()) <= 10F);
            pitch = step.pitch();
            yaw = step.yaw();
        }
        assertEquals(10F, yaw);
        assertTrue(interpolation.active());
        interpolation.clear();
        assertFalse(interpolation.active());
    }

    @Test
    void headOnlyUpdatesRetainPendingPositionAndBodyTargets() {
        final var interpolation = new RemotePlayerInterpolation();
        final var normal = movement(0, new Position3f(9, 0, 0), 0, 3);
        interpolation.receive(new RemotePlayerMovement(17, normal.uuid(), normal.lifetime(), 0, false,
                normal.position(), new Position3f(22.5F, 90, 90), normal.originOffset(), normal.flags(), normal.duration(), false, normal.javaTarget()));
        final var first = interpolation.tick(Position3f.ZERO, 0, 0, 0, 0, 0);
        assertEquals(new Position3f(3, 0, 0), first.position());
        assertEquals(30F, first.yaw());
        assertEquals(30F, first.headYaw());
        interpolation.receive(new RemotePlayerMovement(17, normal.uuid(), normal.lifetime(), 3, false,
                new Position3f(37, 123, 19), new Position3f(-22.75F, 135, -135.25F), normal.originOffset(), (short) 0, 0, false,
                new RemotePlayerMovement.JavaTarget(false, 0, 0, 0, 90, -22.5F, false)));
        final var second = interpolation.tick(first.position(), -22.75F, first.yaw(), 0, 0, first.headYaw());
        assertEquals(new Position3f(6, 0, 0), second.position());
        assertEquals(-.125F, second.pitch());
        assertEquals(60F, second.yaw());
        assertEquals(-52.625F, second.headYaw());
        final var last = interpolation.tick(second.position(), second.pitch(), second.yaw(), 0, 0, second.headYaw());
        assertEquals(new Position3f(9, 0, 0), last.position());
        assertEquals(22.5F, last.pitch());
        assertEquals(90F, last.yaw());
        assertEquals(-135.25F, last.headYaw());
        assertFalse(interpolation.active());
    }

    private static RemotePlayerMovement movement(final int mode, final Position3f target, final int flags, final long duration) {
        return new RemotePlayerMovement(17, new UUID(1, 2), new UUID(3, 4), mode, false, target, Position3f.ZERO, 1.62001F,
                (short) flags, duration, false, new RemotePlayerMovement.JavaTarget(mode != 3, 0, 0, 0, 0, 0, false));
    }

}
