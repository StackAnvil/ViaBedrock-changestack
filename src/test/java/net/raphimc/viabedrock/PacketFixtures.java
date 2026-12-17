/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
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
