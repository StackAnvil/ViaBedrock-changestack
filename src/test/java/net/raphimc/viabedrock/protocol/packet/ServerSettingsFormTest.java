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
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.protocol.packet.PacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.libs.fastutil.ints.IntObjectPair;
import com.viaversion.viaversion.libs.mcstructs.converter.impl.v1_21_5.NbtConverter_v1_21_5;
import com.viaversion.viaversion.libs.mcstructs.dialog.body.PlainMessageBody;
import com.viaversion.viaversion.libs.mcstructs.dialog.impl.NoticeDialog;
import com.viaversion.viaversion.libs.mcstructs.dialog.serializer.DialogSerializer;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.lenni0451.mcstructs_bedrock.forms.serializer.FormSerializer;
import net.raphimc.viabedrock.api.model.ServerSettingsFormMessage;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ModalFormCancelReason;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.protocol.storage.ServerSettingsFormStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

final class ServerSettingsFormTest {

    private static final String FORM = "{\"type\":\"custom_form\",\"title\":\"Server\",\"content\":[{\"type\":\"toggle\",\"text\":\"PvP\",\"default\":false}]}";

    private static final String EMPTY_CHOICES = """
            {"type":"custom_form","title":"Color","content":[{"type":"dropdown","text":"Choose","options":[]}]}
            """;

    @Test
    void malformedRequestsDoNotClaimTheDialogOrCloseAnActiveForm() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        InventoryPackets.register(protocol);
        final var close = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.CLOSE_FORM),
                eq(ClientboundPackets26_4.CLEAR_DIALOG), close.capture());
        final var user = mock(UserConnection.class);
        when(user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class, RETURNS_DEEP_STUBS));
        final var inventory = new InventoryTracker(user);
        when(user.get(InventoryTracker.class)).thenReturn(inventory);
        when(user.get(ResourcePackStorage.class)).thenReturn(new ResourcePackStorage(List.of()));
        final var input = Unpooled.buffer();
        try {
            BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(input, 17);
            BedrockTypes.STRING.write(input, FORM);
            final int length = input.readableBytes();
            input.writeByte(0);
            for (int size : List.of(length - 1, length + 1)) {
                final var request = new PacketWrapperImpl(100, input.slice(0, size), user);
                FormPackets.handleModalFormRequest(request);
                assertTrue(request.isCancelled());
                assertNull(inventory.getCurrentForm());
            }

            FormPackets.handleModalFormRequest(new PacketWrapperImpl(100, input.slice(0, length), user));
            final var active = inventory.getCurrentForm();
            assertEquals(17, active.leftInt());
            final var invalid = new PacketWrapperImpl(ClientboundBedrockPackets.CLOSE_FORM, input.slice(length, 1), user);
            close.getValue().handle(invalid);
            assertTrue(invalid.isCancelled());
            assertSame(active, inventory.getCurrentForm());
        } finally {
            input.release();
        }
    }

    @Test
    void settingsScreenSurvivesUnrelatedModalCloseAndAnswersOnceWithItsId() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        InventoryPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.CLOSE_FORM),
                eq(ClientboundPackets26_4.CLEAR_DIALOG), handler.capture());
        final var user = mock(UserConnection.class);
        when(user.get(InventoryTracker.class)).thenReturn(new InventoryTracker(user));
        final var settings = new ServerSettingsFormStorage();
        final var channels = mock(ChannelStorage.class);
        final var resources = mock(ResourcePackStorage.class, RETURNS_DEEP_STUBS);
        when(user.get(ServerSettingsFormStorage.class)).thenReturn(settings);
        when(user.get(ChannelStorage.class)).thenReturn(channels);
        when(user.get(ResourcePackStorage.class)).thenReturn(resources);
        when(channels.hasChannel(ServerSettingsFormMessage.CHANNEL)).thenReturn(true);
        when(resources.getTexts().translate(any(String.class))).thenAnswer(call -> call.getArgument(0));
        when(resources.getUiContextGeneration()).thenReturn(3);
        final List<PacketWrapper> sent = new ArrayList<>();
        try (var packets = mockStatic(PacketWrapper.class)) {
            packets.when(() -> PacketWrapper.create(any(PacketType.class), any(UserConnection.class))).thenAnswer(call ->
                    new PacketWrapperImpl(call.<PacketType>getArgument(0), null, user) {
                        @Override
                        public void sendToServer(final Class<? extends Protocol> protocol, final boolean skipCurrentPipeline) {
                            sent.add(this);
                        }
                    });

            assertNull(this.response(user, 7, FORM), "a response without an open settings screen is dropped");
            assertTrue(this.click(user, ServerSettingsFormMessage.REQUEST_IDENTIFIER, null));
            assertEquals(ServerboundBedrockPackets.SERVER_SETTINGS_REQUEST, sent.removeFirst().getPacketType());

            final var malformed = Unpooled.buffer();
            try {
                BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(malformed, 6);
                BedrockTypes.STRING.write(malformed, FORM);
                malformed.writeByte(0);
                final var response = new PacketWrapperImpl(ClientboundBedrockPackets.SERVER_SETTINGS_RESPONSE, malformed, user);
                FormPackets.handleServerSettingsResponse(response);
                assertTrue(response.isCancelled());
            } finally {
                malformed.release();
            }

            assertNull(this.response(user, 6, EMPTY_CHOICES));
            final var message = this.response(user, 7, FORM);
            assertEquals(new ServerSettingsFormMessage(3, 7, message.form()), message);
            assertNull(this.response(user, 8, FORM), "one settings screen shows one form");

            final var close = new PacketWrapperImpl(ClientboundBedrockPackets.CLOSE_FORM, Unpooled.EMPTY_BUFFER, user);
            handler.getValue().handle(close);
            assertTrue(close.isCancelled(), "clearing a Java dialog here would discard the settings edits");
            assertTrue(sent.isEmpty());

            final var values = new CompoundTag();
            values.putBoolean("0", true);
            values.putBoolean("exit", true);
            this.click(user, ServerSettingsFormMessage.RESPONSE_PREFIX + 7, values);
            final PacketWrapper submitted = sent.removeFirst();
            assertEquals(ServerboundBedrockPackets.MODAL_FORM_RESPONSE, submitted.getPacketType());
            assertEquals(7, submitted.get(BedrockTypes.UNSIGNED_VAR_INT, 0));
            assertEquals("[true]\n", submitted.get(BedrockTypes.STRING, 0));
            this.click(user, ServerSettingsFormMessage.RESPONSE_PREFIX + 7, values);
            assertTrue(sent.isEmpty(), "an answered form is not answered again");

            this.click(user, ServerSettingsFormMessage.REQUEST_IDENTIFIER, null);
            assertEquals(ServerboundBedrockPackets.SERVER_SETTINGS_REQUEST, sent.removeFirst().getPacketType());
            this.response(user, 8, FORM);
            this.click(user, ServerSettingsFormMessage.RESPONSE_PREFIX + "dismiss", null);
            assertNull(settings.form(8));
            assertTrue(sent.isEmpty(), "leaving Options without opening Server sends no reply");
            assertNull(this.response(user, 9, FORM));

            this.click(user, ServerSettingsFormMessage.REQUEST_IDENTIFIER, null);
            assertEquals(ServerboundBedrockPackets.SERVER_SETTINGS_REQUEST, sent.removeFirst().getPacketType());
            this.response(user, 8, FORM);
            this.click(user, ServerSettingsFormMessage.REQUEST_IDENTIFIER, null);
            assertEquals(ServerboundBedrockPackets.SERVER_SETTINGS_REQUEST, sent.removeFirst().getPacketType());
            assertTrue(sent.isEmpty(), "opening the Server page does not cancel the preview");
            assertNull(settings.form(8));
            this.response(user, 9, FORM);
            final var closed = new CompoundTag();
            closed.putBoolean("closed", true);
            this.click(user, ServerSettingsFormMessage.RESPONSE_PREFIX + 9, closed);
            final PacketWrapper cancelled = sent.removeFirst();
            assertEquals(9, cancelled.get(BedrockTypes.UNSIGNED_VAR_INT, 0));
            assertTrue(cancelled.get(Types.BOOLEAN, 1));
            assertEquals((byte) ModalFormCancelReason.UserClosed.getValue(), cancelled.get(Types.BYTE, 0));
        }
    }

    @Test
    void customTextAcceptsTheDialogLimitAndRejectsLongerSubmissions() throws Exception {
        final var form = FormSerializer.deserialize("""
                {"type":"custom_form","title":"Name","content":[{"type":"input","text":"Name","placeholder":""}]}
                """);
        final var values = new CompoundTag();
        final String name = "a".repeat(100);
        values.putString("0", name);
        assertEquals("[\"" + name + "\"]", FormPackets.modalResponse(form, values, List.of()));
        values.putString("0", name + "b");
        assertNull(FormPackets.modalResponse(form, values, List.of()));
    }

    @Test
    void customChoicesKeepTheirIndicesAndRejectNonfiniteSliderValues() throws Exception {
        final var form = FormSerializer.deserialize("""
                {"type":"custom_form","title":"Choices","content":[
                  {"type":"dropdown","text":"Color","options":["Red","Blue"],"default":0},
                  {"type":"step_slider","text":"Size","steps":["S","M","L"],"default":0},
                  {"type":"slider","text":"Count","min":1,"max":10,"default":1,"step":1}
                ]}
                """);
        final var values = new CompoundTag();
        values.putString("0", "1");
        values.putString("1", "2");
        values.putFloat("2", 6F);
        assertEquals("[1,2,6]", FormPackets.modalResponse(form, values, List.of()));
        values.putFloat("2", Float.NaN);
        assertNull(FormPackets.modalResponse(form, values, List.of()));
        values.putFloat("2", 5F);
        values.putString("1", "3");
        assertNull(FormPackets.modalResponse(form, values, List.of()));
    }

    @Test
    void invalidDocumentShowsNoticeAndCancelsOnlyItsOwnRequestOnDismissal() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        InventoryPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerServerbound(eq(ServerboundPackets26_3.CUSTOM_CLICK_ACTION),
                eq(ServerboundBedrockPackets.MODAL_FORM_RESPONSE), handler.capture());
        final var user = mock(UserConnection.class);
        final var inventory = new InventoryTracker(user);
        when(user.get(InventoryTracker.class)).thenReturn(inventory);
        when(user.get(ResourcePackStorage.class)).thenReturn(new ResourcePackStorage(List.of()));
        for (String invalid : List.of("{", "[]", "{\"type\":\"unknown\"}", EMPTY_CHOICES, """
                {"type":"custom_form","title":"Size","content":[{"type":"step_slider","text":"Choose","steps":[]}]}
                """, """
                {"type":"custom_form","title":"Count","content":[{"type":"slider","text":"Choose","min":1,"max":7,"step":0,"default":2}]}
                """, """
                {"type":"custom_form","title":"Count","content":[{"type":"slider","text":"Choose","min":7,"max":1,"step":1,"default":2}]}
                """, """
                {"type":"custom_form","title":"Count","content":[{"type":"slider","text":"Choose","min":0,"max":1e80,"step":1,"default":2}]}
                """)) {
            final var input = Unpooled.buffer();
            try {
                BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(input, 17);
                BedrockTypes.STRING.write(input, invalid);
                final var request = new PacketWrapperImpl(100, input, user);
                FormPackets.handleModalFormRequest(request);
                assertFalse(request.isCancelled());
                final var dialog = assertInstanceOf(NoticeDialog.class, DialogSerializer.V1_21_6.getDirectCodec().deserialize(
                        NbtConverter_v1_21_5.INSTANCE, request.get(Types.TRUSTED_COMPOUND_TAG_HOLDER, 0).value()).get());
                assertEquals("serverUI.errorTitle", dialog.getTitle().asUnformattedString());
                assertEquals("serverUI.errorDescription", ((PlainMessageBody) dialog.getBody().getFirst()).getContents().asUnformattedString());
                assertTrue(inventory.isFormBlocked());
                final var exit = new CompoundTag();
                exit.putBoolean("exit", true);
                for (int id : List.of(16, 17, 17)) {
                    final var click = new PacketWrapperImpl(0, null, user);
                    click.write(Types.STRING, "viabedrock:form/" + id);
                    click.write(Types.CUSTOM_CLICK_ACTION_TAG, exit);
                    click.resetReader();
                    final boolean expected = id == 17 && inventory.isFormBlocked();
                    handler.getValue().handle(click);
                    if (expected) {
                        assertFalse(click.isCancelled());
                        assertEquals(17, click.get(BedrockTypes.UNSIGNED_VAR_INT, 0));
                        assertFalse(click.get(Types.BOOLEAN, 0));
                        assertTrue(click.get(Types.BOOLEAN, 1));
                        assertEquals((byte) ModalFormCancelReason.UserClosed.getValue(), click.get(Types.BYTE, 0));
                    } else {
                        assertTrue(click.isCancelled());
                    }
                    assertEquals(id == 16, inventory.isFormBlocked());
                }
            } finally {
                input.release();
            }
        }
    }

    @Test
    void nonCompoundClickKeepsTheActiveFormOpen() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        InventoryPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerServerbound(eq(ServerboundPackets26_3.CUSTOM_CLICK_ACTION),
                eq(ServerboundBedrockPackets.MODAL_FORM_RESPONSE), handler.capture());
        final var user = mock(UserConnection.class);
        final var inventory = new InventoryTracker(user);
        when(user.get(InventoryTracker.class)).thenReturn(inventory);

        final String action = """
                {"type":"form","title":"Color","content":"","buttons":[{"text":"Red"}]}
                """;
        inventory.setCurrentForm(IntObjectPair.of(8, FormSerializer.deserialize(action)));
        final var buffer = Unpooled.buffer();
        try {
            Types.STRING.write(buffer, "viabedrock:form/8");
            Types.CUSTOM_CLICK_ACTION_TAG.write(buffer, new StringTag("broken"));
            final var packet = new PacketWrapperImpl(0, buffer, user);
            handler.getValue().handle(packet);
            assertTrue(packet.isCancelled());
            assertEquals(8, inventory.getCurrentForm().leftInt());
        } finally {
            buffer.release();
        }
    }

    @Test
    void malformedChoicesCancelOnceInsteadOfSelectingTheFirstButtonOrThrowing() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        InventoryPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerServerbound(eq(ServerboundPackets26_3.CUSTOM_CLICK_ACTION),
                eq(ServerboundBedrockPackets.MODAL_FORM_RESPONSE), handler.capture());
        final var user = mock(UserConnection.class);
        final var inventory = new InventoryTracker(user);
        when(user.get(InventoryTracker.class)).thenReturn(inventory);

        final String action = """
                {"type":"form","title":"Color","content":"","buttons":[{"text":"Red"}]}
                """;
        final String custom = """
                {"type":"custom_form","title":"Color","content":[{"type":"dropdown","text":"Color","options":["Red","Blue"],"default":0}]}
                """;
        final var payload = new CompoundTag();
        payload.putString("0", "broken");
        payload.putInt("button_id", 1);
        for (String source : List.of(action, custom)) {
            inventory.setCurrentForm(IntObjectPair.of(8, FormSerializer.deserialize(source)));
            final var packet = new PacketWrapperImpl(0, null, user);
            packet.write(Types.STRING, "viabedrock:form/8");
            packet.write(Types.CUSTOM_CLICK_ACTION_TAG, payload);
            packet.resetReader();
            handler.getValue().handle(packet);
            assertFalse(packet.get(Types.BOOLEAN, 0));
            assertTrue(packet.get(Types.BOOLEAN, 1));
            assertEquals((byte) ModalFormCancelReason.UserClosed.getValue(), packet.get(Types.BYTE, 0));
            assertNull(inventory.getCurrentForm());
        }
    }

    private boolean click(final UserConnection user, final String id, final CompoundTag payload) {
        return FormPackets.handleServerSettingsClick(new PacketWrapperImpl(0, Unpooled.buffer(), user), id, payload);
    }

    private ServerSettingsFormMessage response(final UserConnection user, final int id, final String form) {
        final var data = Unpooled.buffer();
        BedrockTypes.UNSIGNED_VAR_INT.write(data, id);
        BedrockTypes.STRING.write(data, form);
        final var wrapper = new PacketWrapperImpl(0, data, user);
        FormPackets.handleServerSettingsResponse(wrapper);
        if (wrapper.isCancelled()) {
            return null;
        }
        assertEquals(ServerSettingsFormMessage.CHANNEL, wrapper.get(Types.STRING, 0));
        return wrapper.get(ServerSettingsFormMessage.TYPE, 0);
    }

}
