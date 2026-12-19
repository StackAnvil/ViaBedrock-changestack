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
import net.raphimc.viabedrock.api.model.MapDecorationsMessage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class MapDecorationPacketsTest {

    @Test
    void nativeIconsSelectJavaDecorationsWithTheSameArtwork() {
        assertEquals(26, MapPackets.javaDecorationType(4, false)); // red X cell -> red_x
        assertEquals(5, MapPackets.javaDecorationType(5, false)); // red triangle -> target_point
        assertEquals(6, MapPackets.javaDecorationType(6, false)); // player_off_map
        assertEquals(7, MapPackets.javaDecorationType(13, false)); // player_off_limits
        assertEquals(35, MapPackets.javaDecorationType(25, false)); // abandoned_camp
        assertEquals(38, MapPackets.javaDecorationType(27, false)); // buried mineshaft -> mineshaft
        assertEquals(37, MapPackets.javaDecorationType(28, false)); // desert_pyramid
        assertEquals(39, MapPackets.javaDecorationType(29, false)); // warm ocean ruins
        assertEquals(-1, MapPackets.javaDecorationType(16, true)); // NoDraw
    }

    @Test
    void markersWithoutJavaArtworkKeepTheirShapeUntilNativeIconsReplaceThem() {
        assertEquals(0, MapPackets.javaDecorationType(8, false)); // pink marker drawn as a white marker
        assertEquals(5, MapPackets.javaDecorationType(12, false)); // green triangle drawn as the red one
        assertEquals(-1, MapPackets.javaDecorationType(7, false)); // sign marker has no Java shape
        assertEquals(0, MapPackets.javaDecorationType(7, true)); // the native icon replaces the placeholder sprite
    }

    @Test
    void decorationMessagesKeepTheNativeTypeAndColor() {
        final MapDecorationsMessage message = new MapDecorationsMessage(-7, List.of(
                new MapDecorationsMessage.Decoration(8, 0xFFF38BAA), new MapDecorationsMessage.Decoration(29, -1)));
        final ByteBuf buffer = Unpooled.buffer();
        try {
            MapDecorationsMessage.TYPE.write(buffer, message);
            assertEquals(message, MapDecorationsMessage.TYPE.read(buffer));
            buffer.clear();
            MapDecorationsMessage.TYPE.write(buffer, message);
            buffer.writeByte(0);
            assertThrows(IllegalArgumentException.class, () -> MapDecorationsMessage.TYPE.read(buffer));
        } finally {
            buffer.release();
        }
    }

}
