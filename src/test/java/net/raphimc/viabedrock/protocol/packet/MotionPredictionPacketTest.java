/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_3;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;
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
    void translatesSpatialOptimizationVelocityAndTracksGroundState(final boolean onGround) throws Exception {
        final EntityTracker[] trackers = new EntityTracker[1];
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) ->
                        method.getName().equals("get") && args[0] == EntityTracker.class ? trackers[0] : null);
        final EntityTracker tracker = trackers[0] = new EntityTracker(user);
        final Entity entity = tracker.addEntity(new Entity(user, 21, 0x100000002L, "minecraft:player", 301,
                UUID.randomUUID(), EntityTypes26_3.PLAYER), false);
        final Position3f position = new Position3f(1F, 65F, 3F);
        entity.setPosition(position);
        entity.setOnGround(!onGround);

        final ByteBuf input = Unpooled.buffer();
        final ByteBuf output = Unpooled.buffer();
        try {
            BedrockTypes.UNSIGNED_VAR_LONG.write(input, entity.runtimeId());
            BedrockTypes.POSITION_3F.write(input, new Position3f(-0.25F, 0.5F, 1.25F));
            Types.BOOLEAN.write(input, onGround);
            final PacketWrapper packet = new PacketWrapperImpl(ClientboundBedrockPackets.MOTION_PREDICTION_HINTS, input, user);
            final TestProtocol protocol = new TestProtocol();
            protocol.translate(packet);
            packet.writeToBuffer(output);

            assertEquals(ClientboundPackets26_3.SET_ENTITY_MOTION.getId(), Types.VAR_INT.read(output));
            assertEquals(entity.javaId(), Types.VAR_INT.read(output));
            final var velocity = Types.LOW_PRECISION_VECTOR.read(output);
            assertEquals(-0.25, velocity.x(), 0.001);
            assertEquals(0.5, velocity.y(), 0.001);
            assertEquals(1.25, velocity.z(), 0.001);
            assertEquals(onGround, entity.isOnGround());
            assertEquals(position, entity.position());
            assertEquals(0, input.readableBytes());
            assertEquals(0, output.readableBytes());

            tracker.removeEntity(entity);
            final ByteBuf removedInput = Unpooled.buffer();
            try {
                BedrockTypes.UNSIGNED_VAR_LONG.write(removedInput, entity.runtimeId());
                BedrockTypes.POSITION_3F.write(removedInput, new Position3f(0F, 0F, 0F));
                Types.BOOLEAN.write(removedInput, !onGround);
                final PacketWrapper removed = new PacketWrapperImpl(ClientboundBedrockPackets.MOTION_PREDICTION_HINTS, removedInput, user);
                protocol.translate(removed);
                assertTrue(removed.isCancelled());
                assertEquals(0, removedInput.readableBytes());
                assertEquals(onGround, entity.isOnGround());
            } finally {
                removedInput.release();
            }
        } finally {
            input.release();
            output.release();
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
