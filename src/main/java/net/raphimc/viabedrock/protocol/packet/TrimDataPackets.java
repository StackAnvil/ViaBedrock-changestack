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
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.container.block.SmithingContainer;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.storage.TrimDataStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class TrimDataPackets {

    public static void register(final BedrockProtocol protocol) {
        protocol.registerClientbound(ClientboundBedrockPackets.TRIM_DATA, null, wrapper -> {
            wrapper.cancel();
            final ByteBuf buffer = Unpooled.wrappedBuffer(wrapper.read(Types.REMAINING_BYTES));
            final TrimDataStorage registry;
            try {
                registry = read(buffer);
            } catch (IllegalArgumentException | IndexOutOfBoundsException ignored) {
                // A partial update must not replace the level's last complete registry.
                return;
            } finally {
                buffer.release();
            }
            wrapper.user().put(registry);
            final InventoryTracker inventory = wrapper.user().get(InventoryTracker.class);
            if (inventory != null && inventory.getCurrentContainer() instanceof SmithingContainer smithing) {
                smithing.refreshOutput();
            }
        });
    }

    /** Protocol 2259 sends the pattern list before the material list; every field is a hashed or plain string. */
    static TrimDataStorage read(final ByteBuf buffer) {
        final int patternCount = readLength(buffer, 2);
        final List<TrimDataStorage.Pattern> patterns = new ArrayList<>();
        for (int i = 0; i < patternCount; i++) {
            final String itemName = readString(buffer);
            patterns.add(new TrimDataStorage.Pattern(itemName, readString(buffer)));
        }
        final int materialCount = readLength(buffer, 3);
        final List<TrimDataStorage.Material> materials = new ArrayList<>();
        for (int i = 0; i < materialCount; i++) {
            final String materialId = readString(buffer);
            final String color = readString(buffer);
            materials.add(new TrimDataStorage.Material(materialId, color, readString(buffer)));
        }
        return new TrimDataStorage(patterns, materials);
    }

    private static String readString(final ByteBuf buffer) {
        final int length = readLength(buffer, 1);
        return buffer.readCharSequence(length, StandardCharsets.UTF_8).toString();
    }

    private static int readLength(final ByteBuf buffer, final int minimumBytes) {
        // Each string needs at least its length prefix. Check the unsigned value before narrowing it.
        final int start = buffer.readerIndex();
        final long length = BedrockTypes.UNSIGNED_VAR_LONG.readPrimitive(buffer);
        if (buffer.readerIndex() - start > 5 || length > buffer.readableBytes() / minimumBytes) {
            throw new IllegalArgumentException("Invalid trim registry length");
        }
        return (int) length;
    }

    private TrimDataPackets() {
    }

}
