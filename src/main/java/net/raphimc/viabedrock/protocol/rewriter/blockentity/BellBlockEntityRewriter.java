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
package net.raphimc.viabedrock.protocol.rewriter.blockentity;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.NumberTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.api.chunk.BedrockBlockEntity;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.Direction;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;

/**
 * Bedrock animates a bell from its block actor data: the renderer swings it while "Ringing" is set, by
 * "Ticks" and the horizontal "Direction". Java starts the same swing from a bell block event.
 */
public final class BellBlockEntityRewriter {

    private static final int JAVA_RING_EVENT = 1;

    private BellBlockEntityRewriter() {
    }

    public static void sendRing(final UserConnection user, final BedrockBlockEntity previous, final BedrockBlockEntity bell) {
        if (!"Bell".equals(bell.tag().getString("id"))) {
            return;
        }
        final Direction direction = ringDirection(previous == null ? null : previous.tag(), bell.tag());
        if (direction == null) {
            return;
        }
        final BlockState javaState = BedrockProtocol.MAPPINGS.getJavaBlockStates().inverse()
                .get(user.get(ChunkTracker.class).getJavaBlockState(bell.position()));
        if (javaState == null || !javaState.identifier().equals("bell")) {
            return;
        }
        final PacketWrapper event = PacketWrapper.create(ClientboundPackets26_4.BLOCK_EVENT, user);
        event.write(Types.BLOCK_POSITION1_14, bell.position());
        event.write(Types.UNSIGNED_BYTE, (short) JAVA_RING_EVENT);
        event.write(Types.UNSIGNED_BYTE, (short) direction.verticalId());
        event.write(Types.VAR_INT, BedrockProtocol.MAPPINGS.getJavaBlocks().get(javaState.namespacedIdentifier()));
        event.send(BedrockProtocol.class);
    }

    /**
     * Returns the swing direction when the data starts a ring: the bell rings and either did not ring before or
     * restarted its tick count. Later data for the same ring only advances the native animation.
     */
    static Direction ringDirection(final CompoundTag previous, final CompoundTag current) {
        if (!ringing(current)) {
            return null;
        }
        if (previous != null && ringing(previous) && ticks(current) >= ticks(previous)) {
            return null;
        }
        // The native renderer ignores directions outside the four horizontal values.
        return current.get("Direction") instanceof NumberTag direction ? Direction.getFromHorizontalId(direction.asInt()) : null;
    }

    private static boolean ringing(final CompoundTag tag) {
        return tag.get("Ringing") instanceof NumberTag ringing && ringing.asByte() != 0;
    }

    private static int ticks(final CompoundTag tag) {
        return tag.get("Ticks") instanceof NumberTag ticks ? ticks.asInt() : 0;
    }

}
