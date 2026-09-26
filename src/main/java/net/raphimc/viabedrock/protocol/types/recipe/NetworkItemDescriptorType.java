/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2025 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.types.recipe;

import com.viaversion.viaversion.api.type.Type;

import io.netty.buffer.ByteBuf;

import net.raphimc.viabedrock.protocol.model.recipe.ItemDescriptor;
import net.raphimc.viabedrock.protocol.model.recipe.ItemDescriptorType;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

public class NetworkItemDescriptorType extends Type<ItemDescriptor> {

    public NetworkItemDescriptorType() {
        super(ItemDescriptor.class);
    }

    @Override
    public ItemDescriptor read(final ByteBuf buffer) {
        final ItemDescriptorType type = ItemDescriptorType.getByValue(buffer.readUnsignedByte());
        if (type == null
                || type == ItemDescriptorType.DEFAULT
                || type == ItemDescriptorType.COMPLEX_ALIAS) {
            throw new IllegalArgumentException("Unknown recipe ingredient descriptor: " + type);
        }
        final ItemDescriptor descriptor =
            switch (type) {
                case INVALID -> new ItemDescriptor.InvalidDescriptor();
                case DEFERRED ->
                    new ItemDescriptor.DeferredDescriptor(
                                    BedrockTypes.STRING.read(buffer),
                                    BedrockTypes.VAR_INT.read(buffer));
                case MOLANG ->
                    new ItemDescriptor.MolangDescriptor(
                                    BedrockTypes.STRING.read(buffer), buffer.readShortLE());
                case ITEM_TAG ->
                    new ItemDescriptor.ItemTagDescriptor(BedrockTypes.STRING.read(buffer));
                default -> throw new IllegalStateException("Unexpected descriptor: " + type);
            };
        return descriptor.withAmount(buffer.readUnsignedShortLE());
    }

    @Override
    public void write(final ByteBuf buffer, final ItemDescriptor value) {
        final ItemDescriptorType type = value.getType();
        if (type == ItemDescriptorType.DEFAULT || type == ItemDescriptorType.COMPLEX_ALIAS) {
            throw new IllegalArgumentException(
                    "Descriptor cannot be encoded in protocol 2193: " + type);
        }
        buffer.writeByte(type.getValue());
        switch (type) {
            case DEFERRED -> {
                final var descriptor = (ItemDescriptor.DeferredDescriptor) value;
                BedrockTypes.STRING.write(buffer, descriptor.fullName());
                BedrockTypes.VAR_INT.write(buffer, descriptor.auxValue());
            }
            case MOLANG -> {
                final var descriptor = (ItemDescriptor.MolangDescriptor) value;
                BedrockTypes.STRING.write(buffer, descriptor.tagExpression());
                buffer.writeShortLE(descriptor.molangVersion());
            }
            case ITEM_TAG ->
                BedrockTypes.STRING.write(
                            buffer, ((ItemDescriptor.ItemTagDescriptor) value).itemTag());
            case INVALID -> { }
            default -> throw new IllegalStateException("Unexpected descriptor: " + type);
        }
        buffer.writeShortLE(value.amount());
    }

}
