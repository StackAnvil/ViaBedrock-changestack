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

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.packet.mapping.PacketMapping;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;
import net.raphimc.viabedrock.ConnectionFixtures;
import net.raphimc.viabedrock.PacketFixtures;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.NativeHudMessage;
import net.raphimc.viabedrock.api.resourcepack.ui.NativeUiContext;
import net.raphimc.viabedrock.api.model.NativeHudInputs;
import net.raphimc.viabedrock.api.model.scoreboard.ScoreboardObjective;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.api.resourcepack.ui.ScoreboardUi;
import net.raphimc.viabedrock.protocol.storage.ScoreboardTracker;
import net.raphimc.viabedrock.platform.ViaBedrockPlatform;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.SetTitlePacket_TitleType;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.ClientSettingsStorage;
import net.raphimc.viabedrock.protocol.storage.NativeHudChatState;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.CommandOutputType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.CommandOriginType;
import net.raphimc.viabedrock.protocol.model.CommandOriginData;
import net.raphimc.viabedrock.protocol.storage.NativeHudActionbarState;
import net.raphimc.viabedrock.protocol.storage.NativeHudBossBars;
import net.raphimc.viabedrock.protocol.storage.NativeHudTitleState;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class NativeHudPacketTest {

    @Test
    void titleAlternativesArePlainTextAndEmptyAlternativesKeepTheOriginal() throws Exception {
        final var user = mock(UserConnection.class);
        final var settings = mock(ClientSettingsStorage.class);
        final var resources = mock(ResourcePackStorage.class, RETURNS_DEEP_STUBS);
        doReturn(settings).when(user).get(ClientSettingsStorage.class);
        doReturn(resources).when(user).get(ResourcePackStorage.class);
        doReturn(new NativeHudTitleState()).when(user).get(NativeHudTitleState.class);
        doReturn(new ChannelStorage()).when(user).get(ChannelStorage.class);
        final var protocol = new TestProtocol();
        final String object = """
                {"rawtext":[{"text":"Original"}]}
                """;
        for (final var type : List.of(SetTitlePacket_TitleType.TitleTextObject, SetTitlePacket_TitleType.SubtitleTextObject, SetTitlePacket_TitleType.ActionbarTextObject)) {
            when(settings.textFiltering()).thenReturn(true, false);
            assertEquals(TextUtil.stringToNbt("Alternate"), translate(protocol, user, type, object, "Alternate").get(Types.TAG, 0));
            assertEquals(TextUtil.stringToNbt("Original"), translate(protocol, user, type, object, "").get(Types.TAG, 0));
            assertEquals(TextUtil.stringToNbt("Original"), translate(protocol, user, type, object, "Alternate").get(Types.TAG, 0));
        }
    }

    @Test
    void malformedScreenAnimationsDoNotReachTheClientQueue() throws Exception {
        final var protocol = new TestProtocol();
        final var user = mock(UserConnection.class, RETURNS_DEEP_STUBS);
        final var channels = new ChannelStorage();
        channels.addChannels(List.of(HudPackets.SCREEN_EFFECT_CHANNEL));
        doReturn(channels).when(user).get(ChannelStorage.class);

        for (final int length : new int[]{5, 3, 0}) {
            final var input = Unpooled.buffer().writeZero(length);
            try {
                final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.ON_SCREEN_TEXTURE_ANIMATION, input, user);
                final var mapping = protocol.mapping(packet);
                mapping.applyType(packet);
                mapping.handler().handle(packet);
                assertTrue(packet.isCancelled());
            } finally {
                input.release();
            }
        }
    }

    @Test
    void screenAnimationPreservesAllEffectBitsOnlyForListeningClients() throws Exception {
        final var protocol = new TestProtocol();
        final var user = mock(UserConnection.class);
        final var channels = new ChannelStorage();
        doReturn(channels).when(user).get(ChannelStorage.class);
        for (final boolean listening : new boolean[]{false, true}) {
            if (listening) {
                channels.addChannels(List.of(HudPackets.SCREEN_EFFECT_CHANNEL));
            }
            final var input = Unpooled.buffer().writeIntLE(0x81234567);
            try {
                final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.ON_SCREEN_TEXTURE_ANIMATION, input, user);
                final var mapping = protocol.mapping(packet);
                mapping.applyType(packet);
                mapping.handler().handle(packet);
                assertFalse(input.isReadable());
                assertEquals(!listening, packet.isCancelled());
                if (listening) {
                    assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD, packet.getPacketType());
                    assertEquals(HudPackets.SCREEN_EFFECT_CHANNEL, packet.get(Types.STRING, 0));
                    assertEquals(0x81234567, packet.get(Types.INT, 0));
                }
            } finally {
                input.release();
            }
        }
    }

    @Test
    void reusingTheRemovedSidebarNameForThePlayerListKeepsTheSidebarHidden() {
        final var user = mock(UserConnection.class, RETURNS_DEEP_STUBS);
        when(user.getProtocolInfo().getClientState()).thenReturn(State.PLAY);
        final var channels = new ChannelStorage();
        channels.addChannels(List.of(NativeHudInputs.CHANNEL));
        doReturn(channels).when(user).get(ChannelStorage.class);
        final var resources = mock(ResourcePackStorage.class);
        when(resources.getUiContextGeneration()).thenReturn(3);
        when(resources.getJsonUiProgram()).thenReturn(new JsonUiProgram(List.of(Map.of("ui/scoreboards.json", """
                {"namespace":"scoreboard","scoreboard_sidebar":{"type":"label","text":"#objective_sidebar_name"}}
                """.getBytes(StandardCharsets.UTF_8)))));
        doReturn(resources).when(user).get(ResourcePackStorage.class);
        final var tracker = new ScoreboardTracker();
        doReturn(tracker).when(user).get(ScoreboardTracker.class);
        tracker.addObjective("trial", mock(ScoreboardObjective.class));
        tracker.setSidebar("trial", "Points");
        tracker.removeObjective("trial");
        final var list = mock(ScoreboardObjective.class);
        when(list.sidebarRows()).thenReturn(List.of(new ScoreboardUi.Row("Player", 24)));
        tracker.addObjective("trial", list);

        final var packet = mock(PacketWrapper.class);
        try (var wrappers = PacketFixtures.customPayload(user, packet)) {
            HudPackets.sendNativeScoreboard(user);
            verify(packet).write(NativeHudInputs.TYPE, NativeHudInputs.clear(3, NativeHudInputs.Kind.SCOREBOARD));
        }
    }

    @Test
    void oversizedSidebarSnapshotsClearTheNativePresentationWithoutRejectingOrdinaryScores() {
        final var user = mock(UserConnection.class, RETURNS_DEEP_STUBS);
        when(user.getProtocolInfo().getClientState()).thenReturn(State.PLAY);
        final var channels = new ChannelStorage();
        doReturn(channels).when(user).get(ChannelStorage.class);
        doReturn(null).when(user).get(ResourcePackStorage.class);
        final var tracker = new ScoreboardTracker();
        doReturn(tracker).when(user).get(ScoreboardTracker.class);
        final var objective = mock(ScoreboardObjective.class);
        when(objective.sidebarRows()).thenReturn(Collections.nCopies(1025, new ScoreboardUi.Row("Row", 0)));
        tracker.addObjective("active", objective);
        tracker.setSidebar("active", "Title");
        final var packet = mock(PacketWrapper.class);
        try (var wrappers = PacketFixtures.customPayload(user, packet)) {
            HudPackets.sendNativeScoreboard(user);
            wrappers.verifyNoInteractions();
            channels.addChannels(List.of(NativeHudInputs.CHANNEL));
            HudPackets.sendNativeScoreboard(user);
            // A registered channel without a confirmed frontend program keeps the vanilla sidebar.
            wrappers.verifyNoInteractions();
            final var resources = mock(ResourcePackStorage.class);
            when(resources.getUiContextGeneration()).thenReturn(3);
            doReturn(resources).when(user).get(ResourcePackStorage.class);
            HudPackets.sendNativeScoreboard(user);
            verify(packet).write(Types.STRING, NativeHudInputs.CHANNEL);
            verify(packet).write(NativeHudInputs.TYPE, NativeHudInputs.clear(3, NativeHudInputs.Kind.SCOREBOARD));
            assertSame(objective, tracker.getObjective("active"));
        }
    }

    @Test
    void bossChangesRefreshOnlyTheSidebarThatUsesThem() {
        final var program = new JsonUiProgram(List.of(Map.of("ui/scoreboards.json", """
                {"namespace":"scoreboard","scoreboard_sidebar":{"type":"grid","collection_name":"boss_bars",
                  "grid_dimensions":[1,6],"grid_item_template":"scoreboard.points"},
                 "points":{"type":"label","text":"#bossName","bindings":[
                  {"binding_type":"collection","binding_collection_name":"boss_bars","binding_name":"#bossName"}]}}
                """.getBytes(StandardCharsets.UTF_8))));
        final var user = mock(UserConnection.class, RETURNS_DEEP_STUBS);
        when(user.getProtocolInfo().getClientState()).thenReturn(State.PLAY);
        final var channels = new ChannelStorage();
        channels.addChannels(List.of(NativeHudInputs.CHANNEL));
        doReturn(channels).when(user).get(ChannelStorage.class);
        final var resources = mock(ResourcePackStorage.class);
        when(resources.getUiContextGeneration()).thenReturn(3);
        when(resources.getJsonUiProgram()).thenReturn(program);
        doReturn(resources).when(user).get(ResourcePackStorage.class);
        doReturn(null).when(user).get(NativeHudTitleState.class);
        doReturn(null).when(user).get(EntityTracker.class);
        final var bars = new NativeHudBossBars();
        doReturn(bars).when(user).get(NativeHudBossBars.class);
        final var tracker = new ScoreboardTracker();
        final var objective = mock(ScoreboardObjective.class);
        when(objective.sidebarRows()).thenReturn(List.of(new ScoreboardUi.Row("Player", 1)));
        tracker.addObjective("active", objective);
        tracker.setSidebar("active", "Standings");
        doReturn(tracker).when(user).get(ScoreboardTracker.class);

        final var packet = mock(PacketWrapper.class);
        final List<String> scores = new ArrayList<>();
        doAnswer(call -> {
            final NativeHudInputs inputs = call.getArgument(1);
            if (inputs.kind() == NativeHudInputs.Kind.SCOREBOARD) {
                final var cells = JsonParser.parseString(inputs.resolve(program).scene()).getAsJsonObject()
                        .getAsJsonObject("root").getAsJsonArray("children");
                scores.add(cells.isEmpty() ? "" : cells.get(0).getAsJsonObject().get("text").getAsString());
            }
            return null;
        }).when(packet).write(eq(NativeHudInputs.TYPE), any(NativeHudInputs.class));
        try (var wrappers = PacketFixtures.customPayload(user, packet)) {
            HudPackets.sendNativeScoreboard(user);
            bars.add(4, "120", .6F, 0, 0);
            HudPackets.presentBossBars(user);
            bars.get(4).setProgress(.8F);
            HudPackets.presentBossBars(user);
            bars.get(4).setName("125");
            HudPackets.presentBossBars(user);
            bars.remove(4);
            HudPackets.presentBossBars(user);
        }
        assertEquals(List.of("", "120", "125", ""), scores);
    }

    @Test
    void sendsActionbarInputsOnlyForConfirmedProgramAndFlattensTextObjectsBeforeNativeDispatch() throws Exception {
        Assumptions.assumeTrue(NativeHudPacketTest.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var resources = new ResourcePackStorage(List.of());
        resources.setLoadedOnJavaClient();
        final String token = "a".repeat(64);
        resources.setUiContextToken(token);
        final var channels = new ChannelStorage();
        final Map<Class<?>, Object> storage = new HashMap<>();
        storage.put(ResourcePackStorage.class, resources);
        storage.put(ChannelStorage.class, channels);
        storage.put(NativeHudTitleState.class, new NativeHudTitleState());
        storage.put(NativeHudActionbarState.class, new NativeHudActionbarState());
        final var user = mock(UserConnection.class);
        ConnectionFixtures.bindStorage(user, storage);
        final var sent = new ArrayList<byte[]>();
        final var protocol = new TestProtocol();
        final String caption = UUID.randomUUID().toString();
        final var leaf = new JsonObject();
        leaf.addProperty("text", caption);
        final var rawtext = new JsonArray();
        rawtext.add(leaf);
        final var object = new JsonObject();
        object.add("rawtext", rawtext);
        final var platform = mock(ViaBedrockPlatform.class);
        when(platform.getLogger()).thenReturn(Logger.getAnonymousLogger());
        try (var via = mockStatic(ViaBedrock.class);
             var wrappers = mockStatic(PacketWrapper.class)) {
            via.when(ViaBedrock::getPlatform).thenReturn(platform);
            wrappers.when(() -> PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user)).thenAnswer(call -> {
                final var payload = spy(new PacketWrapperImpl(ClientboundPackets26_4.CUSTOM_PAYLOAD, null, user));
                doAnswer(send -> {
                    final var buffer = Unpooled.buffer();
                    try {
                        payload.writeToBuffer(buffer);
                        final byte[] bytes = new byte[buffer.readableBytes()];
                        buffer.readBytes(bytes);
                        sent.add(bytes);
                    } finally {
                        buffer.release();
                    }
                    return null;
                }).when(payload).send(BedrockProtocol.class);
                return payload;
            });
            // Old scene channels, an unconfirmed program and a program for other sources keep the vanilla action bar.
            for (final var step : List.<Runnable>of(() -> { }, () -> channels.addChannels(List.of("viabedrock:native_hud_actionbar_v2")),
                    () -> channels.addChannels(List.of(NativeHudInputs.CHANNEL)),
                    () -> resources.confirmUiContext(new NativeUiContext.Confirmation(4, "b".repeat(64))))) {
                step.run();
                final var packet = translate(protocol, user, SetTitlePacket_TitleType.ActionbarTextObject, object.toString());
                assertFalse(packet.isCancelled());
                assertEquals(ClientboundPackets26_4.SET_ACTION_BAR_TEXT, packet.getPacketType());
                assertTrue(sent.isEmpty());
            }
            assertTrue(resources.confirmUiContext(new NativeUiContext.Confirmation(4, token)));
            assertTrue(translate(protocol, user, SetTitlePacket_TitleType.ActionbarTextObject, object.toString()).isCancelled());
            assertEquals(1, sent.size());
            final var buffer = Unpooled.wrappedBuffer(sent.getFirst());
            try {
                assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD.getId(), Types.VAR_INT.readPrimitive(buffer));
                assertEquals(NativeHudInputs.CHANNEL, Types.STRING.read(buffer));
                final var inputs = NativeHudInputs.TYPE.read(buffer);
                assertEquals(4, inputs.context());
                assertEquals(NativeHudInputs.Kind.ACTIONBAR, inputs.kind());
                assertEquals(NativeHudMessage.ANIMATION_LIFETIME, inputs.ticks());
                assertTrue(inputs.restart());
                // The frontend resolves the flattened text with its own program built from the same sources.
                final var message = inputs.resolve(new ResourcePackStorage(List.of()).getJsonUiProgram());
                final var nodes = new ArrayList<JsonObject>();
                collect(JsonParser.parseString(message.scene()).getAsJsonObject().getAsJsonObject("root"), nodes);
                assertEquals(List.of(caption), nodes.stream().filter(n -> n.has("text")).map(n -> n.get("text").getAsString()).toList());
                assertFalse(buffer.isReadable());
            } finally {
                buffer.release();
            }
            channels.removeChannels(List.of(NativeHudInputs.CHANNEL));
            channels.addChannels(List.of(NativeHudInputs.Kind.ACTIONBAR.channel()));
            final var settings = mock(ClientSettingsStorage.class);
            when(settings.textFiltering()).thenReturn(true);
            storage.put(ClientSettingsStorage.class, settings);
            final var title = translate(protocol, user, SetTitlePacket_TitleType.Title, "Java title", "Safe title");
            assertEquals(TextUtil.stringToNbt("Safe title"), title.get(Types.TAG, 0));
            assertFalse(title.isCancelled());
            assertEquals(ClientboundPackets26_4.SET_TITLE_TEXT, title.getPacketType());
            translate(protocol, user, SetTitlePacket_TitleType.Clear, "");
            assertEquals(1, sent.size());
            assertTrue(translate(protocol, user, SetTitlePacket_TitleType.Actionbar, "").isCancelled());
            assertEquals(1, sent.size());
            assertTrue(translate(protocol, user, SetTitlePacket_TitleType.Actionbar, "Original", "Safe bar").isCancelled());
            final var split = Unpooled.wrappedBuffer(sent.get(1));
            try {
                assertEquals(ClientboundPackets26_4.CUSTOM_PAYLOAD.getId(), Types.VAR_INT.readPrimitive(split));
                assertEquals(NativeHudInputs.Kind.ACTIONBAR.channel(), Types.STRING.read(split));
                final var bar = NativeHudInputs.TYPE.read(split);
                assertEquals(NativeHudInputs.Kind.ACTIONBAR, bar.kind());
                final var message = bar.resolve(resources.getJsonUiProgram());
                final var nodes = new ArrayList<JsonObject>();
                collect(JsonParser.parseString(message.scene()).getAsJsonObject().getAsJsonObject("root"), nodes);
                assertEquals(List.of("Safe bar"), nodes.stream().filter(n -> n.has("text")).map(n -> n.get("text").getAsString()).toList());
            } finally {
                split.release();
            }
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void commandOutputJoinsTheNativeChatPanelAndKeepsJavaHistory(final boolean raw) throws Exception {
        Assumptions.assumeTrue(NativeHudPacketTest.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var resources = new ResourcePackStorage(List.of());
        resources.setLoadedOnJavaClient();
        final String token = "a".repeat(64);
        resources.setUiContextToken(token);
        assertTrue(resources.confirmUiContext(new NativeUiContext.Confirmation(4, token)));
        final var channels = new ChannelStorage();
        channels.addChannels(List.of(NativeHudInputs.CHANNEL));
        final Map<Class<?>, Object> storage = new HashMap<>();
        storage.put(ResourcePackStorage.class, resources);
        storage.put(ChannelStorage.class, channels);
        storage.put(NativeHudChatState.class, new NativeHudChatState());
        final var user = mock(UserConnection.class);
        ConnectionFixtures.bindStorage(user, storage);
        final var sent = new ArrayList<NativeHudInputs>();
        final var platform = mock(ViaBedrockPlatform.class);
        when(platform.getLogger()).thenReturn(Logger.getAnonymousLogger());
        try (var via = mockStatic(ViaBedrock.class);
             var wrappers = mockStatic(PacketWrapper.class)) {
            via.when(ViaBedrock::getPlatform).thenReturn(platform);
            wrappers.when(() -> PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user)).thenAnswer(call -> {
                final var payload = spy(new PacketWrapperImpl(ClientboundPackets26_4.CUSTOM_PAYLOAD, null, user));
                doAnswer(send -> {
                    final var buffer = Unpooled.buffer();
                    try {
                        payload.writeToBuffer(buffer);
                        Types.VAR_INT.readPrimitive(buffer);
                        assertEquals(NativeHudInputs.CHANNEL, Types.STRING.read(buffer));
                        sent.add(NativeHudInputs.TYPE.read(buffer));
                    } finally {
                        buffer.release();
                    }
                    return null;
                }).when(payload).send(BedrockProtocol.class);
                return payload;
            });
            final String message = "Incorrect permission level for command: time.";
            final var input = Unpooled.buffer();
            try {
                BedrockTypes.COMMAND_ORIGIN_DATA.write(input, new CommandOriginData(CommandOriginType.Player, UUID.randomUUID(), ""));
                BedrockTypes.STRING.write(input, CommandOutputType.AllOutput.name());
                BedrockTypes.UNSIGNED_INT_LE.write(input, 0L);
                BedrockTypes.UNSIGNED_VAR_INT.write(input, 1);
                BedrockTypes.STRING.write(input, raw ? "ignored" : message);
                Types.BOOLEAN.write(input, false);
                BedrockTypes.STRING_ARRAY.write(input, new String[0]);
                BedrockTypes.OPTIONAL_STRING.write(input, raw ? """
                        {"rawtext":[{"text":"Incorrect permission level "},{"text":"for command: time."}]}
                        """ : null);
                BedrockTypes.OPTIONAL_STRING.write(input, null);
                final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.COMMAND_OUTPUT, input, user);
                final var mapping = new ChatProtocol().mapping(packet);
                mapping.applyType(packet);
                mapping.handler().handle(packet);
                assertFalse(input.isReadable());
                // Java chat keeps the line for its chat screen; the native chat panel draws it on the HUD.
                assertFalse(packet.isCancelled());
                assertEquals(ClientboundPackets26_4.SYSTEM_CHAT, packet.getPacketType());
            } finally {
                input.release();
            }
            assertEquals(1, sent.size());
            assertEquals(NativeHudInputs.Kind.CHAT, sent.getFirst().kind());
            final var nodes = new ArrayList<JsonObject>();
            collect(JsonParser.parseString(sent.getFirst().resolve(new ResourcePackStorage(List.of()).getJsonUiProgram()).scene())
                    .getAsJsonObject().getAsJsonObject("root"), nodes);
            assertEquals(List.of("§c" + message), nodes.stream().filter(node -> node.get("type").getAsString().equals("label")
                    && node.get("visible").getAsBoolean()).map(node -> node.get("text").getAsString()).toList());
        }
    }

    @Test
    void timingChangesWaitForTheNextJavaTitleInsteadOfRestartingTheCurrentOne() throws Exception {
        final var user = mock(UserConnection.class, RETURNS_DEEP_STUBS);
        final Map<Class<?>, Object> storage = new HashMap<>();
        storage.put(NativeHudTitleState.class, new NativeHudTitleState());
        storage.put(ResourcePackStorage.class, mock(ResourcePackStorage.class));
        storage.put(ChannelStorage.class, new ChannelStorage());
        ConnectionFixtures.bindStorage(user, storage);
        final var protocol = new TestProtocol();
        final var timings = new ArrayList<List<Integer>>();
        try (var wrappers = mockStatic(PacketWrapper.class)) {
            final var clear = spy(new PacketWrapperImpl(ClientboundPackets26_4.CLEAR_TITLES, null, user));
            doNothing().when(clear).send(BedrockProtocol.class);
            wrappers.when(() -> PacketWrapper.create(ClientboundPackets26_4.CLEAR_TITLES, user)).thenReturn(clear);
            wrappers.when(() -> PacketWrapper.create(ClientboundPackets26_4.SET_TITLES_ANIMATION, user)).thenAnswer(call -> {
                final var animation = spy(new PacketWrapperImpl(ClientboundPackets26_4.SET_TITLES_ANIMATION, null, user));
                doAnswer(send -> {
                    timings.add(List.of(animation.get(Types.INT, 0), animation.get(Types.INT, 1), animation.get(Types.INT, 2)));
                    return null;
                }).when(animation).send(BedrockProtocol.class);
                return animation;
            });
            assertFalse(translate(protocol, user, SetTitlePacket_TitleType.Title, "First").isCancelled());
            assertTrue(translate(protocol, user, SetTitlePacket_TitleType.Times, "").isCancelled());
            assertFalse(translate(protocol, user, SetTitlePacket_TitleType.Subtitle, "Late").isCancelled());
            assertTrue(timings.isEmpty());
            verify(clear, never()).send(BedrockProtocol.class);
            assertFalse(translate(protocol, user, SetTitlePacket_TitleType.Title, "Second").isCancelled());
            verify(clear).send(BedrockProtocol.class);
            assertFalse(clear.get(Types.BOOLEAN, 0), "Remove the previous subtitle without resetting the new timing");
            assertEquals(List.of(List.of(0, 0, 0)), timings);
            assertTrue(translate(protocol, user, SetTitlePacket_TitleType.Reset, "").isCancelled());
            assertFalse(translate(protocol, user, SetTitlePacket_TitleType.Title, "Third").isCancelled());
            assertFalse(translate(protocol, user, SetTitlePacket_TitleType.Title, "Fourth").isCancelled());
            assertEquals(List.of(List.of(0, 0, 0), List.of(10, 70, 20)), timings);
        }
    }

    @Test
    void prefixedTitlesReachAnAuthoredRootPanelInsteadOfTheJavaTitle() throws Exception {
        final var program = hudProgram();
        // The frontend builds its own program from the same sources and resolves only the sent inputs.
        final var frontend = hudProgram();
        final var resources = mock(ResourcePackStorage.class, RETURNS_DEEP_STUBS);
        when(resources.isLoadedOnJavaClient()).thenReturn(true);
        when(resources.getJsonUiProgram()).thenReturn(program);
        when(resources.getUiContextGeneration()).thenReturn(2);
        final var channels = new ChannelStorage();
        channels.addChannels(List.of(NativeHudInputs.CHANNEL));
        final Map<Class<?>, Object> storage = new HashMap<>();
        storage.put(ResourcePackStorage.class, resources);
        storage.put(ChannelStorage.class, channels);
        storage.put(NativeHudTitleState.class, new NativeHudTitleState());
        storage.put(NativeHudBossBars.class, new NativeHudBossBars());
        final var user = mock(UserConnection.class, RETURNS_DEEP_STUBS);
        when(user.getProtocolInfo().getClientState()).thenReturn(State.PLAY);
        ConnectionFixtures.bindStorage(user, storage);
        final var sent = new ArrayList<Map.Entry<NativeHudInputs.Kind, NativeHudMessage>>();
        final var protocol = new TestProtocol();
        try (var wrappers = mockStatic(PacketWrapper.class)) {
            wrappers.when(() -> PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user)).thenAnswer(call -> {
                final var payload = spy(new PacketWrapperImpl(ClientboundPackets26_4.CUSTOM_PAYLOAD, null, user));
                doAnswer(send -> {
                    final var buffer = Unpooled.buffer();
                    try {
                        payload.writeToBuffer(buffer);
                        Types.VAR_INT.readPrimitive(buffer);
                        assertEquals(NativeHudInputs.CHANNEL, Types.STRING.read(buffer));
                        final var inputs = NativeHudInputs.TYPE.read(buffer);
                        sent.add(Map.entry(inputs.kind(), inputs.resolve(frontend)));
                    } finally {
                        buffer.release();
                    }
                    return null;
                }).when(payload).send(BedrockProtocol.class);
                return payload;
            });
            assertTrue(translate(protocol, user, SetTitlePacket_TitleType.Title, "%obj%Chop 5 logs").isCancelled(),
                    "The routed title must not reach the Java title renderer");
            assertEquals(List.of("Chop 5 logs"), rootText(sent));
            assertEquals(List.of(), titleText(sent));
            final int delivered = sent.size();
            translate(protocol, user, SetTitlePacket_TitleType.Title, "%obj%Chop 5 logs");
            assertEquals(1, sent.subList(delivered, sent.size()).size(), "A repeated title resends only the title scene");
            translate(protocol, user, SetTitlePacket_TitleType.Title, "Arena opens");
            assertEquals(List.of("Chop 5 logs"), rootText(sent));
            assertEquals(List.of("Arena opens"), titleText(sent));
        }
    }

    private static JsonUiProgram hudProgram() {
        return new JsonUiProgram(Map.of("ui/hud_screen.json", """
                {"namespace":"hud","hud_screen":{"type":"screen","$screen_content":"hud.root_panel"},
                 "root_panel":{"type":"panel","controls":[
                   {"titles":{"type":"panel","factory":{"name":"hud_title_text_factory","control_ids":{"hud_title_text":"hud.title"}}}}]},
                 "title":{"type":"label","text":"#text","bindings":[{"binding_name":"#hud_title_text_string","binding_name_override":"#text"}]}}
                """.getBytes(StandardCharsets.UTF_8)), List.of(Map.of("ui/hud_screen.json", """
                {"namespace":"hud","hud_screen":{"$screen_bg_content":"objective.root"},
                 "title":{"bindings":[{"binding_name":"#hud_title_text_string","binding_name_override":"#text"},
                   {"binding_type":"view","target_property_name":"#visible",
                   "source_property_name":"(not (#text = '') and ((#text < '%') or (#text > '&')))"}]}}
                """.getBytes(StandardCharsets.UTF_8), "ui/objective.json", """
                {"namespace":"objective","root":{"type":"panel","controls":[
                  {"data":{"type":"panel","bindings":[
                    {"binding_name":"#hud_title_text_string"},
                    {"binding_name":"#hud_title_text_string","binding_name_override":"#kept","binding_condition":"visibility_changed"},
                    {"binding_type":"view","target_property_name":"#visible","source_property_name":
                      "(not (#hud_title_text_string = #kept) and not ((#hud_title_text_string - '%obj%') = #hud_title_text_string))"}]}},
                  {"text":{"type":"label","font_scale_factor":0.5,"text":"#shown","bindings":[
                    {"binding_type":"view","source_control_name":"data","resolve_sibling_scope":true,
                      "source_property_name":"#kept","target_property_name":"#kept"},
                    {"binding_type":"view","source_property_name":"(#kept - '%obj%')","target_property_name":"#shown"},
                    {"binding_type":"view","source_property_name":"(not (#kept = ''))","target_property_name":"#visible"}]}}]}}
                """.getBytes(StandardCharsets.UTF_8))));
    }

    private static List<String> rootText(final List<Map.Entry<NativeHudInputs.Kind, NativeHudMessage>> sent) {
        return latestText(sent, NativeHudInputs.Kind.ROOT);
    }

    private static List<String> titleText(final List<Map.Entry<NativeHudInputs.Kind, NativeHudMessage>> sent) {
        return latestText(sent, NativeHudInputs.Kind.TITLE);
    }

    private static List<String> latestText(final List<Map.Entry<NativeHudInputs.Kind, NativeHudMessage>> sent, final NativeHudInputs.Kind channel) {
        final var latest = sent.reversed().stream().filter(entry -> entry.getKey().equals(channel)).findFirst().orElseThrow();
        final var nodes = new ArrayList<JsonObject>();
        collect(JsonParser.parseString(latest.getValue().scene()).getAsJsonObject().getAsJsonObject("root"), nodes);
        return nodes.stream().filter(node -> node.get("type").getAsString().equals("label")
                && node.get("visible").getAsBoolean()).map(node -> node.get("text").getAsString()).toList();
    }

    private static PacketWrapper translate(final TestProtocol protocol, final UserConnection user,
                                           final SetTitlePacket_TitleType type, final String text) throws Exception {
        return translate(protocol, user, type, text, "");
    }

    private static PacketWrapper translate(final TestProtocol protocol, final UserConnection user, final SetTitlePacket_TitleType type,
                                           final String text, final String filtered) throws Exception {
        final var input = Unpooled.buffer();
        try {
            BedrockTypes.VAR_INT.write(input, type.getValue());
            BedrockTypes.STRING.write(input, text);
            for (int i = 0; i < 3; i++) {
                BedrockTypes.VAR_INT.write(input, 0);
            }
            BedrockTypes.STRING.write(input, "sender");
            BedrockTypes.STRING.write(input, "platform");
            BedrockTypes.STRING.write(input, filtered);
            final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.SET_TITLE, input, user);
            final var mapping = protocol.mapping(packet);
            mapping.applyType(packet);
            mapping.handler().handle(packet);
            assertFalse(input.isReadable());
            return packet;
        } finally {
            input.release();
        }
    }

    private static void collect(final JsonObject node, final List<JsonObject> nodes) {
        nodes.add(node);
        for (final var child : node.getAsJsonArray("children")) {
            collect(child.getAsJsonObject(), nodes);
        }
    }

    private static final class ChatProtocol extends BedrockProtocol {

        private ChatProtocol() {
            ChatPackets.register(this);
        }

        private PacketMapping mapping(final PacketWrapper packet) {
            return this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
        }

    }

    private static final class TestProtocol extends BedrockProtocol {

        private TestProtocol() {
            HudPackets.register(this);
        }

        private PacketMapping mapping(final PacketWrapper packet) {
            return this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
        }

    }

}
