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
package com.viaversion.viafabricplus.bedrock.injection.mixin.core.integration;

import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.protocoltranslator.network.BedrockConnectionUtil;
import com.viaversion.viafabricplus.bedrock.protocoltranslator.network.NetherNetAddressParser;
import com.viaversion.viafabricplus.bedrock.protocoltranslator.network.NetherNetHttpAddress;
import com.viaversion.viafabricplus.bedrock.protocoltranslator.network.NetherNetServerStatus;
import com.viaversion.viafabricplus.injection.access.core.IServerData;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.SocketAddress;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.status.ServerStatus;
import net.minecraft.server.network.EventLoopGroupHolder;
import net.raphimc.viabedrock.api.BedrockProtocolVersion;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerStatusPinger.class)
public abstract class MixinServerStatusPinger {

    /**
     * Vanilla calls this on its server list ping pool and handles the result in two ways. An exception marks the
     * entry unreachable. A completed pong runs {@code onPongResponse}, which recomputes the state by comparing
     * {@link ServerData#protocol} with the Java client protocol. So the request blocks like vanilla's TCP connect,
     * a failure throws, and a compatible Bedrock server reports the Java protocol.
     */
    @Inject(method = "pingServer", at = @At("HEAD"), cancellable = true)
    private void pingNetherNet(final ServerData data, final Runnable onPersistentDataChange, final Runnable onPongResponse,
                               final EventLoopGroupHolder eventLoopGroupHolder, final CallbackInfo ci) {
        final ProtocolVersion version = BedrockConnectionUtil.connectionVersion(data);
        if (!BedrockProtocolVersion.BEDROCK_LATEST.equals(version)) {
            return;
        }
        SocketAddress address = NetherNetAddressParser.parse(data.ip);
        if (address == null) {
            final ServerAddress server = ServerAddress.parseString(ViaFabricPlusBedrock.impl().settings().replaceDefaultPort(data.ip, version));
            address = new NetherNetHttpAddress(server.getHost(), server.getPort());
        }
        ci.cancel();
        data.playerList = List.of();
        ((IServerData) data).viaFabricPlus$setTranslatingVersion(BedrockProtocolVersion.BEDROCK_LATEST);
        if (!(address instanceof NetherNetHttpAddress httpAddress)) {
            data.motd = Component.translatable("bedrock_nethernet.viafabricplus.status_unavailable");
            data.status = Component.empty();
            data.protocol = SharedConstants.getProtocolVersion();
            onPongResponse.run();
            return;
        }

        data.motd = Component.translatable("multiplayer.status.pinging");
        final long start = System.nanoTime();
        final NetherNetServerStatus status;
        try {
            status = NetherNetServerStatus.query(httpAddress.host(), httpAddress.port());
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while pinging " + data.ip, exception);
        }
        data.motd = Component.literal(status.name());
        data.version = Component.literal(status.version());
        // The server list shows this number as the server version and marks every other number incompatible.
        data.protocol = status.protocol() == ProtocolConstants.BEDROCK_PROTOCOL_VERSION ? SharedConstants.getProtocolVersion() : status.protocol();
        data.players = new ServerStatus.Players(status.maxPlayers(), status.players(), List.of());
        data.status = ServerStatusPinger.formatPlayerCount(status.players(), status.maxPlayers());
        data.ping = (System.nanoTime() - start) / 1_000_000L;
        onPongResponse.run();
    }

}
