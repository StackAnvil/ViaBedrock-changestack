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
package com.viaversion.viafabricplus.bedrock.screen;

import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CommandBlockEditScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import net.raphimc.viabedrock.api.model.CommandBlockOpen;

public final class BedrockCommandBlockScreen extends CommandBlockEditScreen {

    private final Connection connection;
    private final byte containerId;
    private boolean serverClosed;

    private BedrockCommandBlockScreen(final CommandBlockEntity block, final Connection connection, final byte containerId) {
        super(block);
        this.connection = connection;
        this.containerId = containerId;
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(CommandBlockOpenPayload.TYPE, CommandBlockOpenPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, _) ->
                ClientPlayNetworking.registerReceiver(CommandBlockOpenPayload.TYPE, (payload, context) -> {
                    if (context.client().getConnection() == listener) {
                        accept(context.client(), payload.message());
                    }
                }));
    }

    private static void accept(final Minecraft client, final CommandBlockOpen message) {
        if (!BedrockInputPermissions.isBedrockConnection() || client.getConnection() == null || client.level == null) {
            return;
        }
        if (!message.open()) {
            if (client.gui.screen() instanceof BedrockCommandBlockScreen screen && screen.containerId == message.containerId()) {
                screen.serverClosed = true;
                client.gui.setScreen(null);
            }
            return;
        }
        final var position = message.position();
        if (!(client.level.getBlockEntity(new BlockPos(position.x(), position.y(), position.z())) instanceof CommandBlockEntity block)) {
            client.getConnection().send(new ServerboundContainerClosePacket(Byte.toUnsignedInt(message.containerId())));
            return;
        }
        final var screen = new BedrockCommandBlockScreen(block, client.getConnection().getConnection(), message.containerId());
        client.gui.setScreen(screen);
        screen.updateGui();
    }

    @Override
    public void removed() {
        super.removed();
        if (!this.serverClosed && this.minecraft.getConnection() != null
                && this.minecraft.getConnection().getConnection() == this.connection) {
            this.minecraft.getConnection().send(new ServerboundContainerClosePacket(Byte.toUnsignedInt(this.containerId)));
        }
    }

}
