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
package net.raphimc.viabedrock;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import org.mockito.MockedStatic;

import java.util.function.Consumer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;

public final class PacketFixtures {

    private PacketFixtures() {
    }

    public static MockedStatic<PacketWrapper> customPayload(final UserConnection user, final PacketWrapper packet) {
        final var wrappers = mockStatic(PacketWrapper.class);
        try {
            wrappers.when(() -> PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user)).thenReturn(packet);
            return wrappers;
        } catch (RuntimeException | Error failure) {
            wrappers.close();
            throw failure;
        }
    }

    public static void onInventoryRequest(final MockedStatic<PacketFactory> packets, final UserConnection user,
                                          final Consumer<ItemStackRequestInfo[]> send) {
        packets.when(() -> PacketFactory.sendBedrockInventoryRequest(eq(user), any())).thenAnswer(call -> {
            send.accept(call.getArgument(1));
            return null;
        });
    }

}
