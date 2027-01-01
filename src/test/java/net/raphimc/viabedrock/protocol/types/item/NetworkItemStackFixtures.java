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
package net.raphimc.viabedrock.protocol.types.item;

import com.viaversion.viaversion.api.type.Type;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.recipe.ItemRecipeKey;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import static org.junit.jupiter.api.Assertions.assertFalse;

/** Supplied construction boundary for tests that isolate packet layout. */
public final class NetworkItemStackFixtures {

    public static final NetworkItemStackContext CONTEXT = new NetworkItemStackContext() {
        @Override
        public BedrockItem createNetworkItem(final int identifier, final short metadata, final byte amount, final int runtimeId) {
            final var item = new BedrockItem(identifier, metadata, amount);
            if (runtimeId != 0) {
                item.setBlockRuntimeId(runtimeId);
            }
            return item;
        }

        @Override
        public ItemRecipeKey recipeKey(final BedrockItem item) {
            return item != null && !item.isEmpty() ? new ItemRecipeKey(item.identifier() & 0xFFFF, item.data()) : null;
        }
    };

    private NetworkItemStackFixtures() { }

    public static BedrockItem decode(final Type<BedrockItem> codec, final int id, final int count,
                                      final int auxiliary, final int runtimeId) {
        return decode(codec, id, count, auxiliary, runtimeId, new byte[]{0, 0});
    }

    public static BedrockItem decode(final Type<BedrockItem> codec, final int id, final int count,
                                      final int auxiliary, final int runtimeId, final byte[] userData) {
        final var buffer = Unpooled.buffer();
        try {
            if (codec instanceof BedrockItemType) {
                BedrockTypes.VAR_INT.write(buffer, id);
            } else {
                buffer.writeShortLE(id);
            }
            buffer.writeShortLE(count);
            BedrockTypes.UNSIGNED_VAR_INT.write(buffer, auxiliary);
            if (codec instanceof BedrockItemType) {
                BedrockTypes.VAR_INT.write(buffer, runtimeId);
            } else {
                buffer.writeBoolean(false);
                BedrockTypes.UNSIGNED_VAR_INT.write(buffer, runtimeId);
            }
            BedrockTypes.UNSIGNED_VAR_INT.write(buffer, userData.length);
            buffer.writeBytes(userData);
            final BedrockItem item = codec.read(buffer);
            assertFalse(buffer.isReadable());
            return item;
        } finally {
            buffer.release();
        }
    }

}
