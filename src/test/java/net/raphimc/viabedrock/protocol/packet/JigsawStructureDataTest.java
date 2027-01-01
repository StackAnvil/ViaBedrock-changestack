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
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.ViaManager;
import com.viaversion.viaversion.api.protocol.ProtocolManager;
import com.viaversion.viaversion.api.protocol.packet.Direction;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.connection.UserConnectionImpl;
import com.viaversion.viaversion.debug.DebugHandlerImpl;
import com.viaversion.viaversion.exception.CancelException;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class JigsawStructureDataTest {

    private MockedStatic<Via> via;
    private UserConnectionImpl user;
    private BedrockProtocol protocol;

    @BeforeEach
    void configureConnection() {
        this.via = mockStatic(Via.class);
        final ViaManager manager = mock(ViaManager.class);
        when(manager.getProtocolManager()).thenReturn(mock(ProtocolManager.class));
        when(manager.debugHandler()).thenReturn(new DebugHandlerImpl());
        this.via.when(Via::getManager).thenReturn(manager);
        this.user = new UserConnectionImpl(null, true);
        this.user.getProtocolInfo().setServerState(State.CONFIGURATION);
        this.protocol = new BedrockProtocol();
        JoinPackets.register(this.protocol);
    }

    @AfterEach
    void closePlatform() {
        this.via.close();
    }

    @Test
    void malformedRulesBlockJoinUntilReplaced() {
        final CompoundTag rules = new CompoundTag();
        for (final String name : new String[]{"processors", "template_pools", "jigsaws", "structure_sets"}) {
            rules.put(name, new ListTag<>());
        }
        this.send(rules);
        final ByteBuf duplicate = Unpooled.buffer();
        BedrockTypes.NETWORK_TAG.write(duplicate, rules);
        BedrockTypes.NETWORK_TAG.write(duplicate, rules);
        this.receive(duplicate);
        assertNull(this.user.get(JoinPackets.PendingStructures.class));

        this.send(rules);
        final ByteBuf incomplete = Unpooled.buffer();
        BedrockTypes.NETWORK_TAG.write(incomplete, rules);
        incomplete.writerIndex(incomplete.writerIndex() - 1);
        this.receive(incomplete);
        assertNull(this.user.get(JoinPackets.PendingStructures.class));

        this.send(rules);
        assertEquals(rules, this.user.remove(JoinPackets.PendingStructures.class).rules());
    }

    @Test
    void emptyServerListsPrepareExactlyOneJoin() {
        final ByteBuf buffer = Unpooled.wrappedBuffer(HexFormat.of().parseHex(
                "0a0009076a6967736177730900090a70726f636573736f72730900090e7374727563747572655f736574730900090e74656d706c6174655f706f6f6c73090000"));
        this.receive(buffer);
        assertNotNull(this.user.remove(JoinPackets.PendingStructures.class));
        assertNull(this.user.get(JoinPackets.PendingStructures.class));
    }

    @Test
    void missingRequiredFieldsInLaterEntriesInvalidateTheWholeReplacement() {
        final CompoundTag rules = new CompoundTag();
        rules.put("processors", new ListTag<>());
        rules.put("template_pools", new ListTag<>());
        rules.put("structure_sets", new ListTag<>());
        final CompoundTag jigsaw = new CompoundTag();
        final CompoundTag description = new CompoundTag();
        description.putString("identifier", "test:camp");
        jigsaw.put("description", description);
        jigsaw.putString("step", "surface_structures");
        jigsaw.putString("start_pool", "test:pool");
        jigsaw.putInt("max_depth", 3);
        final CompoundTag height = new CompoundTag();
        height.putString("type", "constant");
        height.putInt("value", 64);
        jigsaw.put("start_height", height);
        final ListTag<CompoundTag> jigsaws = new ListTag<>();
        jigsaws.add(jigsaw);
        rules.put("jigsaws", jigsaws);
        this.send(rules);
        assertEquals(rules, this.user.get(JoinPackets.PendingStructures.class).rules());

        final CompoundTag incomplete = jigsaw.copy();
        incomplete.remove("start_pool");
        jigsaws.add(incomplete);
        this.send(rules);
        assertNull(this.user.get(JoinPackets.PendingStructures.class));

        incomplete.putString("start_pool", "test:second_pool");
        this.send(rules);
        assertEquals(rules, this.user.remove(JoinPackets.PendingStructures.class).rules());
    }

    @Test
    void aMalformedReplacementInvalidatesThePreviousRulesUntilAnotherValidPacket() {
        final CompoundTag rules = new CompoundTag();
        rules.put("processors", new ListTag<>());
        rules.put("jigsaws", new ListTag<>());
        rules.put("structure_sets", new ListTag<>());
        final CompoundTag pool = new CompoundTag();
        final CompoundTag description = new CompoundTag();
        description.putString("identifier", "test:pool");
        pool.put("description", description);
        pool.put("elements", new ListTag<>());
        final ListTag<CompoundTag> pools = new ListTag<>();
        pools.add(pool);
        rules.put("template_pools", pools);
        this.send(rules);
        assertEquals(pools, this.user.get(JoinPackets.PendingStructures.class).rules().get("template_pools"));

        this.user.getProtocolInfo().setServerState(State.PLAY);
        description.remove("identifier");
        this.send(rules);
        assertNull(this.user.get(JoinPackets.PendingStructures.class));
        description.putString("identifier", "test:pool");
        this.send(rules);
        assertNotNull(this.user.get(JoinPackets.PendingStructures.class));

        final ListTag<ListTag<CompoundTag>> nested = new ListTag<>();
        nested.add(pools);
        rules.put("template_pools", nested);
        this.send(rules);
        assertNull(this.user.get(JoinPackets.PendingStructures.class));
        rules.remove("template_pools");
        this.send(rules);
        assertNull(this.user.get(JoinPackets.PendingStructures.class));
        rules.put("template_pools", pools);
        this.send(rules);
        assertNotNull(this.user.get(JoinPackets.PendingStructures.class));
    }

    private void send(final CompoundTag rules) {
        final ByteBuf buffer = Unpooled.buffer();
        BedrockTypes.NETWORK_TAG.write(buffer, rules);
        this.receive(buffer);
    }

    private void receive(final ByteBuf buffer) {
        try {
            final var wrapper = new PacketWrapperImpl(ClientboundBedrockPackets.JIGSAW_STRUCTURE_DATA, buffer, this.user);
            assertThrows(CancelException.class, () -> this.protocol.transform(Direction.CLIENTBOUND, State.PLAY, wrapper));
            assertTrue(wrapper.isCancelled());
            assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }
    }

}
