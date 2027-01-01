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
package com.viaversion.viafabricplus.bedrock.input;

import com.viaversion.viaversion.api.minecraft.BlockPosition;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.level.GameType;
import net.raphimc.viabedrock.api.model.PlayerMiningInput;

/** Report the release/miss boundary that Java loses when completion clears its active target. */
public final class BedrockMiningInput {

    private BedrockMiningInput() {
    }

    public static boolean applies() {
        final Minecraft client = Minecraft.getInstance();
        return supported() && client.gameMode != null && client.gameMode.getPlayerMode() == GameType.SURVIVAL;
    }

    public static void send(final boolean continuing) {
        send(continuing, false);
    }

    public static void send(final boolean continuing, final boolean holdingFrame) {
        if (supported()) {
            ClientPlayNetworking.send(new PlayerMiningInputPayload(new PlayerMiningInput(continuing && applies(), false, holdingFrame && applies())));
        }
    }

    public static void sendProgress(final BlockPos position, final float progress) {
        if (!applies() || !ClientPlayNetworking.canSend(PlayerMiningInputPayload.Progress.TYPE)) {
            return;
        }
        final var block = new BlockPosition(position.getX(), position.getY(), position.getZ());
        final int percent = Math.clamp((int) (progress * 100F), 0, 100);
        ClientPlayNetworking.send(new PlayerMiningInputPayload.Progress(new PlayerMiningInput.Progress(block, percent)));
    }

    public static void sendInstantBreak() {
        ClientPlayNetworking.send(new PlayerMiningInputPayload(new PlayerMiningInput(true, true)));
    }

    public static void abortRestrictedClick(final BlockPos position) {
        final Minecraft client = Minecraft.getInstance();
        if (!supported() || client.gameMode == null || client.gameMode.getPlayerMode() != GameType.ADVENTURE
                || client.player == null || client.level == null
                || !client.player.blockActionRestricted(client.level, position, GameType.ADVENTURE)) {
            return;
        }

        // The normal punch supplies the miss. Only the initial click also closes the targeted block.
        client.player.connection.send(new ServerboundPlayerActionPacket(
                ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK, position, Direction.DOWN));
    }

    private static boolean supported() {
        return BedrockInputPermissions.isBedrockConnection() && Minecraft.getInstance().getConnection() != null
                && ClientPlayNetworking.canSend(PlayerMiningInputPayload.TYPE);
    }

}
