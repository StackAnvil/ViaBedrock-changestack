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
        final int variant = BedrockTypes.UNSIGNED_VAR_INT.read(buffer);
        final ItemDescriptor descriptor;
        if (variant == 0) {
            BedrockTypes.VAR_INT.read(buffer); // empty descriptor metadata
            descriptor = new ItemDescriptor.InvalidDescriptor();
        } else if (variant == 1) {
            final String type = BedrockTypes.STRING.read(buffer);
            descriptor = switch (type) {
                case "name" -> new ItemDescriptor.ItemNameDescriptor(
                    BedrockTypes.STRING.read(buffer), BedrockTypes.VAR_INT.read(buffer));
                case "molang" -> new ItemDescriptor.MolangDescriptor(
                    BedrockTypes.STRING.read(buffer), buffer.readShortLE());
                case "item_tag" -> {
                    final String itemTag = BedrockTypes.STRING.read(buffer);
                    BedrockTypes.VAR_INT.read(buffer); // tag descriptor metadata
                    yield new ItemDescriptor.ItemTagDescriptor(itemTag);
                }
                default -> throw new IllegalArgumentException("Unknown recipe ingredient descriptor: " + type);
            };
        } else {
            throw new IllegalArgumentException("Unknown recipe ingredient variant: " + variant);
        }
        return descriptor.withAmount(BedrockTypes.VAR_INT.read(buffer));
    }

    @Override
    public void write(final ByteBuf buffer, final ItemDescriptor value) {
        final ItemDescriptorType type = value.getType();
        BedrockTypes.UNSIGNED_VAR_INT.write(buffer, type == ItemDescriptorType.INVALID ? 0 : 1);
        switch (type) {
            case ITEM_NAME -> {
                BedrockTypes.STRING.write(buffer, "name");
                final var descriptor = (ItemDescriptor.ItemNameDescriptor) value;
                BedrockTypes.STRING.write(buffer, descriptor.fullName());
                BedrockTypes.VAR_INT.write(buffer, descriptor.auxValue());
            }
            case MOLANG -> {
                BedrockTypes.STRING.write(buffer, "molang");
                final var descriptor = (ItemDescriptor.MolangDescriptor) value;
                BedrockTypes.STRING.write(buffer, descriptor.tagExpression());
                buffer.writeShortLE(descriptor.molangVersion());
            }
            case ITEM_TAG -> {
                BedrockTypes.STRING.write(buffer, "item_tag");
                BedrockTypes.STRING.write(
                    buffer, ((ItemDescriptor.ItemTagDescriptor) value).itemTag());
                BedrockTypes.VAR_INT.write(buffer, (int) Short.MAX_VALUE);
            }
            case INVALID -> BedrockTypes.VAR_INT.write(buffer, (int) Short.MAX_VALUE);
        }
        BedrockTypes.VAR_INT.write(buffer, value.amount());
    }

}
