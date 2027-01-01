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
package net.raphimc.viabedrock.protocol.storage;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.viaversion.viaversion.api.connection.UserConnection;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.brigadier.EnumArgumentType;
import net.raphimc.viabedrock.api.brigadier.ResourceLocationArgumentType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.CommandRegistry_HardNonTerminal;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CommandsStorageTest {

    @Test
    void protocol2259DistinguishesPoiArgumentsFromNestedCommands() {
        final ByteBuf packet = Unpooled.buffer();
        try {
            packet.writeZero(5); // Empty literal, enum and subcommand tables
            packet.writeByte(1);
            BedrockTypes.STRING.write(packet, "probe");
            BedrockTypes.STRING.write(packet, "");
            packet.writeShortLE(0);
            BedrockTypes.STRING.write(packet, "Any");
            packet.writeIntLE(-1).writeByte(0); // No alias or chained subcommands
            packet.writeByte(3);
            // Terminal parameters from the two locate poi overloads and execute run.
            writeOverload(packet, "poi_type", 0x100058);
            writeOverload(packet, "tags", 0x100057);
            writeOverload(packet, "command", 0x10005A);
            packet.writeZero(2); // No soft enums or constraints

            final var overloads = BedrockTypes.COMMAND_DATA_ARRAY.read(packet)[0].overloads();
            assertEquals(CommandRegistry_HardNonTerminal.PoiType, overloads[0].parameters()[0].type());
            assertEquals(CommandRegistry_HardNonTerminal.PoiTag, overloads[1].parameters()[0].type());
            assertEquals(CommandRegistry_HardNonTerminal.SlashCommand, overloads[2].parameters()[0].type());
        } finally {
            packet.release();
        }
    }

    @Test
    void invalidReferencesDoNotHideValidOverloadsOrReplaceMissingLiteralsWithDefault() {
        final ByteBuf packet = Unpooled.buffer();
        try {
            BedrockTypes.STRING_ARRAY.write(packet, new String[]{"north"});
            packet.writeZero(2); // Empty subcommand and postfix literals
            packet.writeByte(1);
            BedrockTypes.STRING.write(packet, "direction");
            packet.writeByte(2).writeIntLE(0).writeIntLE(-1);
            packet.writeByte(0).writeByte(2);
            for (int i = 0; i < 2; i++) {
                BedrockTypes.STRING.write(packet, "probe");
                BedrockTypes.STRING.write(packet, "");
                packet.writeShortLE(0);
                BedrockTypes.STRING.write(packet, "Any");
                packet.writeIntLE(-1).writeByte(0);
                if (i == 0) {
                    packet.writeByte(5);
                    writeOverload(packet, "missing", 0x300001);
                    writeOverload(packet, "postfix", 0x1000001);
                    writeOverload(packet, "chain", 0x8100001);
                    writeOverload(packet, "soft", 0x4100001);
                    writeOverload(packet, "direction", 0x300000);
                } else {
                    packet.writeByte(1);
                    writeOverload(packet, "poi", 0x100058);
                }
            }
            packet.writeByte(0).writeByte(3);
            packet.writeIntLE(-1).writeIntLE(0).writeByte(0);
            packet.writeIntLE(0).writeIntLE(1).writeByte(0);
            packet.writeIntLE(0).writeIntLE(0).writeByte(1).writeByte(2);

            final var commands = BedrockTypes.COMMAND_DATA_ARRAY.read(packet);
            assertEquals(1, commands.length);
            final var overloads = commands[0].overloads();
            assertEquals(2, overloads.length);
            assertEquals(Map.of("north", Set.of((byte) 2)), overloads[0].parameters()[0].enumData().values());
            assertEquals(CommandRegistry_HardNonTerminal.PoiType, overloads[1].parameters()[0].type());
            assertEquals(0, packet.readableBytes());
        } finally {
            packet.release();
        }
    }

    @Test
    void rejectsImpossibleEnumCountsBeforeAllocatingThePalette() {
        final ByteBuf packet = Unpooled.buffer();
        try {
            packet.writeZero(3);
            BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(packet, -1);
            assertThrows(IllegalArgumentException.class, () -> BedrockTypes.COMMAND_DATA_ARRAY.read(packet));
        } finally {
            packet.release();
        }
    }

    private static void writeOverload(final ByteBuf packet, final String name, final int symbol) {
        packet.writeBoolean(false).writeByte(1);
        BedrockTypes.STRING.write(packet, name);
        packet.writeIntLE(symbol).writeBoolean(false).writeByte(0);
    }

    @Test
    void namespacedBlockLeavesTheNextEnumSelectable() throws Exception {
        final CommandDispatcher<UserConnection> dispatcher = new CommandDispatcher<>();
        dispatcher.register(LiteralArgumentBuilder.<UserConnection>literal("probe")
                .then(RequiredArgumentBuilder.<UserConnection, Object>argument("block", EnumArgumentType.values(Set.of("oak_log", "minecraft:oak_log")))
                        .then(CommandsStorage.literalParameter("direction", Set.of("north", "south"))
                                .executes(context -> 1))));

        assertEquals(1, dispatcher.execute("probe minecraft:oak_log north", null));
        assertEquals(1, dispatcher.execute("probe oak_log south", null));
        assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("probe minecraft:missing north", null));
        final var suggestions = dispatcher.getCompletionSuggestions(dispatcher.parse("probe minecraft:oak_log n", null)).join();
        assertEquals("north", suggestions.getList().getFirst().getText());
    }

    @Test
    void namespacedMarkerLeavesTheOccurrenceSelectable() throws Exception {
        final CommandDispatcher<UserConnection> dispatcher = new CommandDispatcher<>();
        dispatcher.register(LiteralArgumentBuilder.<UserConnection>literal("set")
                .then(RequiredArgumentBuilder.<UserConnection, String>argument("marker", new ResourceLocationArgumentType())
                        .then(CommandsStorage.literalParameter("occurrence", Set.of("next", "previous", "stay"))
                                .executes(context -> 1))));

        assertEquals(1, dispatcher.execute("set minecraft:day next", null));
        assertEquals(1, dispatcher.execute("set day previous", null));
        assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("set day unknown", null));
    }

    @Test
    void chainedSubcommandValuesRemainRequiredAndSelectable() throws Exception {
        final CommandDispatcher<UserConnection> dispatcher = new CommandDispatcher<>();
        dispatcher.register(LiteralArgumentBuilder.<UserConnection>literal("demo")
                .then(CommandsStorage.literalParameter("action", Set.of("add", "remove"))
                        .executes(context -> 1)));

        assertEquals(1, dispatcher.execute("demo add", null));
        assertEquals(1, dispatcher.execute("demo remove", null));
        assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("demo unknown", null));
        assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("demo", null));
    }

    @Test
    void postfixMustBeRequiredLiteral() throws Exception {
        final CommandDispatcher<UserConnection> dispatcher = new CommandDispatcher<>();
        dispatcher.register(LiteralArgumentBuilder.<UserConnection>literal("demo")
                .then(CommandsStorage.literalParameter("postfix", Set.of("days"))
                        .executes(context -> 1)));

        assertEquals(1, dispatcher.execute("demo days", null));
        assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("demo", null));
        assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("demo hours", null));
    }

}
