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

import com.viaversion.nbt.tag.ByteTag;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.IntTag;
import com.viaversion.nbt.tag.Tag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import java.util.Map;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PlayerRespawnState;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.EntityAttribute;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.GameRulesStorage;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

final class RespawnInventoryTest {

    private final UserConnection user = mock(UserConnection.class);
    private final InventoryTracker inventory = new InventoryTracker(this.user);

    @Test
    void respawnRestoresOnlyKeptStacksAndEquipmentWithTheirServerIds() throws Exception {
        final var main = this.inventory.getInventoryContainer();
        populate(main.getItem(1), 306, 7, 2, new ByteTag((byte) 1));
        populate(main.getItem(7), 887, 14, 3, null);
        populate(main.getItem(9), 307, 18, 4, new ByteTag((byte) 2));
        populate(main.getItem(10), 639, 4, 5, new IntTag(1));
        populate(this.inventory.getArmorContainer().getItem(0), 346, 1, 7, new ByteTag((byte) 1));
        populate(this.inventory.getArmorContainer().getItem(3), 349, 1, 8, new ByteTag((byte) 0));
        populate(this.inventory.getOffhandContainer().getItem(0), 358, 1, 9, new ByteTag((byte) 1));
        populate(this.inventory.getHudContainer().getItem(0), 306, 1, 10, null);

        this.respawn(false);

        assertEquals(7, main.getItem(1).amount());
        assertEquals(2, main.getItem(1).netId());
        assertTrue(main.getItem(7).isEmpty());
        assertEquals(4, main.getItem(9).netId());
        assertTrue(main.getItem(10).isEmpty());
        assertEquals(7, this.inventory.getArmorContainer().getItem(0).netId());
        assertTrue(this.inventory.getArmorContainer().getItem(3).isEmpty());
        assertEquals(9, this.inventory.getOffhandContainer().getItem(0).netId());
        assertTrue(this.inventory.getHudContainer().getItem(0).isEmpty());
    }

    @Test
    void aKeptHelmetRestoresTheJavaMenuEvenWhenEveryInventoryStackWasDropped() throws Exception {
        populate(this.inventory.getInventoryContainer().getItem(7), 887, 14, 3, null);
        populate(this.inventory.getArmorContainer().getItem(0), 346, 1, 7, new ByteTag((byte) 1));
        this.respawn(false);
        assertTrue(this.inventory.getInventoryContainer().getItem(7).isEmpty());
        assertEquals(7, this.inventory.getArmorContainer().getItem(0).netId());
    }

    @Test
    void keepInventoryAlsoRestoresUnmarkedItems() throws Exception {
        populate(this.inventory.getInventoryContainer().getItem(7), 887, 14, 3, null);
        this.respawn(true);
        assertEquals(14, this.inventory.getInventoryContainer().getItem(7).amount());
    }

    private void respawn(final boolean keepInventory) throws Exception {
        final var entities = mock(EntityTracker.class);
        final var player = mock(ClientPlayerEntity.class);
        final var rules = mock(GameRulesStorage.class);
        when(this.user.get(InventoryTracker.class)).thenReturn(this.inventory);
        when(this.user.get(EntityTracker.class)).thenReturn(entities);
        when(this.user.get(GameSessionStorage.class)).thenReturn(mock(GameSessionStorage.class));
        when(this.user.get(GameRulesStorage.class)).thenReturn(rules);
        when(this.user.get(ChunkTracker.class)).thenReturn(mock(ChunkTracker.class));
        when(rules.<Boolean>getGameRule("keepInventory")).thenReturn(keepInventory);
        when(entities.getClientPlayer()).thenReturn(player);
        when(player.isInitiallySpawned()).thenReturn(true);
        when(player.isDead()).thenReturn(true);
        when(player.attributes()).thenReturn(Map.of("minecraft:health", mock(EntityAttribute.class)));

        final var packet = mock(PacketWrapper.class);
        when(packet.user()).thenReturn(this.user);
        when(packet.read(BedrockTypes.POSITION_3F)).thenReturn(Position3f.ZERO);
        when(packet.read(Types.BYTE)).thenReturn((byte) PlayerRespawnState.ReadyToSpawn.getValue());
        try (var packets = mockStatic(PacketWrapper.class);
                var factory = mockStatic(PacketFactory.class);
                var world = mockStatic(WorldPackets.class)) {
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.SET_HELD_SLOT, this.user))
                    .thenReturn(mock(PacketWrapper.class));
            new TestProtocol().respawn(packet);
            factory.verify(() -> PacketFactory.sendJavaContainerSetContent(this.user, this.inventory.getInventoryContainer()));
        }
    }

    private static void populate(final BedrockItem item, final int id, final int count, final int netId, final Tag keep) {
        item.setIdentifier(id);
        item.setAmount(count);
        item.setNetId(netId);
        if (keep != null) {
            final CompoundTag tag = new CompoundTag();
            tag.put("minecraft:keep_on_death", keep);
            item.setTag(tag);
        }
    }

    private static final class TestProtocol extends BedrockProtocol {
        private void respawn(final PacketWrapper packet) throws Exception {
            ClientPlayerPackets.register(this);
            this.clientboundMappings.mappedPacket(State.PLAY, ClientboundBedrockPackets.RESPAWN.getId()).handler().handle(packet);
        }
    }

}
