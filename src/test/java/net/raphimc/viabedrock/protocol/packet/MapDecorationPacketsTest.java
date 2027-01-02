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

import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.MapDecorationsMessage;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.storage.MapTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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

    @Test
    void incompleteOrOverflowingPixelRegionsLeaveThePreviousMapIntact() throws Exception {
        final ByteBuf input = Unpooled.buffer();
        try {
            input.writeInt(0); // no creation, scale, tracked actors or decorations
            input.writeBoolean(true).writeByte(2).writeBoolean(true).writeByte(2);
            input.writeBoolean(true).writeByte(0).writeBoolean(true).writeByte(0).writeBoolean(false);
            assertRejectedUpdate(input);

            input.clear().writeInt(0).writeBoolean(true);
            BedrockTypes.VAR_INT.write(input, 1 << 30);
            input.writeBoolean(true).writeByte(8).writeBoolean(true);
            BedrockTypes.VAR_INT.write(input, Integer.MAX_VALUE);
            input.writeBoolean(true).writeByte(0).writeBoolean(true).writeByte(0);
            assertRejectedUpdate(input);
        } finally {
            input.release();
        }
    }

    @Test
    void extraDataAndTruncatedPixelsCannotReplaceTheTrackedMap() throws Exception {
        final ByteBuf fields = Unpooled.buffer();
        try {
            fields.writeZero(9).writeByte(1); // metadata update followed by an unexpected byte
            assertRejectedUpdate(fields);

            fields.clear().writeInt(0);
            for (final int value : new int[]{1, 1, 0, 0}) {
                fields.writeBoolean(true);
                BedrockTypes.VAR_INT.write(fields, value);
            }
            fields.writeBoolean(true).writeByte(1).writeMedium(0); // one byte short of an RGBA pixel
            assertRejectedUpdate(fields);
        } finally {
            fields.release();
        }
    }

    @Test
    void texturesBeforeCreationRequestTheMapOnceAndDoNotLockItsLaterUpdates() throws Exception {
        final UserConnection user = mapUser();
        final MapTracker maps = user.get(MapTracker.class);
        final var request = mock(PacketWrapper.class);
        final ByteBuf input = Unpooled.buffer();
        try (var packets = mockStatic(PacketWrapper.class)) {
            packets.when(() -> PacketWrapper.create(ServerboundBedrockPackets.MAP_INFO_REQUEST, user)).thenReturn(request);
            BedrockTypes.VAR_LONG.write(input, 7L);
            input.writeByte(0).writeBoolean(true);
            BedrockTypes.BLOCK_POSITION.write(input, new BlockPosition(-128, 0, 256));
            input.writeBoolean(false).writeBoolean(true).writeByte(0);
            input.writeZero(2); // no tracked actors or decorations
            input.writeBoolean(true).writeByte(2).writeBoolean(true).writeByte(2); // one pixel
            input.writeBoolean(true).writeByte(0).writeBoolean(true).writeByte(0);
            input.writeBoolean(true).writeByte(1).writeIntLE(0xFF112233);

            assertTrue(applyUpdate(user, input.duplicate()).isCancelled());
            final int javaId = maps.itemJavaId(7L);
            assertTrue(applyUpdate(user, input.duplicate()).isCancelled());
            assertNull(maps.mapData(7L));
            assertTrue(createMap(user, List.of()));
            assertFalse(maps.mapData(7L).locked());
            final var texture = applyUpdate(user, input);
            assertFalse(texture.isCancelled());
            assertEquals(javaId, texture.get(Types.VAR_INT, 0));
            assertTrue(texture.get(Types.BOOLEAN, 0));
            verify(request).write(BedrockTypes.VAR_LONG, 7L);
            verify(request).write(BedrockTypes.UNSIGNED_INT_LE, 0L);
            verify(request).sendToServer(BedrockProtocol.class);
        } finally {
            input.release();
        }
    }

    @Test
    void creationUpdatesUseThePacketIdByDefaultAndRejectFamiliesLargerThanFive() throws Exception {
        final UserConnection user = mapUser();
        final MapTracker maps = user.get(MapTracker.class);
        assertTrue(createMap(user, List.of()));
        assertEquals(List.of(7L), maps.creationMapIds(7L));

        final List<Long> family = List.of(7L, 8L, 9L, 10L, 11L);
        assertTrue(createMap(user, family));
        assertEquals(family, maps.creationMapIds(9L));
        final var previous = maps.mapData(7L);
        assertFalse(createMap(user, List.of(7L, 8L, 9L, 10L, 11L, 12L)));
        assertSame(previous, maps.mapData(7L));
        assertTrue(maps.creationMapIds(12L).isEmpty());
    }

    private static boolean createMap(final UserConnection user, final List<Long> family) throws Exception {
        final ByteBuf input = Unpooled.buffer();
        try {
            BedrockTypes.VAR_LONG.write(input, 7L);
            input.writeByte(0).writeBoolean(false);
            BedrockTypes.BLOCK_POSITION.write(input, new BlockPosition(0, 0, 0));
            input.writeBoolean(true);
            BedrockTypes.UNSIGNED_VAR_INT.write(input, family.size());
            for (final long id : family) {
                BedrockTypes.VAR_LONG.write(input, id);
            }
            input.writeBoolean(true).writeByte(0); // scale
            input.writeZero(7); // no tracked actors, decorations or texture
            return !applyUpdate(user, input).isCancelled();
        } finally {
            input.release();
        }
    }

    @Test
    void oversizedMapListsAreRejectedBeforeReadingEntries() throws Exception {
        final ByteBuf input = Unpooled.buffer();
        try {
            for (final int index : new int[]{0, 2, 3}) {
                input.clear().writeZero(index).writeBoolean(true);
                BedrockTypes.UNSIGNED_VAR_INT.write(input, 65536);
                assertRejectedUpdate(input);
            }
        } finally {
            input.release();
        }
    }

    @Test
    void laterDecorationUpdatesCannotUnlockAnExistingMap() throws Exception {
        final UserConnection user = mapUser();
        final MapTracker maps = user.get(MapTracker.class);
        assertTrue(createMap(user, List.of(7L, 8L)));
        assertFalse(updateDecorations(user, 7L, false));
        assertTrue(updateDecorations(user, 7L, true));
        assertTrue(updateDecorations(user, 7L, false));
        assertTrue(maps.mapData(7L).locked());
        assertFalse(updateDecorations(user, 8L, false));
    }

    private static boolean updateDecorations(final UserConnection user, final long id, final boolean locked) throws Exception {
        final ByteBuf input = Unpooled.buffer();
        try {
            BedrockTypes.VAR_LONG.write(input, id);
            input.writeByte(0).writeBoolean(locked);
            BedrockTypes.BLOCK_POSITION.write(input, new BlockPosition(0, 0, 0));
            input.writeBoolean(false).writeBoolean(true).writeByte(2); // no creation list, scale 2
            input.writeBoolean(false).writeBoolean(true).writeByte(0); // clear decorations
            input.writeZero(5); // no texture
            return applyUpdate(user, input).get(Types.BOOLEAN, 0);
        } finally {
            input.release();
        }
    }

    private static UserConnection mapUser() {
        final UserConnection user = mock(UserConnection.class);
        when(user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class, RETURNS_DEEP_STUBS));
        final MapTracker maps = new MapTracker(user);
        when(user.get(MapTracker.class)).thenReturn(maps);
        when(user.get(InventoryTracker.class)).thenReturn(mock(InventoryTracker.class));
        return user;
    }

    private static PacketWrapperImpl applyUpdate(final UserConnection user, final ByteBuf input) throws Exception {
        final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.MAP_ITEM_DATA, input, user);
        final var protocol = new BedrockProtocol() {
            void handle() throws Exception {
                final var mapping = this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
                mapping.applyType(packet);
                mapping.handler().handle(packet);
            }
        };
        MapPackets.register(protocol);
        protocol.handle();
        return packet;
    }

    private static void assertRejectedUpdate(final ByteBuf fields) throws Exception {
        final UserConnection user = mapUser();
        final MapTracker maps = user.get(MapTracker.class);
        final var previous = maps.updateData(7L, (byte) 0, true, new BlockPosition(0, 0, 0), (byte) 2, List.of(7L));
        final ByteBuf input = Unpooled.buffer();
        try {
            BedrockTypes.VAR_LONG.write(input, 7L);
            input.writeByte(1).writeBoolean(false);
            BedrockTypes.BLOCK_POSITION.write(input, new BlockPosition(128, 0, 0));
            input.writeBytes(fields);
            final var packet = applyUpdate(user, input);
            assertSame(previous, maps.mapData(7L));
            assertTrue(packet.isCancelled());
        } finally {
            input.release();
        }
    }

}
