/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.model.recipe.ItemDescriptor;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NetworkItemDescriptorTypeTest {

    private final NetworkItemDescriptorType type = new NetworkItemDescriptorType();

    @Test
    void readsNamedIngredientWithVarintCount() {
        final ByteBuf buffer = Unpooled.buffer();
        try {
            BedrockTypes.UNSIGNED_VAR_INT.write(buffer, 1);
            BedrockTypes.STRING.write(buffer, "name");
            BedrockTypes.STRING.write(buffer, "minecraft:stone");
            BedrockTypes.VAR_INT.write(buffer, -1);
            BedrockTypes.VAR_INT.write(buffer, 2);

            assertEquals(new ItemDescriptor.ItemNameDescriptor("minecraft:stone", -1, 2), this.type.read(buffer));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void readsTagIngredientMetadataBeforeCount() {
        final ByteBuf buffer = Unpooled.buffer();
        try {
            BedrockTypes.UNSIGNED_VAR_INT.write(buffer, 1);
            BedrockTypes.STRING.write(buffer, "item_tag");
            BedrockTypes.STRING.write(buffer, "minecraft:planks");
            BedrockTypes.VAR_INT.write(buffer, (int) Short.MAX_VALUE);
            BedrockTypes.VAR_INT.write(buffer, 3);

            assertEquals(new ItemDescriptor.ItemTagDescriptor("minecraft:planks", 3), this.type.read(buffer));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

}
