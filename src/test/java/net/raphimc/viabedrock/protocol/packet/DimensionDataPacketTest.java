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

import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DimensionDataPacketTest {

    @Test
    void retainsBoundsAndCloudSettingsWithoutConsumingTheNextDefinition() {
        for (final int[] range : new int[][]{{0, 256}, {-64, 384}, {32, 64}}) {
            for (final boolean clouds : new boolean[]{false, true}) {
                final ByteBuf buffer = definition(range[0], range[1], -32, clouds);
                try {
                    buffer.writeByte(77);
                    final var wrapper = new PacketWrapperImpl(ClientboundBedrockPackets.DIMENSION_DATA, buffer, null);
                    final var decoded = JoinPackets.readDimensionDefinition(wrapper, false);
                    assertEquals(range[0], decoded.minimumY());
                    assertEquals(range[1], decoded.height());
                    assertEquals(range[0] + range[1], decoded.maximumY());
                    assertEquals(-32, decoded.cloudHeight());
                    assertEquals(clouds, decoded.renderClouds());
                    assertEquals(77, buffer.readUnsignedByte());
                    assertFalse(buffer.isReadable());
                } finally {
                    buffer.release();
                }
            }
        }
    }

    @Test
    void rejectsEmptyAndNegativeHeightRanges() {
        for (final int range : new int[]{0, -16, Integer.MIN_VALUE}) {
            final ByteBuf buffer = definition(-64, range, 192, true);
            try {
                final var wrapper = new PacketWrapperImpl(ClientboundBedrockPackets.DIMENSION_DATA, buffer, null);
                assertThrows(IllegalArgumentException.class, () -> JoinPackets.readDimensionDefinition(wrapper, false));
            } finally {
                buffer.release();
            }
        }
    }

    @Test
    void rejectsUpperBoundOverflowInsteadOfWrappingTheDimension() {
        final ByteBuf buffer = definition(Integer.MAX_VALUE - 15, 16, 0, false);
        try {
            final var wrapper = new PacketWrapperImpl(ClientboundBedrockPackets.DIMENSION_DATA, buffer, null);
            assertThrows(ArithmeticException.class, () -> JoinPackets.readDimensionDefinition(wrapper, false));
        } finally {
            buffer.release();
        }
    }

    @Test
    void retainsRepresentableBoundsAtTheSignedIntegerLimits() {
        for (final int minimum : new int[]{Integer.MIN_VALUE, Integer.MAX_VALUE - 16}) {
            final ByteBuf buffer = definition(minimum, 16, 128, true);
            try {
                final var wrapper = new PacketWrapperImpl(ClientboundBedrockPackets.DIMENSION_DATA, buffer, null);
                final var decoded = JoinPackets.readDimensionDefinition(wrapper, false);
                assertEquals(minimum, decoded.minimumY());
                assertEquals(minimum + 16, decoded.maximumY());
            } finally {
                buffer.release();
            }
        }
    }

    @Test
    void acceptsOnlyNativeOverworldPairsOrSectionAlignedVoidBounds() {
        for (int[] row : new int[][]{{0, 256, 1}, {-64, 320, 2}, {-512, 1024, 5}, {32, 96, 5}}) {
            final ByteBuf bytes = packet(row[0], row[1], row[2]);
            try {
                final var wrapper = new PacketWrapperImpl(ClientboundBedrockPackets.DIMENSION_DATA, bytes, null);
                final var overworld = JoinPackets.readOverworldDefinition(wrapper);
                assertEquals(row[0] + row[1], overworld.maximumY());
                assertEquals(192, overworld.cloudHeight());
                assertTrue(overworld.renderClouds());
            } finally {
                bytes.release();
            }
        }
        for (int[] row : new int[][]{{0, 320, 1}, {-64, 384, 2}, {-528, 32, 5}, {496, 32, 5}, {1, 16, 5}, {0, 17, 5}}) {
            final ByteBuf bytes = packet(row[0], row[1], row[2]);
            try {
                final var wrapper = new PacketWrapperImpl(ClientboundBedrockPackets.DIMENSION_DATA, bytes, null);
                assertThrows(IllegalArgumentException.class, () -> JoinPackets.readOverworldDefinition(wrapper));
            } finally {
                bytes.release();
            }
        }
    }

    @Test
    void rejectsConflictingEntriesBeforeReturningAnOverworldOverride() {
        final ByteBuf bytes = packet(0, 256, 1);
        try {
            bytes.setByte(0, 2);
            BedrockTypes.STRING.write(bytes, "minecraft:overworld");
            writeDefinition(bytes, -64, 320, 192, false, 1);
            final var wrapper = new PacketWrapperImpl(ClientboundBedrockPackets.DIMENSION_DATA, bytes, null);
            assertThrows(IllegalArgumentException.class, () -> JoinPackets.readOverworldDefinition(wrapper));
        } finally {
            bytes.release();
        }
    }

    private static ByteBuf packet(final int minimum, final int range, final int generator) {
        final ByteBuf bytes = Unpooled.buffer().writeByte(1);
        BedrockTypes.STRING.write(bytes, "minecraft:overworld");
        return writeDefinition(bytes, minimum, range, 192, true, generator);
    }

    private static ByteBuf definition(final int minimum, final int range, final int cloudHeight, final boolean clouds) {
        return writeDefinition(Unpooled.buffer(), minimum, range, cloudHeight, clouds, 1);
    }

    private static ByteBuf writeDefinition(final ByteBuf buffer, final int minimum, final int range, final int cloudHeight, final boolean clouds, final int generator) {
        BedrockTypes.VAR_INT.writePrimitive(buffer, minimum);
        BedrockTypes.VAR_INT.writePrimitive(buffer, range);
        BedrockTypes.VAR_INT.writePrimitive(buffer, generator); // generator
        BedrockTypes.VAR_INT.writePrimitive(buffer, 0); // dimension type
        BedrockTypes.UUID.write(buffer, UUID.randomUUID());
        BedrockTypes.STRING.write(buffer, "minecraft:plains");
        BedrockTypes.VAR_INT.writePrimitive(buffer, cloudHeight);
        buffer.writeBoolean(clouds);
        return buffer;
    }

}
