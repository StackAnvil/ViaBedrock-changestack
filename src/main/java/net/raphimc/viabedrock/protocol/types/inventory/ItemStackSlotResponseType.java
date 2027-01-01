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
package net.raphimc.viabedrock.protocol.types.inventory;

import com.viaversion.viaversion.api.type.Type;

import io.netty.buffer.ByteBuf;

import net.raphimc.viabedrock.protocol.model.inventory.ItemStackResponseSlotInfo;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

public class ItemStackSlotResponseType extends Type<ItemStackResponseSlotInfo> {

    public ItemStackSlotResponseType() {
        super(ItemStackResponseSlotInfo.class);
    }

    @Override
    public ItemStackResponseSlotInfo read(final ByteBuf buffer) {

        final byte requestedSlot = buffer.readByte();
        final byte slot = buffer.readByte();
        final byte amount = buffer.readByte();
        final boolean hasItemNetId = buffer.readBoolean();
        if (hasItemNetId != (amount != 0)) {
            throw new IllegalArgumentException("Stack response network ID presence disagrees with amount");
        }
        final int itemNetId = hasItemNetId ? BedrockTypes.VAR_INT.read(buffer) : 0;
        final String customName = BedrockTypes.STRING.read(buffer);
        final String filteredCustomName = buffer.readBoolean() ? BedrockTypes.STRING.read(buffer) : null;
        final int durability = BedrockTypes.VAR_INT.read(buffer);

        return new ItemStackResponseSlotInfo(
                requestedSlot, slot, amount, itemNetId, customName, filteredCustomName, durability);
    }

    @Override
    public void write(final ByteBuf buffer, final ItemStackResponseSlotInfo value) {
        buffer.writeByte(value.requestedSlot());
        buffer.writeByte(value.slot());
        buffer.writeByte(value.amount());
        buffer.writeBoolean(value.amount() != 0);
        if (value.amount() != 0) {
            BedrockTypes.VAR_INT.write(buffer, value.itemNetId());
        }
        BedrockTypes.STRING.write(buffer, value.customName());
        buffer.writeBoolean(value.filteredCustomName() != null);
        if (value.filteredCustomName() != null) {
            BedrockTypes.STRING.write(buffer, value.filteredCustomName());
        }
        BedrockTypes.VAR_INT.write(buffer, value.durability());
    }

}
