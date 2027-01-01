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
package net.raphimc.viabedrock.api.model;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import net.raphimc.viabedrock.protocol.data.enums.java.InputFlag;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.packet.InputPermissionPackets;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.PlayerInputStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.UUID;

import static net.raphimc.viabedrock.api.model.PlayerInputPermissions.Control.*;
import static org.junit.jupiter.api.Assertions.*;

class PlayerInputPermissionsTest {

    @Test
    void movementParentLocksEveryMovementCategoryButKeepsCamera() {
        final var permissions = new PlayerInputPermissions(MOVEMENT.mask());
        for (var control : PlayerInputPermissions.Control.values()) {
            assertEquals(control == CAMERA, permissions.allows(control));
        }
        assertEquals(0, permissions.filterInput(127, false));
    }

    @Test
    void lateralAndDirectionalLocksDoNotDisableVerticalOrVehicleControls() {
        final var lateral = new PlayerInputPermissions(LATERAL_MOVEMENT.mask());
        assertEquals(112, lateral.filterInput(127, false));
        assertTrue(lateral.allows(MOUNT));
        assertTrue(lateral.allows(DISMOUNT));
        final var directional = new PlayerInputPermissions(FORWARD.mask() | RIGHT.mask());
        assertEquals(118, directional.filterInput(127, false));
        assertTrue(directional.allows(LATERAL_MOVEMENT));
        assertTrue(directional.allows(BACKWARD));
        assertTrue(directional.allows(LEFT));
    }

    @Test
    void sneakLockStillLetsPassengersLeaveTheirVehicle() {
        final var permissions = new PlayerInputPermissions(SNEAK.mask());
        assertEquals(95, permissions.filterInput(127, false));
        assertEquals(127, permissions.filterInput(127, true));
        assertEquals(95, new PlayerInputPermissions(SNEAK.mask() | DISMOUNT.mask()).filterInput(127, true));
        assertEquals(0, new PlayerInputPermissions(MOVEMENT.mask()).filterInput(127, true));
    }

    @Test
    void dismountRestrictionOnlySuppressesSneakWhileRiding() {
        final var permissions = new PlayerInputPermissions(DISMOUNT.mask());
        assertEquals(127, permissions.filterInput(127, false));
        assertEquals(95, permissions.filterInput(127, true));
        assertTrue(permissions.allows(SNEAK));
        assertEquals(127, new PlayerInputPermissions(MOUNT.mask()).filterInput(127, true));
    }

    @Test
    void transportPreservesUnsignedUnknownBitsAndRejectsIncompatibleOrTruncatedState() {
        final var buffer = Unpooled.buffer();
        try {
            final var permissions = new PlayerInputPermissions(Integer.MIN_VALUE | 8 | CAMERA.mask());
            PlayerInputPermissions.TYPE.write(buffer, permissions);
            assertEquals(permissions, PlayerInputPermissions.TYPE.read(buffer));
            assertFalse(buffer.isReadable());
            assertEquals(127, permissions.filterInput(127, false));
            buffer.clear();
            Types.VAR_INT.writePrimitive(buffer, 2);
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            Types.VAR_INT.writePrimitive(buffer, 0);
            assertThrows(IllegalArgumentException.class, () -> PlayerInputPermissions.TYPE.read(buffer));
            buffer.clear();
            Types.VAR_INT.writePrimitive(buffer, 1);
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION + 1);
            assertThrows(IllegalArgumentException.class, () -> PlayerInputPermissions.TYPE.read(buffer));
            buffer.clear();
            Types.VAR_INT.writePrimitive(buffer, 1);
            Types.VAR_INT.writePrimitive(buffer, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            buffer.writeByte(128);
            assertThrows(IndexOutOfBoundsException.class, () -> PlayerInputPermissions.TYPE.read(buffer));
        } finally {
            buffer.release();
        }
    }

    @Test
    void unlockingRestoresHeldStandardInputWithoutReplayingRawButtons() throws Exception {
        final var stored = new HashMap<Class<?>, Object>();
        final var user = (UserConnection) Proxy.newProxyInstance(
            getClass().getClassLoader(), new Class<?>[]{UserConnection.class},
            (proxy, method, args) -> method.getName().equals("get") ? stored.get(args[0]) : null);
        final var storage = new PlayerInputStorage(user);
        stored.put(PlayerInputStorage.class, storage);
        final var player = new ClientPlayerEntity(user, 1, UUID.randomUUID(),
            new PlayerAbilities(1, (byte) 0, (byte) 0));
        final var tracker = new EntityTracker(user);
        tracker.addEntity(player, false);
        stored.put(EntityTracker.class, tracker);
        final var protocol = new TestProtocol();
        final var held = EnumSet.of(InputFlag.FORWARD, InputFlag.JUMP);
        storage.recordStandardInput(new PlayerInput(InputFlag.FORWARD.getBit() | InputFlag.JUMP.getBit()));
        player.setInputFlags(held);
        final var previousSample = player.inputFlags();
        protocol.update(user, FORWARD.mask() | JUMP.mask());
        assertEquals(held, previousSample);
        assertTrue(player.inputFlags().isEmpty());

        storage.recordRawInput(new PlayerInput(InputFlag.SHIFT.getBit()));
        protocol.update(user, JUMP.mask());
        assertEquals(EnumSet.of(InputFlag.FORWARD), player.inputFlags());
        protocol.update(user, 0);
        assertEquals(held, player.inputFlags());

        protocol.update(user, MOVEMENT.mask());
        storage.recordStandardInput(PlayerInput.NONE);
        player.setInputFlags(EnumSet.noneOf(InputFlag.class));
        protocol.update(user, 0);
        assertTrue(player.inputFlags().isEmpty());
    }

    private static final class TestProtocol extends BedrockProtocol {
        private TestProtocol() {
            InputPermissionPackets.register(this);
        }

        private void update(final UserConnection user, final int locks) throws Exception {
            final var input = Unpooled.buffer();
            try {
                BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(input, locks);
                final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.UPDATE_CLIENT_INPUT_LOCKS, input, user);
                this.clientboundMappings.mappedPacket(State.PLAY, packet.getId()).handler().handle(packet);
                assertFalse(input.isReadable());
            } finally {
                input.release();
            }
        }
    }

}
