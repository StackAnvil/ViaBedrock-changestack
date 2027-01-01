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
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.packet.mapping.PacketMapping;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.pistonmaster.cubeconverter.resource.LanguageTable;
import net.raphimc.viabedrock.api.model.NativeHudInputs;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.CommandOriginType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.CommandOutputType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.TextPacketType;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.GameMode;
import net.raphimc.viabedrock.protocol.model.CommandOriginData;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.ClientSettingsStorage;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.storage.JukeboxPopupQueue;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class BedrockTextTest {

    private final UserConnection user = mock(UserConnection.class);
    private final JukeboxPopupQueue queue = new JukeboxPopupQueue();
    private final ResourcePackStorage resources = mock(ResourcePackStorage.class, RETURNS_DEEP_STUBS);
    private final TestProtocol protocol = new TestProtocol();

    BedrockTextTest() {
        doReturn(this.resources).when(this.user).get(ResourcePackStorage.class);
        doReturn(this.queue).when(this.user).get(JukeboxPopupQueue.class);
        when(this.resources.getTexts()).thenReturn(new LanguageTable(Map.of(
                "key", "Safe %s",
                "chat.type.text", "Hidden",
                "commands.message.display.incoming", "%1$s whispers to you: %2$s",
                "item.apple.name", "Apple",
                "tile.grass.name", "Grass Block"
        )));
    }

    @Test
    void selectsTheLocalizedAlternativeOnlyWhileFilteringIsEnabled() throws Exception {
        final var settings = mock(ClientSettingsStorage.class);
        doReturn(settings).when(this.user).get(ClientSettingsStorage.class);
        when(settings.textFiltering()).thenReturn(true, false, true);
        assertEquals(TextUtil.stringToNbt("Safe value"), this.send(2, TextPacketType.translate, "original", "key", true, "value").get(Types.TAG, 0));
        assertEquals(TextUtil.stringToNbt("original"), this.send(0, TextPacketType.systemMessage, "original", "alternate", false).get(Types.TAG, 0));
        assertEquals(TextUtil.stringToNbt(""), this.send(0, TextPacketType.raw, "original", "", false).get(Types.TAG, 0));
    }

    @Test
    void keepsNamesVisibleWhenPacksOverrideTheChatTemplate() throws Exception {
        assertEquals(TextUtil.stringToNbt("<Sender> hello"), this.send(1, TextPacketType.chat, "hello", null, false).get(Types.TAG, 0));
        assertEquals(TextUtil.stringToNbt("hello"), this.sendFrom("", 1, TextPacketType.chat, "hello", null, false).get(Types.TAG, 0));
    }

    @Test
    void resolvesKnownWhisperKeysAndPreservesUnknownKeysAndEmptySenders() throws Exception {
        final var settings = mock(ClientSettingsStorage.class);
        doReturn(settings).when(this.user).get(ClientSettingsStorage.class);
        when(settings.textFiltering()).thenReturn(true);
        final var whisper = this.send(1, TextPacketType.whisper, "private", "%item.apple.name", false);
        assertEquals(TextUtil.stringToNbt("<Sender> §7§oSender whispers to you: Apple"), whisper.get(Types.TAG, 0));
        final var anonymous = this.sendFrom("", 1, TextPacketType.whisper, "%unknown", null, false);
        assertEquals(TextUtil.stringToNbt("§7§o whispers to you: %unknown"), anonymous.get(Types.TAG, 0));
    }

    @Test
    void leavesUnknownPercentArgumentsIntactInServerTranslations() throws Exception {
        final var packet = this.send(2, TextPacketType.translate, "key", null, false, "%not.a.key");
        assertEquals(TextUtil.stringToNbt("Safe %not.a.key"), packet.get(Types.TAG, 0));
    }

    @Test
    void commandDataWithoutMessagesDoesNotAddAnEmptyChatLine() throws Exception {
        assertTrue(this.commandOutput().isCancelled());
    }

    @Test
    void preservesUnknownKeysAndPerLineColorsInTranslatedCommandOutput() throws Exception {
        final var packet = this.commandOutput("%item.apple.name", "%missing");
        assertEquals(TextUtil.stringToNbt("§rSafe Apple\n§cSafe %missing"), packet.get(Types.TAG, 0));
    }

    @Test
    void malformedCommandRawTextKeepsItsRowWithoutLeakingJsonOrTheIgnoredMessageId() throws Exception {
        final var packet = this.commandOutputWithRaw(new String[]{null, "{\"rawtext\":", null}, "first", "ignored", "last");
        assertEquals(TextUtil.stringToNbt("§rSafe first\n \n§cSafe last"), packet.get(Types.TAG, 0));
        final var standalone = this.commandOutputWithRaw(new String[]{"broken"}, "ignored");
        assertEquals(TextUtil.stringToNbt(" "), standalone.get(Types.TAG, 0));
    }

    private PacketWrapper commandOutput(final String... arguments) throws Exception {
        return this.commandOutputWithRaw(new String[arguments.length], arguments);
    }

    private PacketWrapper commandOutputWithRaw(final String[] raw, final String... arguments) throws Exception {
        final var input = Unpooled.buffer();
        try {
            BedrockTypes.COMMAND_ORIGIN_DATA.write(input, new CommandOriginData(CommandOriginType.Player, UUID.randomUUID(), ""));
            BedrockTypes.STRING.write(input, CommandOutputType.DataSet.name());
            BedrockTypes.UNSIGNED_INT_LE.write(input, 1L);
            BedrockTypes.UNSIGNED_VAR_INT.write(input, arguments.length);
            for (int i = 0; i < arguments.length; i++) {
                BedrockTypes.STRING.write(input, "key");
                input.writeBoolean(i == 0);
                BedrockTypes.STRING_ARRAY.write(input, new String[]{arguments[i]});
                BedrockTypes.OPTIONAL_STRING.write(input, raw[i]);
            }
            BedrockTypes.OPTIONAL_STRING.write(input, "unrelated data");
            final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.COMMAND_OUTPUT, input, this.user);
            final PacketMapping mapping = this.protocol.mapping(packet);
            mapping.applyType(packet);
            mapping.handler().handle(packet);
            assertFalse(input.isReadable());
            return packet;
        } finally {
            input.release();
        }
    }

    @Test
    void aViolationNoticeAloneNeverDisconnectsTheJavaClient() throws Exception {
        final var info = mock(ProtocolInfo.class);
        when(this.user.getProtocolInfo()).thenReturn(info);
        for (final State state : List.of(State.LOGIN, State.CONFIGURATION, State.PLAY)) {
            when(info.getServerState()).thenReturn(state);
            for (final int severity : new int[]{0, 1, 2}) {
                final var input = Unpooled.buffer();
                try {
                    BedrockTypes.VAR_INT.write(input, 0);
                    BedrockTypes.VAR_INT.write(input, severity);
                    BedrockTypes.VAR_INT.write(input, 349);
                    BedrockTypes.STRING.write(input, "Local notice");
                    final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.PACKET_VIOLATION_WARNING, input, this.user);
                    this.protocol.mapping(packet).handler().handle(packet);
                    assertTrue(packet.isCancelled());
                } finally {
                    input.release();
                }
            }
        }
    }

    @Test
    void disconnectWithoutMessagesWritesEmptyComponentsInEveryState() throws Exception {
        final var info = mock(ProtocolInfo.class);
        when(this.user.getProtocolInfo()).thenReturn(info);
        for (final State state : List.of(State.LOGIN, State.CONFIGURATION, State.PLAY)) {
            when(info.getServerState()).thenReturn(state);
            final var input = Unpooled.buffer();
            try {
                BedrockTypes.VAR_INT.write(input, 68); // Shutdown
                BedrockTypes.UNSIGNED_VAR_INT.write(input, 1); // No messages
                final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.DISCONNECT, input, this.user);
                this.protocol.mapping(packet).handler().handle(packet);
                assertFalse(input.isReadable());
                assertEquals(state, packet.getPacketType().state());
                if (state == State.LOGIN) {
                    assertEquals(TextUtil.stringToGson(""), packet.get(Types.COMPONENT, 0));
                } else {
                    assertEquals(TextUtil.stringToNbt(""), packet.get(Types.TAG, 0));
                }
            } finally {
                input.release();
            }
        }
    }

    @Test
    void rejectsChatWhenEitherVersionExceeds512Utf8Bytes() throws Exception {
        final String limit = "é".repeat(256);
        assertFalse(this.send(1, TextPacketType.chat, limit, limit, false).isCancelled());
        assertTrue(this.send(1, TextPacketType.chat, limit + "a", null, false).isCancelled());
        assertTrue(this.send(1, TextPacketType.chat, "short", limit + "a", false).isCancelled());
    }

    @Test
    void onlyJukeboxPopupsWaitAndAnImmediateReplacementDiscardsTheBacklog() throws Exception {
        assertTrue(this.send(2, TextPacketType.jukeboxPopup, "first", null, false).get(Types.BOOLEAN, 0));
        assertTrue(this.send(2, TextPacketType.jukeboxPopup, "second", null, true).isCancelled());
        assertTrue(this.send(2, TextPacketType.jukeboxPopup, "third", null, true).isCancelled());
        assertTrue(this.send(2, TextPacketType.popup, "other", null, true).get(Types.BOOLEAN, 0));
        for (int i = 0; i < 60; i++) {
            assertNull(this.queue.tick());
        }
        assertEquals("second", this.queue.tick());
        this.send(2, TextPacketType.jukeboxPopup, "replacement", null, false);
        for (int i = 0; i < 65; i++) {
            assertNull(this.queue.tick());
        }
    }

    @Test
    void keepsTheBundledPopupLabelsIndependentOfTheActionBar() throws Exception {
        Assumptions.assumeTrue(JsonUiProgram.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var program = new ResourcePackStorage(List.of()).getJsonUiProgram();
        when(this.resources.getJsonUiProgram()).thenReturn(program);
        when(this.resources.getUiContextGeneration()).thenReturn(7);
        final var channels = mock(ChannelStorage.class);
        when(channels.hasChannel(NativeHudInputs.Kind.JUKEBOX.channel())).thenReturn(true);
        when(channels.hasChannel(NativeHudInputs.Kind.POPUP.channel())).thenReturn(true);
        when(channels.hasChannel(NativeHudInputs.Kind.TIP.channel())).thenReturn(true);
        doReturn(channels).when(this.user).get(ChannelStorage.class);
        final var packet = this.send(2, TextPacketType.jukeboxPopup, "Now playing", null, false);
        assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD, packet.getPacketType());
        final var inputs = packet.get(NativeHudInputs.TYPE, 0);
        assertEquals(NativeHudInputs.Kind.JUKEBOX, inputs.kind());
        assertTrue(inputs.resolve(program).scene().contains("\"text\":\"Now playing\""));
        final var popup = this.send(2, TextPacketType.popup, "Item", null, false).get(NativeHudInputs.TYPE, 0);
        assertEquals(NativeHudInputs.Kind.POPUP, popup.kind());
        assertTrue(popup.resolve(program).scene().contains("\"text\":\"Item\""));
        final var tip = this.send(0, TextPacketType.tip, "Hint", null, false).get(NativeHudInputs.TYPE, 0);
        assertEquals(NativeHudInputs.Kind.TIP, tip.kind());
        assertTrue(tip.resolve(program).scene().contains("\"text\":\"Hint\""));
    }

    @Test
    void pickedItemLocalizesOnlyTheNameAndReplacesTheMatchingHotbarLabel() throws Exception {
        Assumptions.assumeTrue(JsonUiProgram.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var program = new ResourcePackStorage(List.of()).getJsonUiProgram();
        when(this.resources.getJsonUiProgram()).thenReturn(program);
        when(this.resources.getUiContextGeneration()).thenReturn(7);
        final var channels = mock(ChannelStorage.class);
        doReturn(channels).when(this.user).get(ChannelStorage.class);
        assertTrue(this.pickItem().isCancelled());
        when(channels.hasChannel(NativeHudInputs.Kind.POPUP.channel())).thenReturn(true);
        final var packet = this.pickItem();
        assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD, packet.getPacketType());
        final var pick = packet.get(NativeHudInputs.TYPE, 0);
        assertEquals(4, pick.pickedSlot());
        assertTrue(pick.resolve(program).scene().contains("Grass Block\\nSilk Touch I"));
        final var plain = this.pickItem("", new byte[]{4, 0, 0, 0}).get(NativeHudInputs.TYPE, 0);
        assertTrue(plain.resolve(program).scene().contains("\"text\":\"Grass Block\""));
        final var replacement = this.send(2, TextPacketType.popup, "Next", null, false).get(NativeHudInputs.TYPE, 0);
        assertEquals(-1, replacement.pickedSlot());
    }

    @Test
    void javaPickShowsTheServerLabelWhenTheSelectedStackCannotSupplyIt() throws Exception {
        final var inventory = mock(InventoryTracker.class, RETURNS_DEEP_STUBS);
        doReturn(inventory).when(this.user).get(InventoryTracker.class);
        final var hotbar = inventory.getInventoryContainer();
        when(hotbar.getSelectedHotbarSlot()).thenReturn((byte) 4);
        when(hotbar.getSelectedHotbarItem().isEmpty()).thenReturn(true);
        final var packet = this.pickItem();
        assertEquals(ClientboundPackets26_4.SYSTEM_CHAT, packet.getPacketType());
        assertTrue(packet.get(Types.BOOLEAN, 0));
        assertEquals(TextUtil.stringToNbt("Grass Block Silk Touch I"), packet.get(Types.TAG, 0));

        when(hotbar.getSelectedHotbarItem().isEmpty()).thenReturn(false);
        assertTrue(this.pickItem().isCancelled());
        when(hotbar.getSelectedHotbarSlot()).thenReturn((byte) 2);
        assertFalse(this.pickItem().isCancelled());

        final var entities = mock(EntityTracker.class, RETURNS_DEEP_STUBS);
        doReturn(entities).when(this.user).get(EntityTracker.class);
        when(entities.getClientPlayer().javaGameMode()).thenReturn(GameMode.SPECTATOR);
        assertTrue(this.pickItem().isCancelled());
    }

    @Test
    void incompleteOrTrailingPickDataCannotReplaceTheCurrentPopup() throws Exception {
        when(this.user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class, RETURNS_DEEP_STUBS));
        final var channels = mock(ChannelStorage.class);
        doReturn(channels).when(this.user).get(ChannelStorage.class);
        when(channels.hasChannel(NativeHudInputs.Kind.POPUP.channel())).thenReturn(true);
        when(this.resources.getUiContextGeneration()).thenReturn(7);
        assertTrue(this.pickItem(new byte[]{4, 0, 0, 0, 1}).isCancelled());
        assertTrue(this.pickItem(new byte[0]).isCancelled());
        verify(this.resources, never()).getJsonUiProgram();
    }

    private PacketWrapper pickItem() throws Exception {
        return this.pickItem(new byte[]{4, 0, 0, 0});
    }

    private PacketWrapper pickItem(final byte[] slot) throws Exception {
        return this.pickItem("Silk Touch I", slot);
    }

    private PacketWrapper pickItem(final String effects, final byte[] slot) throws Exception {
        final var input = Unpooled.buffer();
        try {
            BedrockTypes.STRING.write(input, "tile.grass.name");
            BedrockTypes.STRING.write(input, effects);
            input.writeBytes(slot);
            final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.GUI_DATA_PICK_ITEM, input, this.user);
            final PacketMapping mapping = this.protocol.mapping(packet);
            mapping.applyType(packet);
            mapping.handler().handle(packet);
            assertFalse(input.isReadable());
            return packet;
        } finally {
            input.release();
        }
    }

    private PacketWrapper send(final int body, final TextPacketType type, final String message, final String filtered,
                               final boolean queue, final String... parameters) throws Exception {
        return this.sendFrom("Sender", body, type, message, filtered, queue, parameters);
    }

    private PacketWrapper sendFrom(final String author, final int body, final TextPacketType type, final String message,
                                   final String filtered, final boolean queue, final String... parameters) throws Exception {
        final var input = Unpooled.buffer();
        try {
            input.writeBoolean(parameters.length > 0).writeByte(body).writeByte(type.getValue());
            if (body == 1) {
                BedrockTypes.STRING.write(input, author);
            }
            BedrockTypes.STRING.write(input, message);
            if (body == 2) {
                BedrockTypes.STRING_ARRAY.write(input, parameters);
                input.writeBoolean(queue);
            }
            BedrockTypes.STRING.write(input, "123");
            BedrockTypes.STRING.write(input, "platform");
            BedrockTypes.OPTIONAL_STRING.write(input, filtered);
            final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.TEXT, input, this.user);
            final PacketMapping mapping = this.protocol.mapping(packet);
            mapping.applyType(packet);
            mapping.handler().handle(packet);
            assertFalse(input.isReadable());
            return packet;
        } finally {
            input.release();
        }
    }

    private static final class TestProtocol extends BedrockProtocol {

        private TestProtocol() {
            ChatPackets.register(this);
            MultiStatePackets.register(this);
        }

        private PacketMapping mapping(final PacketWrapper packet) {
            return this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
        }

    }

}
