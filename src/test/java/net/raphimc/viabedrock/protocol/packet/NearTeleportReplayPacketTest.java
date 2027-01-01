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

import com.viaversion.viaversion.api.ViaManager;
import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.protocol.ProtocolManager;
import com.viaversion.viaversion.api.protocol.packet.PacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.ViaManagerOverride;
import net.raphimc.viabedrock.api.model.PlayerCorrection;
import net.raphimc.viabedrock.api.model.PlayerPosture;
import net.raphimc.viabedrock.api.model.PlayerPrediction;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PositionMode;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.storage.CameraEffectsStorage;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.PlayerPredictionStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Native receiver 0x1410ca380 admission, from the eight original-instruction prefix cases. */
class NearTeleportReplayPacketTest {

    private static final Position3f CURRENT = new Position3f(0.5F, 65.62F, 0F);
    private final List<PacketWrapper> sent = new ArrayList<>();
    private ViaManagerOverride viaManager;

    @BeforeEach
    void captureSentPackets() throws Exception {
        final ProtocolManager protocols = (ProtocolManager) Proxy.newProxyInstance(ProtocolManager.class.getClassLoader(),
                new Class<?>[]{ProtocolManager.class}, (proxy, method, args) -> new PacketWrapperImpl((PacketType) args[0], null, (UserConnection) args[2]) {
                    @Override
                    public void send(final Class<? extends Protocol> protocol, final boolean skipCurrentPipeline) {
                        NearTeleportReplayPacketTest.this.sent.add(this);
                    }
                });
        this.viaManager = new ViaManagerOverride((ViaManager) Proxy.newProxyInstance(ViaManager.class.getClassLoader(), new Class<?>[]{ViaManager.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("getProtocolManager")) {
                        return protocols;
                    }
                    throw new AssertionError(method.getName());
                }));
    }

    @AfterEach
    void restoreManager() throws Exception {
        if (this.viaManager != null) {
            this.viaManager.close();
        }
    }

    @Test
    void countsOnlyDescentFromTheReplayedTeleportTarget() throws Exception {
        final Fixture fixture = new Fixture(true);
        final var player = fixture.player;
        player.setInitiallySpawned();
        player.trackFall(CURRENT.add(0, -4, 0), false);
        final Position3f target = CURRENT.add(0, -5, 0);
        final var output = fixture.receive(PositionMode.Teleport, target, 0, 9, false);
        try {
            Types.VAR_INT.readPrimitive(output);
            player.confirmTeleport(Types.VAR_INT.readPrimitive(output));
            assertEquals(CURRENT, player.position());
            player.updatePlayerPosition(target.x(), target.y() - player.eyeOffset() - 0.25, target.z(), (short) 0);
            assertEquals(0.25F, player.fallDistance(), 0.00001F);
        } finally {
            output.release();
        }
    }

    @Test
    void queuesModeTwoBelowSixteenBlocksAsHistoricalTeleport() throws Exception {
        for (float distance : new float[]{0F, 0.8901727199554443F, 15.999999046325684F}) {
            this.sent.clear();
            final Fixture fixture = new Fixture(true);
            final Position3f target = CURRENT.add(0F, 0F, distance);
            final var output = fixture.receive(PositionMode.Teleport, target, 0, 9, true);
            assertEquals(ClientboundPackets26_4.PLAYER_POSITION.getId(), Types.VAR_INT.readPrimitive(output));
            final int teleportId = Types.VAR_INT.readPrimitive(output);
            assertTrue(teleportId > 0);
            assertEquals(1, this.sent.size());
            final var correction = this.sent.getFirst().get(PlayerCorrection.TYPE, 0);
            assertTrue(correction.teleport());
            assertEquals(teleportId, correction.teleportId());
            assertEquals(9, correction.timing().serverTick());
            assertEquals(target, correction.position());
            assertEquals(Position3f.ZERO, correction.motion());
            // The command waits for history replay; the live core position stays at the predicted frame.
            assertEquals(CURRENT, fixture.player.position());
            output.release();
        }
    }

    @Test
    void historicalTeleportCarriesThePacketGroundState() throws Exception {
        // Native MovePlayer command apply 0x1410ea691 passes packet onGround to OnGround set/erase 0x1410e9680.
        for (boolean onGround : new boolean[]{false, true}) {
            this.sent.clear();
            final var output = new Fixture(true).receive(PositionMode.Teleport, CURRENT.add(0F, 0F, 0.89F), 0, 9, onGround);
            assertEquals(onGround, this.sent.getFirst().get(PlayerCorrection.TYPE, 0).onGround());
            output.release();
        }
    }

    @Test
    void retainsTheResettingJavaTeleportOutsideTheNativeQueueBranch() throws Exception {
        final Case[] cases = {
            new Case(PositionMode.Teleport, 16F, 0, 9, true),
            new Case(PositionMode.Teleport, 16.000001907348633F, 0, 9, true),
            new Case(PositionMode.Respawn, 0.89F, 0, 9, true),
            new Case(PositionMode.Teleport, 0.89F, 0, 9, false),
            new Case(PositionMode.Teleport, 0.89F, 0, 7, true),
            new Case(PositionMode.Teleport, 0.89F, 0, 0, true),
            new Case(PositionMode.Teleport, 0.89F, 5, 9, true)
        };
        for (Case c : cases) {
            this.sent.clear();
            final Fixture fixture = new Fixture(c.negotiated);
            final Position3f target = CURRENT.add(0F, 0F, c.distance);
            final var output = fixture.receive(c.mode, target, c.riding, c.tick, true);
            assertEquals(ClientboundPackets26_4.PLAYER_POSITION.getId(), Types.VAR_INT.readPrimitive(output), c.toString());
            assertTrue(this.sent.isEmpty(), c.toString());
            assertEquals(target, fixture.player.position(), c.toString());
            output.release();
        }
    }

    @Test
    void consecutiveTeleportsUseTheLatestTargetUntilNewPhysicsArrives() throws Exception {
        final Fixture fixture = new Fixture(true);
        final Position3f platform = CURRENT.add(0F, 185F, 0F);
        fixture.receive(PositionMode.Teleport, platform, 0, 9, true).release();
        final Position3f target = platform.add(0F, 10F, 0F);
        fixture.receive(PositionMode.Teleport, target, 0, 10, true).release();
        assertEquals(target, fixture.player.position());
        assertTrue(this.sent.isEmpty());

        fixture.user.get(PlayerPredictionStorage.class).remember(11, new PlayerPrediction(3, Position3f.ZERO, Position3f.ZERO,
                PlayerPosture.STANDING, false, false, false, false, 1F, false, false));
        final Position3f next = target.add(1F, 0F, 0F);
        fixture.receive(PositionMode.Teleport, next, 0, 11, true).release();
        assertEquals(next, this.sent.getFirst().get(PlayerCorrection.TYPE, 0).position());
    }

    private record Case(PositionMode mode, float distance, long riding, long tick, boolean negotiated) {
    }

    private final class Fixture {
        private final ClientPlayerEntity player;
        private final UserConnection user;

        private Fixture(final boolean negotiated) {
            final ChannelStorage channels = new ChannelStorage();
            if (negotiated) {
                channels.addChannels(List.of(PlayerCorrection.CHANNEL));
            }
            final PlayerPredictionStorage predictions = new PlayerPredictionStorage();
            predictions.configureHistory(3);
            for (long tick = 8; tick <= 10; tick++) {
                predictions.remember(tick, new PlayerPrediction(tick - 8, Position3f.ZERO, Position3f.ZERO, PlayerPosture.STANDING,
                        false, false, false, false, 1F, false, false));
            }
            final EntityTracker[] trackers = new EntityTracker[1];
            final CameraEffectsStorage[] cameras = new CameraEffectsStorage[1];
            final ProtocolInfo info = (ProtocolInfo) Proxy.newProxyInstance(ProtocolInfo.class.getClassLoader(),
                    new Class<?>[]{ProtocolInfo.class}, (proxy, method, args) -> method.getName().equals("getServerState") ? State.PLAY : null);
            this.user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(), new Class<?>[]{UserConnection.class},
                    (proxy, method, args) -> {
                        if (method.getName().equals("getProtocolInfo")) {
                            return info;
                        }
                        if (!method.getName().equals("get")) {
                            return null;
                        }
                        if (args[0] == EntityTracker.class) {
                            return trackers[0];
                        } else if (args[0] == CameraEffectsStorage.class) {
                            return cameras[0];
                        } else if (args[0] == ChannelStorage.class) {
                            return channels;
                        } else if (args[0] == PlayerPredictionStorage.class) {
                            return predictions;
                        }
                        return null;
                    });
            trackers[0] = new EntityTracker(this.user);
            cameras[0] = new CameraEffectsStorage(this.user);
            this.player = trackers[0].addEntity(new ClientPlayerEntity(this.user, 1, UUID.randomUUID(),
                    new PlayerAbilities(1, (byte) 0, (byte) 0)), false);
            this.player.setPosition(CURRENT);
        }

        private ByteBuf receive(final PositionMode mode, final Position3f target, final long riding, final long tick,
                                final boolean onGround) throws Exception {
            final var input = Unpooled.buffer();
            try {
                BedrockTypes.UNSIGNED_VAR_LONG.writePrimitive(input, 1L);
                BedrockTypes.POSITION_3F.write(input, target);
                BedrockTypes.POSITION_3F.write(input, new Position3f(10F, 20F, 20F));
                input.writeByte(mode.getValue());
                input.writeBoolean(onGround);
                BedrockTypes.UNSIGNED_VAR_LONG.writePrimitive(input, riding);
                input.writeBoolean(false);
                BedrockTypes.UNSIGNED_VAR_LONG.writePrimitive(input, tick);
                final PacketWrapper packet = new PacketWrapperImpl(ClientboundBedrockPackets.MOVE_PLAYER, input, this.user);
                new TestProtocol().translate(packet);
                assertFalse(packet.isCancelled());
                assertFalse(input.isReadable());
                final var output = Unpooled.buffer();
                packet.writeToBuffer(output);
                return output;
            } finally {
                input.release();
            }
        }
    }

    private static final class TestProtocol extends BedrockProtocol {
        private TestProtocol() {
            OtherPlayerPackets.register(this);
        }

        private void translate(final PacketWrapper packet) throws Exception {
            final var mapping = this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
            mapping.applyType(packet);
            mapping.handler().handle(packet);
        }

    }

}
