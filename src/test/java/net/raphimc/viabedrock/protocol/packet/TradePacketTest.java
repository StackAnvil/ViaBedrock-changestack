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
import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.TradeOffer;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TradePacketTest {

    @Test
    void malformedTradeRefreshCannotReachTheOpenInventory() throws Exception {
        final var protocol = mock(BedrockProtocol.class);
        TradePackets.register(protocol);
        final var handler = ArgumentCaptor.forClass(PacketHandler.class);
        verify(protocol).registerClientbound(eq(ClientboundBedrockPackets.UPDATE_TRADE), eq(ClientboundPackets26_4.OPEN_SCREEN), handler.capture());
        final var user = mock(UserConnection.class);
        final var inventory = mock(InventoryTracker.class);
        when(user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class, RETURNS_DEEP_STUBS));
        when(user.get(InventoryTracker.class)).thenReturn(inventory);
        final var input = Unpooled.buffer();
        try {
            // Container, type, legacy size, tier, two signed actor ids, empty title and both UI flags.
            input.writeBytes(new byte[]{2, 15, 0, 0, 2, 1, 0, 1, 1});
            final int header = input.writerIndex();
            final CompoundTag offers = new CompoundTag();
            offers.put("Recipes", new ListTag<>(CompoundTag.class));
            BedrockTypes.NETWORK_TAG.write(input, offers);
            final int size = input.writerIndex();
            input.writeByte(0);
            for (int length : new int[]{size + 1, size - 1, header - 1}) {
                final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.UPDATE_TRADE, input.slice(0, length), user);
                handler.getValue().handle(packet);
                assertTrue(packet.isCancelled());
            }
            input.writerIndex(header);
            BedrockTypes.NETWORK_TAG.write(input, new ListTag<>(CompoundTag.class));
            final var wrongRoot = new PacketWrapperImpl(ClientboundBedrockPackets.UPDATE_TRADE, input, user);
            handler.getValue().handle(wrongRoot);
            assertTrue(wrongRoot.isCancelled());
            verifyNoInteractions(inventory);
        } finally {
            input.release();
        }
    }

    @Test
    void readsNativeZeroSizeWithSignedActorIdsAndNetworkNbt() throws Exception {
        final var bytes = Unpooled.buffer();
        final CompoundTag offers = new CompoundTag();
        final CompoundTag recipe = new CompoundTag();
        recipe.putInt("netId", 4925);
        offers.put("Recipes", new ListTag<>(List.of(recipe)));
        try {
            bytes.writeByte(2);
            bytes.writeByte(15);
            BedrockTypes.VAR_INT.write(bytes, 0);
            BedrockTypes.VAR_INT.write(bytes, 1);
            BedrockTypes.VAR_LONG.write(bytes, -8589934485L);
            BedrockTypes.VAR_LONG.write(bytes, -1L);
            BedrockTypes.STRING.write(bytes, "entity.villager.librarian");
            bytes.writeBoolean(true);
            bytes.writeBoolean(true);
            BedrockTypes.NETWORK_TAG.write(bytes, offers);
            final var packet = new PacketWrapperImpl(ClientboundBedrockPackets.UPDATE_TRADE, bytes, null);
            final var update = TradePackets.Update.read(packet);
            assertEquals(2, update.containerId());
            assertEquals(ContainerType.TRADE, update.type());
            assertEquals(1, update.tier());
            assertEquals(-8589934485L, update.traderId());
            assertEquals("entity.villager.librarian", update.title());
            assertTrue(update.newTradeUi());
            assertTrue(update.economy());
            assertEquals(offers, update.data());
            assertEquals(0, bytes.readableBytes());
        } finally {
            bytes.release();
        }
    }

    @Test
    void encodesResolvedPriceThroughTheJavaCostModifierAndLocksHigherTiers() throws Exception {
        Class.forName(StructuredDataKey.class.getName());
        final var packet = new PacketWrapperImpl(0, null, null);
        final var offer = offer(16, 24, 1);
        TradePackets.writeOffer(packet, offer, 0,
                item -> new StructuredItem(item.identifier(), item.amount(), new StructuredDataContainer()));
        final var bytes = Unpooled.buffer();
        try {
            packet.writeToBuffer(bytes);
            assertEquals(0, Types.VAR_INT.read(bytes));
            assertEquals(24, VersionedTypes.V26_4.itemCost.read(bytes).amount());
            assertEquals(3, VersionedTypes.V26_4.item.read(bytes).identifier());
            assertNull(VersionedTypes.V26_4.optionalItemCost.read(bytes));
            assertTrue(bytes.readBoolean());
            assertEquals(0, bytes.readInt());
            assertEquals(16, bytes.readInt());
            assertEquals(2, bytes.readInt());
            assertEquals(-8, bytes.readInt());
            assertEquals(0F, bytes.readFloat());
            assertEquals(0, bytes.readInt());
            assertEquals(0, bytes.readableBytes());
        } finally {
            bytes.release();
        }
    }

    private static TradeOffer offer(final int cost, final int base, final int tier) {
        return new TradeOffer(0, 4925, tier, new TradeOffer.Ingredient(new BedrockItem(1, (short) 0, (byte) cost), true, base),
                null, new BedrockItem(3), 0, 16, 2);
    }

}
