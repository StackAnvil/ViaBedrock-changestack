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
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class RecordDanceTest {

    private final UserConnection user = mock(UserConnection.class);
    private final EntityTracker tracker = mock(EntityTracker.class);
    private final TestProtocol protocol = new TestProtocol();

    @BeforeAll
    static void initializeTypes() throws Exception {
        Class.forName("com.viaversion.viaversion.api.minecraft.data.StructuredDataKey");
    }

    RecordDanceTest() {
        when(this.user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class, RETURNS_DEEP_STUBS));
        when(this.user.get(ChannelStorage.class)).thenReturn(mock(ChannelStorage.class));
        when(this.user.get(EntityTracker.class)).thenReturn(this.tracker);
        WorldEffectPackets.register(this.protocol);
    }

    private Entity actor(final EntityTypes26_4 type, final Position3f position) {
        final Entity actor = new Entity(this.user, 5, 6, "minecraft:" + type.name().toLowerCase(Locale.ROOT), 7, UUID.randomUUID(), type);
        actor.setPosition(position);
        return actor;
    }

    @Test
    void signedPositionAndReplacementHandleControlOnlyNearbyParrots() throws Exception {
        final Entity near = this.actor(EntityTypes26_4.PARROT, new Position3f(1.96F, -0.5F, 2.5F));
        final Entity far = this.actor(EntityTypes26_4.PARROT, new Position3f(1.97F, -0.5F, 2.5F));
        final Entity other = this.actor(EntityTypes26_4.PIGLIN, new Position3f(-1.5F, -0.5F, 2.5F));
        near.entityData().put(ActorDataIds.RESERVED_0, new EntityData(0, EntityDataTypesBedrock.LONG, 1L));
        when(this.tracker.getEntities()).thenReturn(List.of(near, far, other));
        this.start(0, 0);
        assertTrue(near.entityFlags().contains(ActorFlags.DANCING));
        assertFalse(far.entityFlags().contains(ActorFlags.DANCING));
        assertFalse(other.entityFlags().contains(ActorFlags.DANCING));
        this.start(Long.MIN_VALUE, 0);
        this.update(0, 0);
        this.update(Long.MIN_VALUE, 5);
        assertTrue(near.entityFlags().contains(ActorFlags.DANCING));
        this.update(Long.MIN_VALUE, 0);
        assertEquals(1L, near.entityData().get(ActorDataIds.RESERVED_0).<Long>value());
    }

    @Test
    void allayAtTenBlocksSendsJavaPoseAndStopsWhenLeavingTheRadius() throws Exception {
        final Entity allay = this.actor(EntityTypes26_4.ALLAY, new Position3f(-1.5F, 9.5F, 2.5F));
        when(this.tracker.getEntities()).thenReturn(List.of(allay));
        final var data = mock(PacketWrapper.class);
        try (MappingOverrides mappings = new MappingOverrides();
             var packets = mockStatic(PacketWrapper.class)) {
            mappings.set("javaEntityDataFields", Map.of(EntityTypes26_4.ALLAY, List.of(EntityDataFields.DANCING)));
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.SET_ENTITY_DATA, this.user)).thenReturn(data);
            this.start(4, 0);
            verify(data).write(VersionedTypes.V26_4.entityDataList, List.of(new EntityData(0, VersionedTypes.V26_4.entityDataTypes().booleanType, true)));
            allay.setPosition(new Position3f(-1.5F, 9.501F, 2.5F));
            allay.tick();
            verify(data).write(VersionedTypes.V26_4.entityDataList, List.of(new EntityData(0, VersionedTypes.V26_4.entityDataTypes().booleanType, false)));
            assertFalse(allay.entityFlags().contains(ActorFlags.DANCING));
        }
    }

    @Test
    void malformedNotificationsCannotReplaceOrStopAnActiveDance() throws Exception {
        final Entity actor = this.actor(EntityTypes26_4.PARROT, new Position3f(-1.5F, -0.5F, 2.5F));
        when(this.tracker.getEntities()).thenReturn(List.of(actor));
        this.start(6, 0);
        this.start(7, -1);
        this.start(8, 1);
        this.translate(ClientboundBedrockPackets.UPDATE_SOUND_DATA, Unpooled.buffer().writeLongLE(6).writeByte(0).writeByte(0).writeByte(1));
        assertTrue(actor.entityFlags().contains(ActorFlags.DANCING));
        this.update(6, 0);
        assertFalse(actor.entityFlags().contains(ActorFlags.DANCING));
    }

    private void start(final long handle, final int extra) throws Exception {
        // Signed varints for (-2, -1, 2), followed by an unsigned 64-bit handle.
        final var buffer = Unpooled.buffer().writeByte(3).writeByte(1).writeByte(4).writeLongLE(handle).writeByte(0);
        buffer.writerIndex(11 + extra);
        this.translate(ClientboundBedrockPackets.RECORD_STARTED, buffer);
    }

    private void update(final long handle, final int tag) throws Exception {
        final var buffer = Unpooled.buffer().writeLongLE(handle).writeByte(tag).writeByte(tag);
        this.translate(ClientboundBedrockPackets.UPDATE_SOUND_DATA, buffer);
    }

    private void translate(final ClientboundBedrockPackets id, final ByteBuf buffer) throws Exception {
        try {
            final var packet = new PacketWrapperImpl(id, buffer, this.user);
            this.protocol.dispatch(packet);
            assertTrue(packet.isCancelled());
        } finally {
            buffer.release();
        }
    }

    private static final class TestProtocol extends BedrockProtocol {

        void dispatch(final PacketWrapperImpl packet) throws Exception {
            final var mapping = this.clientboundMappings.mappedPacket(State.PLAY, packet.getId());
            mapping.applyType(packet);
            mapping.handler().handle(packet);
        }

    }

}
