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
package net.raphimc.viabedrock.protocol.model;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.CameraAimAssistClientState;
import net.raphimc.viabedrock.api.model.CameraAimAssistMessage;
import net.raphimc.viabedrock.api.model.CameraAimAssistView;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.packet.CameraPackets;
import net.raphimc.viabedrock.protocol.storage.CameraEffectsStorage;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CameraAimAssistBridgeTest {

    @Test
    void metadataChangesSendOnlyBindingsAndSnapshotsRestoreAllAcceptedState() {
        final var bridge = new CameraAimAssistBridge();
        final var view = new CameraAimAssistView(new CameraAimAssistData.Definitions(List.of(), List.of(), 0), null, null, Map.of(), null);
        final var actor = mock(Entity.class);
        final var uuid = UUID.randomUUID();
        final var lifetime = UUID.randomUUID();
        when(actor.javaUuid()).thenReturn(uuid);
        when(actor.nativeLifetime()).thenReturn(lifetime);
        when(actor.uniqueId()).thenReturn(-7L);
        final var metadata = new HashMap<ActorDataIds, EntityData>();
        when(actor.entityData()).thenReturn(metadata);
        metadata.put(ActorDataIds.AIM_ASSIST_PRIORITY_PRESET_ID, new EntityData(136, EntityDataTypesBedrock.INT, -2));
        metadata.put(ActorDataIds.AIM_ASSIST_PRIORITY_CATEGORY_ID, new EntityData(137, EntityDataTypesBedrock.INT, 4));
        metadata.put(ActorDataIds.AIM_ASSIST_PRIORITY_ACTOR_ID, new EntityData(138, EntityDataTypesBedrock.LONG, 9L));
        final var messages = new ArrayList<CameraAimAssistMessage>();
        bridge.publish(view, List.of(actor), actor, false, messages::add, message -> fail(message));
        assertEquals(2, messages.size());
        assertTrue(bridge.accepts(1, null));
        assertFalse(bridge.accepts(0, null));
        final var state = new CameraAimAssistClientState();
        messages.forEach(message -> state.accept(0, message));
        final var binding = state.binding(uuid, _ -> lifetime);
        assertEquals(-2, binding.presetId());
        assertEquals(4, binding.categoryId());
        assertEquals(0, binding.actorId());
        assertTrue(binding.localPlayer());
        messages.clear();
        bridge.publish(view, List.of(actor), actor, false, messages::add, message -> fail(message));
        assertTrue(messages.isEmpty());
        metadata.put(ActorDataIds.AIM_ASSIST_PRIORITY_ACTOR_ID, new EntityData(138, EntityDataTypesBedrock.INT, 9));
        bridge.publish(view, List.of(actor), actor, false, messages::add, message -> fail(message));
        assertEquals(1, messages.size());
        assertEquals(9, ((CameraAimAssistMessage.Binding) messages.getFirst()).actorId());
        messages.clear();
        bridge.publish(view, List.of(actor), actor, true, messages::add, message -> fail(message));
        assertEquals(2, messages.size());
        assertTrue(((CameraAimAssistMessage.Fragment) messages.getFirst()).resetBindings());
        assertFalse(bridge.accepts(1, null));
        assertTrue(bridge.accepts(4, null));
        messages.clear();
        bridge.publish(view, List.of(), null, false, messages::add, message -> fail(message));
        assertEquals(new CameraAimAssistMessage.Remove(6, uuid, lifetime), messages.getFirst());
    }

    @Test
    void incompleteCameraUpdatesDoNotDisconnectOrReplaceTheCurrentView() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        CameraPackets.register(protocol);
        final var user = mock(UserConnection.class, RETURNS_DEEP_STUBS);
        final var storage = mock(CameraEffectsStorage.class);
        doReturn(storage).when(user).get(CameraEffectsStorage.class);
        for (final var packet : List.of(ClientboundBedrockPackets.CAMERA_PRESETS, ClientboundBedrockPackets.CAMERA_SPLINE,
                ClientboundBedrockPackets.CAMERA_INSTRUCTION, ClientboundBedrockPackets.CAMERA_AIM_ASSIST,
                ClientboundBedrockPackets.CAMERA_AIM_ASSIST_PRESETS, ClientboundBedrockPackets.CAMERA_AIM_ASSIST_ACTOR_PRIORITY,
                ClientboundBedrockPackets.CAMERA_SHAKE, ClientboundBedrockPackets.CONTROL_SCHEME_SET)) {
            final var handler = ArgumentCaptor.forClass(PacketHandler.class);
            verify(protocol).registerClientbound(eq(packet), isNull(), handler.capture());
            final var b = Unpooled.buffer();
            try {
                if (packet != ClientboundBedrockPackets.CONTROL_SCHEME_SET) {
                    b.writeByte(1);
                }
                final var wrapper = new PacketWrapperImpl(packet, b, user);
                handler.getValue().handle(wrapper);
                assertTrue(wrapper.isCancelled());
            } finally {
                b.release();
            }
        }
        verifyNoInteractions(storage);
    }

    @Test
    void controlSchemeHandlerRetainsEveryRawByteAndRejectsTrailingFieldsBeforeMutation() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        CameraPackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.CONTROL_SCHEME_SET), isNull(), handler.capture());
        assertEquals(327, ClientboundBedrockPackets.CONTROL_SCHEME_SET.getId());
        final var user = mock(UserConnection.class);
        final var storage = new CameraEffectsStorage(user);
        when(user.get(CameraEffectsStorage.class)).thenReturn(storage);
        assertNull(storage.controlScheme());
        for (int scheme = 0; scheme < 256; scheme++) {
            final var b = Unpooled.buffer().writeByte(scheme);
            try {
                final var wrapper = new PacketWrapperImpl(ClientboundBedrockPackets.CONTROL_SCHEME_SET, b, user);
                handler.getValue().handle(wrapper);
                assertTrue(wrapper.isCancelled());
                assertEquals(scheme, storage.controlScheme());
            } finally {
                b.release();
            }
        }
        final var trailing = Unpooled.buffer().writeByte(1).writeByte(2);
        try {
            handler.getValue().handle(new PacketWrapperImpl(ClientboundBedrockPackets.CONTROL_SCHEME_SET, trailing, user));
            assertEquals(255, storage.controlScheme());
        } finally {
            trailing.release();
        }
    }

}
