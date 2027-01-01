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
package com.viaversion.viafabricplus.bedrock.servers;

import com.viaversion.viafabricplus.bedrock.injection.access.IServerAddress;
import com.viaversion.viafabricplus.bedrock.protocoltranslator.network.NetherNetJsonRpcAddress;
import com.viaversion.viafabricplus.bedrock.servers.BedrockServerCatalog.JoinAddress;
import com.viaversion.viafabricplus.bedrock.servers.BedrockServerCatalog.Server;
import com.viaversion.viafabricplus.injection.access.core.IServerData;
import com.viaversion.viaversion.api.connection.UserConnection;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;
import net.raphimc.minecraftauth.extra.realms.model.RealmsJoinInformation;
import net.raphimc.viabedrock.api.BedrockProtocolVersion;
import net.raphimc.viabedrock.protocol.storage.MatchmakingQueue;

/** Resolves hosted experiences and connects through the transport requested by Gatherings. */
public final class BedrockServerConnection {

    private BedrockServerConnection() {
    }

    public static CompletableFuture<Void> join(final BedrockAuthManager account, final Server server) {
        final CompletableFuture<JoinAddress> destination = BedrockServerCatalog.join(account, server);
        return destination.thenCompose(address -> {
            final CompletableFuture<Void> result = new CompletableFuture<>();
            Minecraft.getInstance().execute(() -> {
                try {
                    final String protocol = address.networkProtocol();
                    final ServerAddress target;
                    if (protocol.isBlank() || protocol.equalsIgnoreCase(RealmsJoinInformation.PROTOCOL_DEFAULT)
                        || protocol.equalsIgnoreCase(RealmsJoinInformation.PROTOCOL_NETHERNET)) {
                        target = ServerAddress.parseString(address.address());
                    } else if (protocol.equalsIgnoreCase(RealmsJoinInformation.PROTOCOL_NETHERNET_JSONRPC)) {
                        target = ServerAddress.parseString("nethernet.viafabricplus.localhost");
                        ((IServerAddress) (Object) target).viaFabricPlusBedrock$setNetherNetAddress(new NetherNetJsonRpcAddress(address.address()));
                    } else {
                        throw new IllegalArgumentException("Unsupported Bedrock server transport: " + protocol);
                    }
                    final ServerData entry = new Experience(server.name(), target.getHost());
                    ((IServerData) entry).viaFabricPlus$forceVersion(BedrockProtocolVersion.BEDROCK_LATEST);
                    final Minecraft client = Minecraft.getInstance();
                    ConnectScreen.startConnecting(client.gui.screen(), client, target, entry, false, null);
                    result.complete(null);
                } catch (final Exception exception) {
                    result.completeExceptionally(exception);
                }
            });
            return result;
        });
    }

    public static void configureMatchmaking(final ServerData entry, final UserConnection user) {
        if (entry instanceof Experience) {
            user.put(new MatchmakingQueue());
        }
    }

    // A direct join can have the same name and address. Only the resolved catalog
    // entry carries the experience context into this connection attempt.

    static final class Experience extends ServerData {
        Experience(final String name, final String host) {
            super(name, host, Type.OTHER);
        }
    }

}
