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

import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.PlayerInputPermissions;
import net.raphimc.viabedrock.api.model.PlayerPosture;
import net.raphimc.viabedrock.api.model.PlayerPrediction;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PlayerAuthInputData;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.PlayerPredictionStorage;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PlayerPredictionPacketTest {

    @Test
    void replayedPayloadCannotRebindConsumedPhysicsToAnotherInputTick() throws Exception {
        final PlayerPredictionStorage predictions = new PlayerPredictionStorage();
        final ChannelStorage channels = new ChannelStorage();
        channels.addChannels(List.of(PlayerInputPermissions.CHANNEL));
        final ProtocolInfo info = (ProtocolInfo) Proxy.newProxyInstance(ProtocolInfo.class.getClassLoader(),
                new Class<?>[]{ProtocolInfo.class}, (proxy, method, args) ->
                        method.getName().equals("getClientState") ? State.PLAY : null);
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getProtocolInfo" -> info;
                    case "get" -> args[0] == ChannelStorage.class ? channels
                            : args[0] == PlayerPredictionStorage.class ? predictions : null;
                    default -> null;
                });
        final PlayerPrediction previous = new PlayerPrediction(42, Position3f.ZERO, new Position3f(0F, -0.022315647F, 0F),
                new PlayerPosture(true, false, false), false, false, false, true, 1F, false, false);
        accept(user, previous);
        final PlayerPrediction consumed = predictions.take();
        assertEquals(previous, consumed);
        predictions.remember(91, consumed);
        assertEquals(42, predictions.clientFrame(91));

        accept(user, previous);
        final PlayerPrediction replay = predictions.take();
        assertNull(replay);
        predictions.remember(92, replay);
        assertEquals(-1, predictions.clientFrame(92));
        assertEquals(92, predictions.inputTick());
        assertEquals(-1, predictions.inputFrame());
        assertEquals(42, predictions.clientFrame(91));

        final PlayerPrediction current = new PlayerPrediction(43, Position3f.ZERO, Position3f.ZERO,
                PlayerPosture.STANDING, true, true, true, false, 1F, false, false);
        accept(user, current);
        accept(user, previous);
        final PlayerPrediction next = predictions.take();
        assertEquals(current, next);
        predictions.remember(93, next);
        assertEquals(43, predictions.clientFrame(93));
        assertEquals(43, predictions.inputFrame());
    }

    @Test
    void predictedGlideStopReportsStopGlidingOnTheFrameThatEndsTheGlide() {
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> null);
        final ClientPlayerEntity player = new ClientPlayerEntity(user, 1, UUID.randomUUID(), new PlayerAbilities(1, (byte) 0, (byte) 0));
        player.setGliding(true);

        // Native ignores a jump press in the first ten glide ticks, so the add-on reports no stop for those frames.
        ClientPlayerPackets.stopGliding(player, true, false);
        assertTrue(player.isGliding());
        assertFalse(player.authInputData().contains(PlayerAuthInputData.StopGliding));

        ClientPlayerPackets.stopGliding(player, true, true);
        assertFalse(player.isGliding());
        assertEquals(Set.of(PlayerAuthInputData.StopGliding), player.authInputData());

        // A replayed frame that carries the same stop must not report a second StopGliding.
        player.completeAuthInputFrame();
        ClientPlayerPackets.stopGliding(player, true, true);
        assertTrue(player.authInputData().isEmpty());
    }

    @Test
    void completedLandingFrameKeepsTheGlideUntilTheNextFrameStopsIt() {
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> null);
        final ClientPlayerEntity player = new ClientPlayerEntity(user, 1, UUID.randomUUID(), new PlayerAbilities(1, (byte) 0, (byte) 0));
        player.setGliding(true);
        player.setOnGround(true);

        // Native 1.26.60.5 glides through the landing frame and sends StopGliding with the next frame.
        ClientPlayerPackets.stopGliding(player, true, false);
        assertTrue(player.isGliding());
        assertTrue(player.authInputData().isEmpty());

        player.completeAuthInputFrame();
        ClientPlayerPackets.stopGliding(player, true, true);
        assertFalse(player.isGliding());
        assertEquals(Set.of(PlayerAuthInputData.StopGliding), player.authInputData());

        // Without a completed client frame, the grounded actor state still ends the glide.
        player.completeAuthInputFrame();
        player.setGliding(true);
        ClientPlayerPackets.stopGliding(player, false, false);
        assertFalse(player.isGliding());
        assertEquals(Set.of(PlayerAuthInputData.StopGliding), player.authInputData());
    }

    private static void accept(final UserConnection user, final PlayerPrediction prediction) throws Exception {
        final var input = Unpooled.buffer();
        try {
            Types.STRING.write(input, PlayerPrediction.CHANNEL);
            PlayerPrediction.TYPE.write(input, prediction);
            final var packet = new PacketWrapperImpl(ServerboundPackets26_3.CUSTOM_PAYLOAD, input, user);
            MultiStatePackets.CUSTOM_PAYLOAD_HANDLER.handle(packet);
            assertTrue(packet.isCancelled());
            assertFalse(input.isReadable());
        } finally {
            input.release();
        }
    }

}
