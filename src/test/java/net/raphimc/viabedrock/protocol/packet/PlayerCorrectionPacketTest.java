/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.RewindType;
import net.raphimc.viabedrock.protocol.data.enums.java.Relative;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.model.Position2f;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.lang.reflect.Proxy;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PlayerCorrectionPacketTest {

    @ParameterizedTest
    @ValueSource(longs = {0, 1, 10, 11})
    void appliesAuthoritativeVelocityForEveryPoseAndCorrectionAge(final long tick) throws Exception {
        for (boolean gliding : new boolean[]{false, true}) {
            for (Position3f velocity : new Position3f[]{Position3f.ZERO, new Position3f(-0.25F, 0.5F, 1.25F)}) {
                final EntityTracker[] trackers = new EntityTracker[1];
                final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                        new Class<?>[]{UserConnection.class}, (proxy, method, args) ->
                                method.getName().equals("get") && args[0] == EntityTracker.class ? trackers[0] : null);
                final EntityTracker tracker = trackers[0] = new EntityTracker(user);
                final ClientPlayerEntity player = tracker.addEntity(new ClientPlayerEntity(user, 1,
                        UUID.randomUUID(), new PlayerAbilities(1, (byte) 0, (byte) 0)), false);
                player.setGliding(gliding);
                for (int i = 0; i < 10; i++) {
                    player.tick();
                }
                final Position3f position = new Position3f(2.5F, 65.62F, -3.5F);
                final var input = Unpooled.buffer();
                final var output = Unpooled.buffer();
                try {
                    input.writeByte(RewindType.Player.getValue());
                    BedrockTypes.POSITION_3F.write(input, position);
                    BedrockTypes.POSITION_3F.write(input, velocity);
                    BedrockTypes.POSITION_2F.write(input, new Position2f(0F, 0F));
                    input.writeBoolean(true);
                    BedrockTypes.FLOAT_LE.writePrimitive(input, 0.75F);
                    input.writeBoolean(true);
                    BedrockTypes.UNSIGNED_VAR_LONG.writePrimitive(input, tick);
                    final PacketWrapper packet = new PacketWrapperImpl(ClientboundBedrockPackets.CORRECT_PLAYER_MOVE_PREDICTION, input, user);
                    new TestProtocol().translate(packet);
                    assertFalse(packet.isCancelled());
                    packet.writeToBuffer(output);
                    assertEquals(ClientboundPackets26_3.PLAYER_POSITION.getId(), Types.VAR_INT.readPrimitive(output));
                    assertTrue(Types.VAR_INT.readPrimitive(output) < 0);
                    assertEquals(position.x(), output.readDouble());
                    assertEquals(position.y() - player.eyeOffset(), output.readDouble());
                    assertEquals(position.z(), output.readDouble());
                    assertEquals(velocity.x(), output.readDouble());
                    assertEquals(velocity.y(), output.readDouble());
                    assertEquals(velocity.z(), output.readDouble());
                    output.readFloat();
                    output.readFloat();
                    final int flags = output.readInt();
                    assertEquals(0, flags & ((1 << Relative.DELTA_X.ordinal()) | (1 << Relative.DELTA_Y.ordinal()) | (1 << Relative.DELTA_Z.ordinal())));
                    assertEquals(position, player.position());
                    assertTrue(player.isOnGround());
                    assertFalse(input.isReadable());
                    assertFalse(output.isReadable());
                } finally {
                    input.release();
                    output.release();
                }
            }
        }
    }

    private static final class TestProtocol extends BedrockProtocol {

        private TestProtocol() {
            ClientPlayerPackets.register(this);
        }

        private void translate(final PacketWrapper packet) throws Exception {
            final var mapping = this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
            mapping.applyType(packet);
            mapping.handler().handle(packet);
        }

    }

}
