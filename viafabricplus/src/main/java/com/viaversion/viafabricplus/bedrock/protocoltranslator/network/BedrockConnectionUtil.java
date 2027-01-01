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
package com.viaversion.viafabricplus.bedrock.protocoltranslator.network;

import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viafabricplus.bedrock.injection.access.IServerAddress;
import com.viaversion.viafabricplus.bedrock.lan.BedrockLanAddress;
import com.viaversion.viafabricplus.injection.access.core.IServerData;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import java.net.SocketAddress;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.raphimc.viabedrock.api.BedrockProtocolVersion;

public final class BedrockConnectionUtil {

    private BedrockConnectionUtil() {
    }

    /**
     * The version a server entry connects with, matching ViaFabricPlus: the entry's forced version, or the
     * global target when the entry has none or came from Direct Connect. Joins and status pings must agree,
     * or a saved Bedrock entry pings port 19132 but joins the Java default port 25565.
     */
    public static ProtocolVersion connectionVersion(final ServerData data) {
        final IServerData entry = (IServerData) data;
        return entry.viaFabricPlus$forcedVersion() != null && !entry.viaFabricPlus$passedDirectConnectScreen()
            ? entry.viaFabricPlus$forcedVersion()
            : ViaFabricPlus.api().targetVersion();
    }

    public static void connectNetherNet(final SocketAddress address) {
        connect(address, "Bedrock NetherNet " + address);
    }

    public static void connectLan(final BedrockLanAddress address) {
        connect(address, address.world().name());
    }

    private static void connect(final SocketAddress address, final String name) {
        final ServerAddress serverAddress = ServerAddress.parseString("nethernet.viafabricplus.localhost");
        ((IServerAddress) (Object) serverAddress).viaFabricPlusBedrock$setNetherNetAddress(address);

        final ServerData entry = new ServerData(name, serverAddress.getHost(), ServerData.Type.OTHER);
        ((IServerData) entry).viaFabricPlus$forceVersion(BedrockProtocolVersion.BEDROCK_LATEST);

        ConnectScreen.startConnecting(Minecraft.getInstance().gui.screen(), Minecraft.getInstance(), serverAddress, entry, false, null);
    }

}
