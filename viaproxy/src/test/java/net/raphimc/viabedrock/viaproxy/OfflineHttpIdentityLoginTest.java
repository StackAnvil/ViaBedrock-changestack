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
package net.raphimc.viabedrock.viaproxy;

import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import io.netty.channel.embedded.EmbeddedChannel;
import net.raphimc.netminecraft.constants.ConnectionState;
import net.raphimc.netminecraft.constants.IntendedState;
import net.raphimc.netminecraft.packet.impl.login.C2SLoginHelloPacket;
import net.raphimc.netminecraft.packet.impl.status.C2SStatusRequestPacket;
import net.raphimc.viabedrock.api.BedrockProtocolVersion;
import net.raphimc.viabedrock.viaproxy.address.NetherNetLanAddress;
import net.raphimc.viabedrock.viaproxy.address.NetherNetXboxAddress;
import net.raphimc.viabedrock.viaproxy.address.NetherNetXboxJsonRpcAddress;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.*;

final class OfflineHttpIdentityLoginTest {

    private final EmbeddedChannel channel = new EmbeddedChannel();
    private final List<C2SLoginHelloPacket> received = new ArrayList<>();

    private OfflineHttpLogin install() {
        final var pending = new OfflineHttpLogin(this.channel.newPromise(), 500, hello -> {
            this.received.add(hello);
            return this.channel.newSucceededFuture();
        });
        this.channel.pipeline().addLast(pending);
        return pending;
    }

    @AfterEach
    void release() {
        this.channel.finishAndReleaseAll();
    }

    @Test
    void onlyOfflineBedrockHttpLoginAndTransferRequireAnEarlyIdentity() {
        final SocketAddress http = new InetSocketAddress("127.0.0.1", 19132);
        final List<SocketAddress> nonHttp = List.of(new NetherNetLanAddress("127.0.0.1", 19132), new NetherNetXboxAddress("123"), new NetherNetXboxJsonRpcAddress("123"));
        for (final IntendedState state : List.of(IntendedState.LOGIN, IntendedState.TRANSFER)) {
            assertTrue(BedrockProxyConnection.requiresHttpIdentityLogin(http, BedrockProtocolVersion.BEDROCK_LATEST, state.getConnectionState(), false));
            assertFalse(BedrockProxyConnection.requiresHttpIdentityLogin(http, BedrockProtocolVersion.BEDROCK_LATEST, state.getConnectionState(), true));
            for (final SocketAddress address : nonHttp) {
                assertFalse(BedrockProxyConnection.requiresHttpIdentityLogin(address, BedrockProtocolVersion.BEDROCK_LATEST, state.getConnectionState(), false));
            }
            assertFalse(BedrockProxyConnection.requiresHttpIdentityLogin(http, ProtocolVersion.v26_4, state.getConnectionState(), false));
        }
        assertFalse(BedrockProxyConnection.requiresHttpIdentityLogin(http, BedrockProtocolVersion.BEDROCK_LATEST, ConnectionState.STATUS, false));
    }

    @Test
    void forwardsOneHelloOnlyAfterTheBackendHandshake() {
        final var pending = this.install();
        final var hello = new C2SLoginHelloPacket();
        assertFalse(this.channel.writeInbound(hello));
        assertEquals(List.of(hello), this.received);
        assertFalse(this.channel.config().isAutoRead());
        this.channel.advanceTimeBy(1, TimeUnit.SECONDS);
        this.channel.runScheduledPendingTasks();
        pending.forward();
        pending.forward();
        assertSame(hello, this.channel.readInbound());
        assertNull(this.channel.readInbound());
    }

    @Test
    void disconnectDropsTheWaitWithoutConnecting() {
        final var result = this.channel.newPromise();
        this.channel.pipeline().addLast(new OfflineHttpLogin(result, 500, packet -> fail()));
        this.channel.close();
        assertTrue(result.isCancelled());
    }

    @Test
    void unexpectedPacketClosesTheClientWithoutConnecting() {
        this.install();
        this.channel.writeInbound(new C2SStatusRequestPacket());
        assertFalse(this.channel.isActive());
        assertTrue(this.received.isEmpty());
    }

    @Test
    void missingHelloFailsTheConnectionWithinTheBackendTimeout() {
        final var result = this.channel.newPromise();
        this.channel.pipeline().addLast(new OfflineHttpLogin(result, 500, packet -> fail()));
        this.channel.advanceTimeBy(1, TimeUnit.SECONDS);
        this.channel.runScheduledPendingTasks();
        assertInstanceOf(TimeoutException.class, result.cause());
    }

}
