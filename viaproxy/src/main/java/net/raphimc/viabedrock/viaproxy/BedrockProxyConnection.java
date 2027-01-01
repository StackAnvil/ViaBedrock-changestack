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

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;
import net.raphimc.minecraftauth.bedrock.model.MinecraftMultiplayerToken;
import net.raphimc.netminecraft.constants.ConnectionState;
import net.raphimc.netminecraft.util.EventLoops;
import net.raphimc.netminecraft.util.TransportType;
import net.raphimc.viabedrock.api.BedrockProtocolVersion;
import net.raphimc.viabedrock.netty.nethernet.BedrockHttpSignaling;
import net.raphimc.viabedrock.protocol.storage.AuthData;
import net.raphimc.viabedrock.viaproxy.address.NetherNetLanAddress;
import net.raphimc.viabedrock.viaproxy.address.NetherNetXboxAddress;
import net.raphimc.viabedrock.viaproxy.address.NetherNetXboxJsonRpcAddress;
import net.raphimc.viaproxy.ViaProxy;
import net.raphimc.viaproxy.proxy.client2proxy.Client2ProxyHandler;
import net.raphimc.viaproxy.proxy.session.ProxyConnection;
import net.raphimc.viaproxy.proxy.util.ChannelUtil;
import net.raphimc.viaproxy.saves.impl.accounts.BedrockAccount;
import net.raphimc.viaproxy.util.logging.Logger;
import org.cloudburstmc.netty.channel.nethernet.NetherNetChannelFactory;
import org.cloudburstmc.netty.channel.nethernet.config.NetherChannelOption;
import org.cloudburstmc.netty.channel.nethernet.signaling.*;
import org.cloudburstmc.netty.util.nethernet.OperatorIdentity;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.SocketAddress;

public class BedrockProxyConnection extends ProxyConnection {

    private AuthData pendingIdentity;
    private OfflineHttpLogin login;

    public BedrockProxyConnection(final ChannelInitializer<Channel> channelInitializer, final Channel c2p) {
        super(channelInitializer, c2p);
    }

    static boolean requiresHttpIdentityLogin(final SocketAddress address, final ProtocolVersion version, final ConnectionState state, final boolean online) {
        return state == ConnectionState.LOGIN && BedrockProtocolVersion.BEDROCK_LATEST.equals(version)
                && address instanceof InetSocketAddress && !(address instanceof NetherNetLanAddress) && !online;
    }

    @Override
    public ChannelFuture connectToServer(final SocketAddress address, final ProtocolVersion version) {
        if (!requiresHttpIdentityLogin(address, version, this.getC2pConnectionState(), this.getUserOptions().account() instanceof BedrockAccount)) {
            return super.connectToServer(address, version);
        }

        // ViaProxy has paused reads for the backend connection. The HTTP offer needs the Java name first.
        final Channel client = this.getC2P();
        final var result = client.newPromise();
        this.login = new OfflineHttpLogin(result, ViaProxy.getConfig().getBackend().getConnectTimeout(), hello -> {
            this.pendingIdentity = AuthData.createSelfSigned(hello.name);
            return super.connectToServer(address, version);
        });
        client.pipeline().addBefore(client.pipeline().context(Client2ProxyHandler.class).name(), null, this.login);
        ChannelUtil.restoreAutoRead(client);
        return result;
    }

    @Override
    public void setUserConnection(final UserConnection userConnection) {
        super.setUserConnection(userConnection);
        if (this.pendingIdentity != null) {
            userConnection.put(this.pendingIdentity);
            this.pendingIdentity = null;
        }
    }

    @Override
    public void setP2sConnectionState(final ConnectionState state) {
        super.setP2sConnectionState(state);
        if (state == ConnectionState.LOGIN && this.login != null) {
            // The handshake write succeeded. Run on the frontend loop before ViaProxy resumes reads.
            final OfflineHttpLogin pending = this.login;
            this.login = null;
            this.getC2P().eventLoop().execute(pending::forward);
        }
    }

    @Override
    public void initialize(final TransportType transportType, final Bootstrap bootstrap) {
        if (!BedrockProtocolVersion.BEDROCK_LATEST.equals(this.getServerVersion())) {
            super.initialize(transportType, bootstrap);
            return;
        }

        final BedrockAuthManager auth = this.getUserOptions().account() instanceof BedrockAccount account ? account.getAuthManager() : null;
        final NetherNetClientSignaling netherNetSignaling;
        final OperatorIdentity identity;
        try {
            if (this.getServerAddress() instanceof NetherNetLanAddress) {
                netherNetSignaling = new NetherNetDiscoverySignaling();
            } else if (this.getServerAddress() instanceof NetherNetXboxAddress || this.getServerAddress() instanceof NetherNetXboxJsonRpcAddress) {
                if (auth == null) {
                    this.kickClient("§cThe configured target server requires Xbox signaling, but no Minecraft: Bedrock Edition account is selected.");
                    return;
                }
                final String authorization = auth.getMinecraftSession().getUpToDate().getAuthorizationHeader();
                netherNetSignaling = this.getServerAddress() instanceof NetherNetXboxAddress ? new NetherNetXboxSignaling(authorization) : new NetherNetXboxRpcSignaling(authorization);
            } else {
                netherNetSignaling = new BedrockHttpSignaling();
            }

            if (auth != null) {
                final MinecraftMultiplayerToken multiplayerToken = auth.getMinecraftMultiplayerToken().getUpToDate();
                identity = OperatorIdentity.fromToken(auth.getSessionKeyPair(), multiplayerToken.getToken(), "https://authorization.franchise.minecraft-services.net/");
            } else if (this.pendingIdentity != null) {
                identity = OperatorIdentity.fromToken(this.pendingIdentity.getSessionKeyPair(), this.pendingIdentity.getMultiplayerToken(), "self");
            } else {
                identity = null;
            }
        } catch (final IOException e) {
            Logger.LOGGER.error("Failed to refresh Bedrock authentication", e);
            this.kickClient("§cFailed to refresh Bedrock authentication. Try again or sign in again.");
            return;
        }

        bootstrap
                .group(EventLoops.getClientEventLoop(TransportType.NIO))
                .channelFactory(NetherNetChannelFactory.client(netherNetSignaling))
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, ViaProxy.getConfig().getBackend().getConnectTimeout())
                .option(NetherChannelOption.NETHER_CLIENT_HANDSHAKE_TIMEOUT_MS, ViaProxy.getConfig().getBackend().getConnectTimeout())
                .option(NetherChannelOption.NETHER_CLIENT_MAX_HANDSHAKE_ATTEMPTS, 1)
                .option(NetherChannelOption.NETHER_CLIENT_IDENTITY, identity)
                .attr(ProxyConnection.PROXY_CONNECTION_ATTRIBUTE_KEY, this)
                .handler(this.channelInitializer);
        this.channelFuture = bootstrap.register().syncUninterruptibly();
    }

}
