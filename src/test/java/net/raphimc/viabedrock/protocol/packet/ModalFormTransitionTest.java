/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.fastutil.ints.IntObjectPair;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import net.lenni0451.mcstructs_bedrock.forms.serializer.FormSerializer;
import net.raphimc.viabedrock.api.model.NativeFormMessage;
import net.raphimc.viabedrock.api.model.container.ChestContainer;
import net.raphimc.viabedrock.api.resourcepack.ui.ServerFormUi;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ModalFormCancelReason;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.storage.NpcDialogueStorage;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ModalFormTransitionTest {

    @Test
    void serverFormReplacesContainerAndRetainsFormThroughCloseAcknowledgement() throws Exception {
        final var user = mock(UserConnection.class);
        final var storage = new HashMap<Class<?>, Object>();
        when(user.get(any())).thenAnswer(call -> storage.get(call.getArgument(0)));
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
        doReturn(forms).when(packs).getServerFormUi();
        when(forms.resolve(any())).thenReturn(new JsonObject());
        storage.put(ResourcePackStorage.class, packs);

        try (var packets = mockStatic(PacketFactory.class)) {
            final var input = Unpooled.buffer();
            try {
                BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(input, 17);
                BedrockTypes.STRING.write(input, "{\"type\":\"form\",\"title\":\"\",\"content\":\"\",\"buttons\":[]}");
                final var request = new PacketWrapperImpl(100, input, user);
                InventoryPackets.handleModalFormRequest(request);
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
        final var response = mock(PacketWrapper.class);
        try (var wrappers = mockStatic(PacketWrapper.class);
             var packets = mockStatic(PacketFactory.class)) {
            wrappers.when(() -> PacketWrapper.create(ServerboundBedrockPackets.MODAL_FORM_RESPONSE, user)).thenReturn(response);
            final var input = Unpooled.buffer();
            try {
                BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(input, 17);
                BedrockTypes.STRING.write(input, "{}");
                final var request = new PacketWrapperImpl(100, input, user);
                InventoryPackets.handleModalFormRequest(request);
                assertTrue(request.isCancelled());
                verify(response).write(Types.BYTE, (byte) ModalFormCancelReason.UserBusy.getValue());
                verify(response).sendToServer(BedrockProtocol.class);
                packets.verifyNoInteractions();
            } finally {
                input.release();
            }
        }
    }

}
