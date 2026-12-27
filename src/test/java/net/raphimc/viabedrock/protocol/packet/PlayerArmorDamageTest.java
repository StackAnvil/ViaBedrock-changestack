/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.platform.ViaBedrockPlatform;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.EquipmentSlot;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class PlayerArmorDamageTest {

    private final UserConnection user = mock(UserConnection.class);
    private final InventoryTracker inventory = new InventoryTracker(this.user);
    private final GameSessionStorage game = mock(GameSessionStorage.class);

    @BeforeEach
    void start() throws ClassNotFoundException {
        Class.forName(StructuredDataKey.class.getName());
        when(this.user.get(InventoryTracker.class)).thenReturn(this.inventory);
        when(this.user.get(GameSessionStorage.class)).thenReturn(this.game);
        when(this.game.isInventoryServerAuthoritative()).thenReturn(true);
        final var entities = mock(EntityTracker.class);
        when(this.user.get(EntityTracker.class)).thenReturn(entities);
        final var player = mock(ClientPlayerEntity.class);
        when(entities.getClientPlayer()).thenReturn(player);
        when(player.javaId()).thenReturn(42);
        final var items = mock(ItemRewriter.class);
        when(this.user.get(ItemRewriter.class)).thenReturn(items);
        when(items.javaItem(any(BedrockItem.class))).thenReturn(new StructuredItem(1, 1, new StructuredDataContainer()));
    }

    @Test
    void rejectedEquipmentChangeKeepsMoreRecentDamageOnOtherArmor() {
        final var armor = this.inventory.getArmorContainer();
        armor.setItem(0, armor(346, 51, 162));
        armor.setItem(1, armor(347, 52, 7));
        armor.setItem(3, armor(349, 53, 0));
        final var before = armor.copy();
        armor.setItem(3, BedrockItem.empty());

        final PacketWrapper update = this.damage(0, 163, 1, 8);
        armor.restoreItems(before);

        assertEquals(163, armor.getItem(0).tag().getInt("Damage"));
        assertEquals(8, armor.getItem(1).tag().getInt("Damage"));
        assertEquals(52, armor.getItem(1).netId());
        assertEquals(349, armor.getItem(3).identifier());
        assertEquals(42, update.get(Types.VAR_INT, 0));
        assertEquals((byte) (EquipmentSlot.HEAD.ordinal() | 0x80), update.get(Types.BYTE, 0));
        assertEquals((byte) EquipmentSlot.CHEST.ordinal(), update.get(Types.BYTE, 1));
    }

    @Test
    void serverDamageDoesNotCreateAnItemTagInAnEmptyArmorSlot() {
        final var armor = this.inventory.getArmorContainer();
        armor.setItem(1, armor(347, 52, 7));
        this.damage(0, 9, 1, 8);
        assertNull(armor.getItem(0).tag());
        assertEquals(8, armor.getItem(1).tag().getInt("Damage"));
    }

    @Test
    void clientManagedInventoryIgnoresServerManagedDamage() {
        when(this.game.isInventoryServerAuthoritative()).thenReturn(false);
        final var armor = this.inventory.getArmorContainer();
        armor.setItem(0, armor(346, 51, 162));
        assertTrue(this.damage(0, 163).isCancelled());
        assertEquals(162, armor.getItem(0).tag().getInt("Damage"));
    }

    @Test
    void rejectedArmorBatchDoesNotApplyAnEarlierSlot() {
        final var armor = this.inventory.getArmorContainer();
        armor.setItem(0, armor(346, 51, 162));
        try (var via = mockStatic(ViaBedrock.class)) {
            final var platform = mock(ViaBedrockPlatform.class);
            when(platform.getLogger()).thenReturn(mock(Logger.class));
            via.when(ViaBedrock::getPlatform).thenReturn(platform);
            assertTrue(this.damage(0, 163, 99, 2).isCancelled());
        }
        assertEquals(162, armor.getItem(0).tag().getInt("Damage"));
    }

    private PacketWrapper damage(final int... pairs) {
        final var input = Unpooled.buffer();
        try {
            BedrockTypes.UNSIGNED_VAR_INT.write(input, pairs.length / 2);
            for (int i = 0; i < pairs.length; i += 2) {
                BedrockTypes.VAR_INT.write(input, pairs[i]);
                BedrockTypes.SHORT_LE.write(input, (short) pairs[i + 1]);
            }
            final var packet = new PacketWrapperImpl(0, input, this.user);
            InventoryPackets.handlePlayerArmorDamage(packet);
            return packet;
        } finally {
            input.release();
        }
    }

    private static BedrockItem armor(final int id, final int netId, final int damage) {
        final BedrockItem item = new BedrockItem(id, (short) 0, (byte) 1);
        item.setNetId(netId);
        item.setTag(new CompoundTag());
        item.tag().putInt("Damage", damage);
        return item;
    }

}
