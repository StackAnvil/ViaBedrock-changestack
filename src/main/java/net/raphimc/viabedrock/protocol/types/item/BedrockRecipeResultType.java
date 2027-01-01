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
import io.netty.buffer.ByteBuf;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

/** CraftingData results keep their complete headers and clamp signed counts before Item construction. */
public final class BedrockRecipeResultType extends Type<BedrockItem> {

    private final int blockingId;
    private final RecipeResultContext context;

    public BedrockRecipeResultType(final int blockingId, final RecipeResultContext context) {
        super(BedrockItem.class);
        this.blockingId = blockingId;
        this.context = context;
    }

    @Override
    public BedrockItem read(final ByteBuf buffer) {
        final int id = BedrockTypes.VAR_INT.read(buffer);
        if (id < Short.MIN_VALUE || id > Short.MAX_VALUE) {
            throw new IllegalArgumentException("Recipe result Item IDs must fit a signed short");
        }
        final byte amount = (byte) Math.clamp(buffer.readShortLE(), 1, 64);
        final int metadata = BedrockTypes.UNSIGNED_VAR_INT.read(buffer);
        if (metadata < 0 || metadata > Short.MAX_VALUE) {
            throw new IllegalArgumentException("Recipe result auxiliary values must be between zero and 32767");
        }
        final int runtimeId = BedrockTypes.VAR_INT.read(buffer);
        final ByteBuf userData = buffer.readSlice(BedrockTypes.UNSIGNED_VAR_INT.read(buffer));
        if (id == 0 || id == -1) {
            return BedrockItem.empty();
        }
        final BedrockItem item = this.context.createRecipeResult(id, (short) metadata, amount, runtimeId);
        if (!item.isEmpty()) {
            BedrockItemType.readUserData(userData, item, this.blockingId);
        }
        return item;
    }

    @Override
    public void write(final ByteBuf buffer, final BedrockItem value) {
        throw new UnsupportedOperationException("Recipe results are clientbound-only");
    }

}
