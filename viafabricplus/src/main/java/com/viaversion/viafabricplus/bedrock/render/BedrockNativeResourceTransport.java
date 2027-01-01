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
package com.viaversion.viafabricplus.bedrock.render;

import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ServerboundConfigurationChannelEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.raphimc.viabedrock.api.resourcepack.NativeResourcePayloadPack;

/**
 * Requests ViaBedrock's native resource payload pack. Registering the configuration channel asks for the pack; the
 * server registering it back confirms that it sends the pack, which may exceed Java's server pack download cap.
 */
public final class BedrockNativeResourceTransport {

    private static volatile boolean uncapped;

    private BedrockNativeResourceTransport() {
    }

    public static void register() {
        PayloadTypeRegistry.clientboundConfiguration().register(Request.TYPE, Request.CODEC);
        ClientConfigurationNetworking.registerGlobalReceiver(Request.TYPE, (_, _) -> {
        });
        ServerboundConfigurationChannelEvents.REGISTER.register((_, _, _, channels) -> {
            if (channels.contains(Request.TYPE.id())) {
                uncapped = true;
            }
        });
        ClientConfigurationConnectionEvents.INIT.register((_, _) -> uncapped = false);
        ClientConfigurationConnectionEvents.DISCONNECT.register((_, _) -> uncapped = false);
        ClientPlayConnectionEvents.DISCONNECT.register((_, _) -> uncapped = false);
    }

    public static boolean active() {
        return uncapped;
    }

    /** Java's server pack download cap, lifted while connected to a server that sends the native payload pack. */
    public static int maxPackSize(final int vanilla) {
        return uncapped ? Integer.MAX_VALUE : vanilla;
    }

    public record Request() implements CustomPacketPayload {
        public static final Type<Request> TYPE = new Type<>(Identifier.parse(NativeResourcePayloadPack.CHANNEL));
        public static final StreamCodec<FriendlyByteBuf, Request> CODEC = StreamCodec.unit(new Request());

        @Override
        public Type<Request> type() {
            return TYPE;
        }
    }

}
