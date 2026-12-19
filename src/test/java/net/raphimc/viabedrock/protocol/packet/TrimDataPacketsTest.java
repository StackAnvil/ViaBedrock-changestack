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
package net.raphimc.viabedrock.protocol.packet;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.storage.TrimDataStorage;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TrimDataPacketsTest {

    @Test
    void readsPatternsBeforeMaterialsAndResolvesTheFirstMaterialEntry() {
        final var buffer = Unpooled.buffer();
        buffer.writeByte(1);
        string(buffer, "minecraft:coast_armor_trim_smithing_template");
        string(buffer, "coast");
        buffer.writeByte(2);
        string(buffer, "iron");
        string(buffer, "§i");
        string(buffer, "minecraft:iron_ingot");
        string(buffer, "iron");
        string(buffer, "§f");
        string(buffer, "minecraft:iron_block");

        final TrimDataStorage data = TrimDataPackets.read(buffer);
        assertEquals(List.of(new TrimDataStorage.Pattern("minecraft:coast_armor_trim_smithing_template", "coast")), data.patterns());
        assertEquals(2, data.materials().size());
        assertEquals("minecraft:iron_ingot", data.material("iron").orElseThrow().itemName());
        assertEquals(0, buffer.readableBytes());
    }

    private static void string(final ByteBuf buffer, final String value) {
        final byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        buffer.writeByte(bytes.length);
        buffer.writeBytes(bytes);
    }

}
