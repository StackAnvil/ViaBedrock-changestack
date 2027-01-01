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
package net.raphimc.viabedrock.protocol.types.model;

import com.viaversion.nbt.tag.CompoundTag;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

final class ItemEntryTypeTest {

    @ParameterizedTest
    @ValueSource(ints = {-1, 3, 257, Integer.MIN_VALUE, Integer.MAX_VALUE})
    void preservesUnknownVersionAndFollowingComponentsAcrossRegistryTransfers(final int version) {
        final var input = Unpooled.buffer();
        final var output = Unpooled.buffer();
        try {
            BedrockTypes.STRING.write(input, "test:custom");
            input.writeShortLE(30001).writeBoolean(true);
            BedrockTypes.VAR_INT.write(input, version);
            final var data = new CompoundTag();
            data.putString("name", "custom");
            BedrockTypes.NETWORK_TAG.write(input, data);
            final var expected = input.duplicate();
            final var item = BedrockTypes.ITEM_ENTRY.read(input);
            assertFalse(input.isReadable());
            assertEquals(data, item.componentData());
            BedrockTypes.ITEM_ENTRY.write(output, item);
            assertEquals(expected, output);
        } finally {
            input.release();
            output.release();
        }
    }

}
