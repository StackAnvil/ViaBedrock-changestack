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
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.lang.reflect.Proxy;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MotionPredictionPacketTest {

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void motionPredictionHintsSendNoVelocityAndKeepGroundState(final boolean onGround) throws Exception {
        final EntityTracker[] trackers = new EntityTracker[1];
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) ->
                        method.getName().equals("get") && args[0] == EntityTracker.class ? trackers[0] : null);
        final EntityTracker tracker = trackers[0] = new EntityTracker(user);
        final Entity entity = tracker.addEntity(new Entity(user, 21, 0x100000002L, "minecraft:player", 301,
                UUID.randomUUID(), EntityTypes26_4.PLAYER), false);
        final Position3f position = new Position3f(1F, 65F, 3F);
        entity.setPosition(position);
        entity.setOnGround(!onGround);

        final ByteBuf input = Unpooled.buffer();
        try {
            BedrockTypes.UNSIGNED_VAR_LONG.write(input, entity.runtimeId());
            BedrockTypes.POSITION_3F.write(input, new Position3f(-0.25F, 0.5F, 1.25F));
            Types.BOOLEAN.write(input, onGround);
            final PacketWrapper packet = new PacketWrapperImpl(ClientboundBedrockPackets.MOTION_PREDICTION_HINTS, input, user);
            new TestProtocol().translate(packet);

            assertTrue(packet.isCancelled());
            assertEquals(!onGround, entity.isOnGround());
            assertEquals(position, entity.position());
        } finally {
            input.release();
        }
    }

    private static final class TestProtocol extends BedrockProtocol {

        private TestProtocol() {
            EntityPackets.register(this);
        }

        private void translate(final PacketWrapper packet) throws Exception {
            final var mapping = this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
            mapping.applyType(packet);
            mapping.handler().handle(packet);
        }

    }

}
