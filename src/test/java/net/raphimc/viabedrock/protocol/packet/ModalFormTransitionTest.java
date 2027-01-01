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

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viaversion.libs.fastutil.ints.IntObjectPair;
import com.viaversion.viaversion.libs.mcstructs.converter.impl.v1_21_5.NbtConverter_v1_21_5;
import com.viaversion.viaversion.libs.mcstructs.dialog.body.PlainMessageBody;
import com.viaversion.viaversion.libs.mcstructs.dialog.impl.MultiActionDialog;
import com.viaversion.viaversion.libs.mcstructs.dialog.serializer.DialogSerializer;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.lenni0451.mcstructs_bedrock.forms.serializer.FormSerializer;
import net.raphimc.viabedrock.ConnectionFixtures;
import net.raphimc.viabedrock.api.model.NativeFormMessage;
import net.raphimc.viabedrock.api.model.container.ChestContainer;
import net.raphimc.viabedrock.api.model.container.VirtualContainer;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.api.resourcepack.ui.ServerFormUi;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ModalFormCancelReason;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.storage.NpcDialogueStorage;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ModalFormTransitionTest {

    @ParameterizedTest
    @CsvSource({"0,true", "1,false"})
    void confirmationReturnsTheBooleanForTheSelectedButton(final int index, final String expected) throws Exception {
        final var user = confirmedFormClient();
        final var open = new PacketWrapperImpl(100, Unpooled.EMPTY_BUFFER, user);
        open.write(BedrockTypes.UNSIGNED_VAR_INT, 12);
        open.write(BedrockTypes.STRING, """
                {"type":"modal","title":"Confirm","content":"Select an option","button1":"First","button2":"Second"}
                """);
        open.resetReader();
        FormPackets.handleModalFormRequest(open);
        assertEquals(NativeFormMessage.CHANNEL, open.get(Types.STRING, 0));
        final var selection = new CompoundTag();
        selection.putInt("button_id", index);
        assertEquals(expected, FormPackets.modalResponse(user.get(InventoryTracker.class).getCurrentForm().right(), selection, List.of()));
    }

    @Test
    void confirmedClientCanOpenTheBundledFormWithoutServerOverrides() throws Exception {
        final var user = confirmedFormClient();
        final var open = new PacketWrapperImpl(100, Unpooled.EMPTY_BUFFER, user);
        open.write(BedrockTypes.UNSIGNED_VAR_INT, 12);
        open.write(BedrockTypes.STRING, """
                {"type":"form","title":"Colors","content":"Choose a color","buttons":[{"text":"Red"}]}
                """);
        open.resetReader();
        FormPackets.handleModalFormRequest(open);
        assertEquals(NativeFormMessage.CHANNEL, open.get(Types.STRING, 0));
        assertEquals(12, open.get(NativeFormMessage.TYPE, 0).formId());
    }

    private static UserConnection confirmedFormClient() {
        Assumptions.assumeTrue(ModalFormTransitionTest.class.getResource("/assets/viabedrock/builtin_ui.zip") != null);
        final var user = mock(UserConnection.class);
        final var inventory = new InventoryTracker(user);
        when(user.get(InventoryTracker.class)).thenReturn(inventory);
        final var channels = new ChannelStorage();
        channels.addChannels(List.of(NativeFormMessage.CHANNEL));
        when(user.get(ChannelStorage.class)).thenReturn(channels);
        final var packs = spy(new ResourcePackStorage(List.of()));
        packs.setLoadedOnJavaClient();
        doReturn(5).when(packs).getUiContextGeneration();
        when(user.get(ResourcePackStorage.class)).thenReturn(packs);
        return user;
    }

    @ParameterizedTest
    @CsvSource({"false,false", "false,true", "true,false", "true,true"})
    void actionFormsSendOnlyTheFormToConfirmedProgramAndOtherwiseUseOrdinaryControls(final boolean confirmed, final boolean empty) throws Exception {
        final var user = mock(UserConnection.class);
        final var inventory = new InventoryTracker(user);
        when(user.get(InventoryTracker.class)).thenReturn(inventory);
        final var channels = new ChannelStorage();
        channels.addChannels(List.of(NativeFormMessage.CHANNEL));
        when(user.get(ChannelStorage.class)).thenReturn(channels);
        final var packs = spy(new ResourcePackStorage(List.of()));
        doReturn(true).when(packs).isLoadedOnJavaClient();
        doReturn(confirmed ? 5 : 0).when(packs).getUiContextGeneration();
        final var forms = mock(ServerFormUi.class);
        doReturn(forms).when(packs).getServerFormUi();
        final var scene = JsonParser.parseString("""
                {"format":1,"root":{"type":"button","action":0,"children":[{"type":"label","text":"First"}]},
                 "fallback":{"title":"Choices","content":"Body","buttons":[{"text":"First"}]}}
                """).getAsJsonObject();
        if (empty) {
            scene.add("root", JsonParser.parseString("{\"type\":\"panel\",\"children\":[]}"));
        }
        when(forms.resolve(any())).thenReturn(scene);
        when(user.get(ResourcePackStorage.class)).thenReturn(packs);
        final var input = Unpooled.buffer();
        try (var packets = mockStatic(PacketFactory.class)) {
            BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(input, 17);
            BedrockTypes.STRING.write(input, """
                    {"type":"form","title":"Choices","content":"Body","buttons":[{"text":"First"}]}
                    """);
            final var request = new PacketWrapperImpl(100, input, user);
            FormPackets.handleModalFormRequest(request);
            assertEquals(17, inventory.getCurrentForm().leftInt());
            if (confirmed) {
                assertEquals(NativeFormMessage.CHANNEL, request.get(Types.STRING, 0));
                final var message = request.get(NativeFormMessage.TYPE, 0);
                assertEquals(5, message.context());
                assertEquals(17, message.formId());
                // Only the original form crosses the network; no resolved scene or exported program.
                final var form = JsonParser.parseString(message.form()).getAsJsonObject();
                assertEquals("form", form.get("type").getAsString());
                assertFalse(form.has("root"));
                assertFalse(form.has("program"));
            } else {
                final var dialog = DialogSerializer.V1_21_6.getDirectCodec().deserialize(
                        NbtConverter_v1_21_5.INSTANCE, request.get(Types.TRUSTED_COMPOUND_TAG_HOLDER, 0).value()).get();
                assertEquals("First", ((MultiActionDialog) dialog).getActions().get(0).getLabel().asUnformattedString());
            }
        } finally {
            input.release();
        }
    }

    @Test
    void rawtextStoryFormUsesAcceptedTranslationsWithoutChangingItsResponseShape() throws Exception {
        final var user = mock(UserConnection.class);
        final var inventory = new InventoryTracker(user);
        when(user.get(InventoryTracker.class)).thenReturn(inventory);
        final var channels = new ChannelStorage();
        channels.addChannels(List.of(NativeFormMessage.CHANNEL));
        when(user.get(ChannelStorage.class)).thenReturn(channels);
        final var content = new InMemoryContent();
        content.putString("manifest.json", """
                {"format_version":2,"header":{"uuid":"11111111-1111-1111-1111-111111111111",
                "version":[1,0,0],"name":"Story language probe"}}
                """);
        content.putString("texts/en_US.lang", "story.title=Opening story\nstory.body=Find the exit.\n");
        final var packs = spy(new ResourcePackStorage(List.of(new ResourcePack(content))));
        doReturn(true).when(packs).isLoadedOnJavaClient();
        doReturn(5).when(packs).getUiContextGeneration();
        final var forms = mock(ServerFormUi.class);
        doReturn(forms).when(packs).getServerFormUi();
        when(forms.resolve(any())).thenReturn(new JsonObject());
        when(user.get(ResourcePackStorage.class)).thenReturn(packs);
        final var input = Unpooled.buffer();
        try (var packets = mockStatic(PacketFactory.class)) {
            BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(input, 42);
            BedrockTypes.STRING.write(input, """
                    {"type":"custom_form","title":{"rawtext":[{"translate":"story.title"}]},
                    "content":[{"type":"label","text":{"rawtext":[{"translate":"story.body"}]}}]}
                    """);
            final var request = new PacketWrapperImpl(100, input, user);
            FormPackets.handleModalFormRequest(request);
            assertFalse(request.isCancelled());
            assertEquals(42, inventory.getCurrentForm().leftInt());
            assertEquals(NativeFormMessage.CHANNEL, request.get(Types.STRING, 0));
            // The frontend receives the translated form itself.
            assertTrue(request.get(NativeFormMessage.TYPE, 0).form().contains("Opening story"));
            final var decoded = JsonParser.parseString(
                    FormSerializer.serialize(inventory.getCurrentForm().right())).getAsJsonObject();
            assertEquals("Opening story", decoded.get("title").getAsString());
            assertEquals("Find the exit.", decoded.getAsJsonArray("content").get(0).getAsJsonObject().get("text").getAsString());
            assertEquals("[null]", ServerFormUi.responseValues(decoded, null).toString());
        } finally {
            input.release();
        }
    }

    @Test
    void actionDialogTranslatesButtonsWithTheSamePackAsItsTitleAndBody() throws Exception {
        final var user = mock(UserConnection.class);
        final var inventory = new InventoryTracker(user);
        when(user.get(InventoryTracker.class)).thenReturn(inventory);
        when(user.get(ChannelStorage.class)).thenReturn(new ChannelStorage());
        final var content = new InMemoryContent();
        content.putString("manifest.json", """
                {"format_version":2,"header":{"uuid":"11111111-1111-1111-1111-111111111111",
                "version":[1,0,0],"name":"Dialog language probe"}}
                """);
        content.putString("texts/en_US.lang", "probe.title=Panel title\nprobe.body=Panel body\nprobe.choice=Translated choice\n");
        final var packs = new ResourcePackStorage(List.of(new ResourcePack(content)));
        when(user.get(ResourcePackStorage.class)).thenReturn(packs);

        final var input = Unpooled.buffer();
        try (var packets = mockStatic(PacketFactory.class)) {
            BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(input, 17);
            BedrockTypes.STRING.write(input, """
                    {"type":"form","title":"%probe.title","content":"%probe.body",
                    "buttons":[{"text":"%probe.choice"},{"text":"Literal choice"}]}
                    """);
            final var request = new PacketWrapperImpl(100, input, user);
            FormPackets.handleModalFormRequest(request);
            final var dialog = DialogSerializer.V1_21_6.getDirectCodec().deserialize(
                    NbtConverter_v1_21_5.INSTANCE, request.get(Types.TRUSTED_COMPOUND_TAG_HOLDER, 0).value()).get();
            assertEquals("Panel title", dialog.getTitle().asUnformattedString());
            assertEquals(List.of("Panel body"), dialog.getBody().stream()
                    .map(body -> ((PlainMessageBody) body).getContents().asUnformattedString()).toList());
            assertEquals(List.of("Translated choice", "Literal choice"), ((MultiActionDialog) dialog).getActions().stream()
                    .map(button -> button.getLabel().asUnformattedString()).toList());
        } finally {
            input.release();
        }
    }

    @Test
    void serverFormReplacesContainerAndRetainsFormThroughCloseAcknowledgement() throws Exception {
        final var user = mock(UserConnection.class);
        final var storage = new HashMap<Class<?>, Object>();
        ConnectionFixtures.bindStorage(user, storage);
        final var inventory = new InventoryTracker(user);
        storage.put(InventoryTracker.class, inventory);
        final var chest = new ChestContainer(user, (byte) 6, null, null, 27);
        inventory.setCurrentContainer(chest);
        final var channels = new ChannelStorage();
        channels.addChannels(List.of(NativeFormMessage.CHANNEL));
        storage.put(ChannelStorage.class, channels);
        final var packs = spy(new ResourcePackStorage(List.of()));
        final var forms = mock(ServerFormUi.class);
        doReturn(true).when(packs).isLoadedOnJavaClient();
        doReturn(5).when(packs).getUiContextGeneration();
        doReturn(forms).when(packs).getServerFormUi();
        when(forms.resolve(any())).thenReturn(new JsonObject());
        storage.put(ResourcePackStorage.class, packs);

        try (var packets = mockStatic(PacketFactory.class)) {
            final var input = Unpooled.buffer();
            try {
                BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(input, 17);
                BedrockTypes.STRING.write(input, "{\"type\":\"form\",\"title\":\"\",\"content\":\"\",\"buttons\":[]}");
                final var request = new PacketWrapperImpl(100, input, user);
                FormPackets.handleModalFormRequest(request);
                assertFalse(request.isCancelled());
                assertNull(inventory.getCurrentContainer());
                assertSame(chest, inventory.getPendingCloseContainer());
                assertEquals(17, inventory.getCurrentForm().leftInt());
                assertEquals(17, request.get(NativeFormMessage.TYPE, 0).formId());
                packets.verify(() -> PacketFactory.sendJavaContainerClose(user, 6));
                packets.verify(() -> PacketFactory.sendBedrockContainerClose(user, (byte) 6, ContainerType.NONE));
                final var form = inventory.getCurrentForm();
                final var acknowledgement = new PacketWrapperImpl(47, Unpooled.buffer(), user);
                acknowledgement.write(Types.BYTE, (byte) ContainerType.NONE.getValue());
                acknowledgement.write(Types.BOOLEAN, false);
                acknowledgement.resetReader();
                acknowledgement.write(Types.VAR_INT, 6);
                InventoryPackets.handleContainerClose(acknowledgement);
                assertTrue(acknowledgement.isCancelled());
                assertFalse(inventory.isContainerOpen());
                assertSame(form, inventory.getCurrentForm());
            } finally {
                input.release();
            }
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void activeFormOrNpcDialogueReturnsUserBusyWithoutClosingInventory(final boolean npcDialogue) throws Exception {
        final var user = mock(UserConnection.class);
        final var inventory = new InventoryTracker(user);
        when(user.get(InventoryTracker.class)).thenReturn(inventory);
        if (npcDialogue) {
            final var npc = new NpcDialogueStorage();
            npc.open(1, 2, "", "[]");
            when(user.get(NpcDialogueStorage.class)).thenReturn(npc);
        } else {
            inventory.setCurrentForm(IntObjectPair.of(4,
                    FormSerializer.deserialize("{\"type\":\"form\",\"title\":\"\",\"content\":\"\",\"buttons\":[]}")));
        }
        assertFormBusy(user);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void loadingPlayerDeclinesTheFormWithoutReservingItsId(final boolean changingDimension) throws Exception {
        final var user = mock(UserConnection.class);
        final var inventory = new InventoryTracker(user);
        when(user.get(InventoryTracker.class)).thenReturn(inventory);
        when(user.get(ChannelStorage.class)).thenReturn(new ChannelStorage());
        when(user.get(ResourcePackStorage.class)).thenReturn(new ResourcePackStorage(List.of()));
        final var entities = mock(EntityTracker.class);
        final var player = mock(ClientPlayerEntity.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(entities.getClientPlayer()).thenReturn(player);
        when(player.isInitiallySpawned()).thenReturn(changingDimension);
        when(player.isLoadingDimension()).thenReturn(changingDimension);
        assertFormBusy(user);
        assertNull(inventory.getCurrentForm());
    }

    @Test
    void formBeforeLoadingScreenClosesOnceWhenTerrainIsReady() throws Exception {
        final var user = mock(UserConnection.class);
        final var inventory = new InventoryTracker(user);
        when(user.get(InventoryTracker.class)).thenReturn(inventory);
        when(user.get(ResourcePackStorage.class)).thenReturn(new ResourcePackStorage(List.of()));
        final var entities = mock(EntityTracker.class);
        final var player = mock(ClientPlayerEntity.class);
        when(user.get(EntityTracker.class)).thenReturn(entities);
        when(entities.getClientPlayer()).thenReturn(player);
        when(player.isInitiallySpawned()).thenReturn(true);
        when(player.isLoadingDimension()).thenReturn(true);
        when(player.isDimensionScreenPending()).thenReturn(true);
        final var protocol = mock(BedrockProtocol.class);
        ClientPlayerPackets.register(protocol);
        final var ready = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerServerbound(eq(ServerboundPackets26_3.PLAYER_LOADED), isNull(), ready.capture());
        final var response = mock(PacketWrapper.class);
        try (var wrappers = mockStatic(PacketWrapper.class)) {
            wrappers.when(() -> PacketWrapper.create(ServerboundBedrockPackets.MODAL_FORM_RESPONSE, user)).thenReturn(response);
            final var early = request(user, 451);
            FormPackets.handleModalFormRequest(early);
            assertTrue(early.isCancelled());
            verifyNoInteractions(response);
            when(player.isDimensionScreenPending()).thenReturn(false);
            ready.getValue().handle(new PacketWrapperImpl(0, Unpooled.EMPTY_BUFFER, user));
            ready.getValue().handle(new PacketWrapperImpl(0, Unpooled.EMPTY_BUFFER, user));
            verify(response).write(BedrockTypes.UNSIGNED_VAR_INT, 451);
            verify(response).write(Types.BYTE, (byte) ModalFormCancelReason.UserClosed.getValue());
            verify(response).sendToServer(BedrockProtocol.class);
            assertNull(inventory.getCurrentForm());
        }
    }

    @Test
    void incomingFormLeavesVirtualInventoryOpenForItsOwnCloseRequest() throws Exception {
        final var user = mock(UserConnection.class);
        final var inventory = new InventoryTracker(user);
        when(user.get(InventoryTracker.class)).thenReturn(inventory);
        final var menu = new VirtualContainer(user, (byte) 8, null, 10, 42L);
        inventory.setCurrentContainer(menu);

        assertFormBusy(user);
        assertSame(menu, inventory.getCurrentContainer());
        assertNull(inventory.getPendingCloseContainer());
        assertNull(inventory.getCurrentForm());
    }

    @Test
    void replacementWithReusedIdWaitsForTheRightExitAndSurvivesDuplicateAcknowledgement() throws Exception {
        final var user = mock(UserConnection.class);
        final var inventory = new InventoryTracker(user);
        when(user.get(InventoryTracker.class)).thenReturn(inventory);
        when(user.get(ChannelStorage.class)).thenReturn(new ChannelStorage());
        when(user.get(ResourcePackStorage.class)).thenReturn(new ResourcePackStorage(List.of()));
        final var close = mock(PacketWrapper.class);
        final var show = mock(PacketWrapper.class);
        when(show.user()).thenReturn(user);
        try (var wrappers = mockStatic(PacketWrapper.class)) {
            wrappers.when(() -> PacketWrapper.create(ServerboundBedrockPackets.MODAL_FORM_RESPONSE, user)).thenReturn(close);
            wrappers.when(() -> PacketWrapper.create(ClientboundPackets26_4.SHOW_DIALOG, user)).thenReturn(show);
            final var first = request(user, 451);
            FormPackets.handleModalFormRequest(first);
            inventory.setNativeForm(true);
            final int token = inventory.beginFormExit();
            final var second = request(user, 451);
            FormPackets.handleModalFormRequest(second);
            assertTrue(second.isCancelled());
            final var replacement = inventory.getCurrentForm();
            assertNotNull(replacement);
            final var protocol = mock(BedrockProtocol.class);
            InventoryPackets.register(protocol);
            final var handler = ArgumentCaptor.forClass(PacketHandler.class);
            verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.CLOSE_FORM),
                    eq(ClientboundPackets26_4.CLEAR_DIALOG), handler.capture());
            final var repeat = new PacketWrapperImpl(ClientboundBedrockPackets.CLOSE_FORM, Unpooled.EMPTY_BUFFER, user);
            handler.getValue().handle(repeat);
            assertTrue(repeat.isCancelled());
            assertSame(replacement, inventory.getCurrentForm());
            inventory.finishFormExit(Integer.toString(token + 1));
            verifyNoInteractions(close, show);
            inventory.finishFormExit(Integer.toString(token));
            inventory.finishFormExit(Integer.toString(token));
            final var order = inOrder(close, show);
            order.verify(close).write(BedrockTypes.UNSIGNED_VAR_INT, 451);
            order.verify(close).sendToServer(BedrockProtocol.class);
            order.verify(show).send(BedrockProtocol.class);
            verify(close, times(1)).sendToServer(BedrockProtocol.class);
            assertSame(replacement, inventory.getCurrentForm());
        }
    }

    private static PacketWrapper request(final UserConnection user, final int id) throws Exception {
        final var request = new PacketWrapperImpl(100, Unpooled.EMPTY_BUFFER, user);
        request.write(BedrockTypes.UNSIGNED_VAR_INT, id);
        request.write(BedrockTypes.STRING, """
                {"type":"form","title":"Selection","content":"","buttons":[{"text":"Choose"}]}
                """);
        request.resetReader();
        return request;
    }

    @Test
    void modalFormWaitsForVirtualExitAndReservesTheScreen() throws Exception {
        final var user = mock(UserConnection.class);
        final var inventory = new InventoryTracker(user);
        when(user.get(InventoryTracker.class)).thenReturn(inventory);
        when(user.get(ChannelStorage.class)).thenReturn(new ChannelStorage());
        when(user.get(ResourcePackStorage.class)).thenReturn(new ResourcePackStorage(List.of()));
        final var menu = new VirtualContainer(user, (byte) 8, null, 10, 42L);
        inventory.setCurrentContainer(menu);
        menu.requestScreenClose();
        final var request = new PacketWrapperImpl(100, Unpooled.EMPTY_BUFFER, user);
        request.write(BedrockTypes.UNSIGNED_VAR_INT, 451);
        request.write(BedrockTypes.STRING, """
                {"type":"form","title":"Selection","content":"","buttons":[{"text":"Choose"}]}
                """);
        request.resetReader();
        FormPackets.handleModalFormRequest(request);
        assertTrue(request.isCancelled());
        assertEquals(451, inventory.getCurrentForm().leftInt());
        assertSame(menu, inventory.getCurrentContainer());
        assertFormBusy(user);
        final var show = mock(PacketWrapper.class);
        when(show.user()).thenReturn(user);
        try (var wrappers = mockStatic(PacketWrapper.class);
             var packets = mockStatic(PacketFactory.class)) {
            wrappers.when(() -> PacketWrapper.create(ClientboundPackets26_4.SHOW_DIALOG, user)).thenReturn(show);
            menu.beginClose();
            verify(show).send(BedrockProtocol.class);
        }
    }

    private static void assertFormBusy(final UserConnection user) throws Exception {
        final var response = mock(PacketWrapper.class);
        try (var wrappers = mockStatic(PacketWrapper.class);
             var packets = mockStatic(PacketFactory.class)) {
            wrappers.when(() -> PacketWrapper.create(ServerboundBedrockPackets.MODAL_FORM_RESPONSE, user)).thenReturn(response);
            final var input = Unpooled.buffer();
            try {
                BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(input, 17);
                BedrockTypes.STRING.write(input, "{\"type\":\"form\",\"title\":\"Selection\",\"content\":\"\",\"buttons\":[]}");
                final var request = new PacketWrapperImpl(100, input, user);
                FormPackets.handleModalFormRequest(request);
                assertTrue(request.isCancelled());
                assertFalse(input.isReadable());
                verify(response).write(BedrockTypes.UNSIGNED_VAR_INT, 17);
                verify(response).write(Types.BYTE, (byte) ModalFormCancelReason.UserBusy.getValue());
                verify(response).sendToServer(BedrockProtocol.class);
                packets.verifyNoInteractions();
            } finally {
                input.release();
            }
        }
    }

}
