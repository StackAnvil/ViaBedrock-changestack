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
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.GameType;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.EquipmentSlot;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.ItemArmorData;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.logging.Logger;
import java.util.random.RandomGenerator;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class PlayerArmorDamageTest {

    private final UserConnection user = mock(UserConnection.class);
    private final InventoryTracker inventory = new InventoryTracker(this.user);
    private final ClientPlayerEntity player = mock(ClientPlayerEntity.class);
    private final RandomGenerator random = mock(RandomGenerator.class);
    private final GameSessionStorage game = mock(GameSessionStorage.class);

    @BeforeEach
    void start() throws ClassNotFoundException {
        Class.forName(StructuredDataKey.class.getName());
        when(this.user.get(InventoryTracker.class)).thenReturn(this.inventory);
        when(this.user.get(GameSessionStorage.class)).thenReturn(this.game);
        when(this.game.isInventoryServerAuthoritative()).thenReturn(true);
        final var entities = mock(EntityTracker.class);
        when(this.user.get(EntityTracker.class)).thenReturn(entities);
        when(entities.getClientPlayer()).thenReturn(this.player);
        when(this.player.javaId()).thenReturn(42);
        when(this.player.gameType()).thenReturn(GameType.Survival);
        final var items = mock(ItemRewriter.class);
        when(this.user.get(ItemRewriter.class)).thenReturn(items);
        when(items.armorData(any())).thenAnswer(call -> ItemArmorData.vanilla(switch (call.<BedrockItem>getArgument(0).identifier()) {
            case 346 -> "minecraft:iron_helmet";
            case 347 -> "minecraft:iron_chestplate";
            case 348 -> "minecraft:iron_leggings";
            case 349 -> "minecraft:iron_boots";
            case 625 -> "minecraft:netherite_helmet";
            default -> "minecraft:elytra";
        }));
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
    void oversizedArmorUpdateCannotOverwriteTheLastCompleteSet() {
        final var armor = this.inventory.getArmorContainer();
        armor.setItem(0, armor(346, 51, 160));
        assertFalse(this.damage(0, 161, 1, 0, 2, 0, 3, 0, 4, 0).isCancelled());
        assertEquals(161, armor.getItem(0).tag().getInt("Damage"));
        assertTrue(this.damage(0, 162, 1, 0, 2, 0, 3, 0, 4, 0, 0, 163).isCancelled());
        assertEquals(161, armor.getItem(0).tag().getInt("Damage"));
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

    @Test
    void clientManagedHitsWearEveryPieceAndBreakOnlyBeyondTheBedrockLimit() {
        when(this.game.isInventoryServerAuthoritative()).thenReturn(false);
        final var armor = this.inventory.getArmorContainer();
        armor.setItem(0, armor(346, 51, 164));
        armor.setItem(1, armor(347, 52, 7));

        // Contact reports only the head in its bitset. Native 2259 still wears the chestplate.
        final PacketWrapper hit = this.hurt(1, 1, 1);
        assertFalse(hit.isCancelled());
        assertEquals(165, armor.getItem(0).tag().getInt("Damage"));
        assertEquals(8, armor.getItem(1).tag().getInt("Damage"));
        assertEquals((byte) (EquipmentSlot.HEAD.ordinal() | 0x80), hit.get(Types.BYTE, 0));
        assertEquals((byte) EquipmentSlot.CHEST.ordinal(), hit.get(Types.BYTE, 1));

        this.hurt(2, 8, 0);
        assertTrue(armor.getItem(0).isEmpty());
        assertEquals(10, armor.getItem(1).tag().getInt("Damage"));
        assertEquals(52, armor.getItem(1).netId());
    }

    @Test
    void fireResistantArmorAndGlidersSkipLavaWear() {
        when(this.game.isInventoryServerAuthoritative()).thenReturn(false);
        final var armor = this.inventory.getArmorContainer();
        armor.setItem(0, armor(625, 51, 4));
        armor.setItem(1, armor(574, 52, 2));
        final var leggings = armor(348, 53, 10);
        leggings.tag().putByte("Unbreakable", (byte) 1);
        armor.setItem(2, leggings);
        armor.setItem(3, armor(349, 54, 7));

        final PacketWrapper hit = this.hurt(8, 12, 31);
        assertEquals((byte) EquipmentSlot.FEET.ordinal(), hit.get(Types.BYTE, 0));
        assertEquals(4, armor.getItem(0).tag().getInt("Damage"));
        assertEquals(2, armor.getItem(1).tag().getInt("Damage"));
        assertEquals(10, armor.getItem(2).tag().getInt("Damage"));
        assertEquals(10, armor.getItem(3).tag().getInt("Damage"));
    }

    @Test
    void serverManagedGearAndDamageThatBypassesArmorDoNotWearTwice() {
        final var armor = this.inventory.getArmorContainer();
        armor.setItem(0, armor(346, 51, 44));
        assertTrue(this.hurt(2, 8, 31).isCancelled());
        when(this.game.isInventoryServerAuthoritative()).thenReturn(false);
        assertTrue(this.hurt(5, 12, 31).isCancelled()); // Fall
        assertTrue(this.hurt(7, 12, 31).isCancelled()); // FireTick
        assertTrue(this.hurt(9, 12, 31).isCancelled()); // Drowning
        when(this.player.gameType()).thenReturn(GameType.Creative);
        assertTrue(this.hurt(2, 8, 31).isCancelled());
        assertEquals(44, armor.getItem(0).tag().getInt("Damage"));
    }

    @Test
    void unbreakingRollAppliesOnceToTheWholeHitForEachPiece() {
        when(this.game.isInventoryServerAuthoritative()).thenReturn(false);
        final var armor = this.inventory.getArmorContainer();
        for (int slot = 0; slot < 2; slot++) {
            final BedrockItem item = armor(346 + slot, 51 + slot, 1);
            final var enchants = new ListTag<>(CompoundTag.class);
            final var enchant = new CompoundTag();
            enchant.putShort("id", (short) 17);
            enchant.putShort("lvl", (short) 3);
            enchants.add(enchant);
            item.tag().put("ench", enchants);
            armor.setItem(slot, item);
        }
        when(this.random.nextInt(100)).thenReturn(69, 70);
        this.hurt(2, 12, 31);
        assertEquals(4, armor.getItem(0).tag().getInt("Damage"));
        assertEquals(1, armor.getItem(1).tag().getInt("Damage"));
    }

    private PacketWrapper hurt(final int cause, final int amount, final long mask) {
        final var input = Unpooled.buffer();
        try {
            BedrockTypes.VAR_INT.write(input, cause);
            BedrockTypes.VAR_INT.write(input, amount);
            BedrockTypes.UNSIGNED_VAR_LONG.write(input, mask);
            final var packet = new PacketWrapperImpl(0, input, this.user);
            InventoryPackets.handleHurtArmor(packet, this.random);
            return packet;
        } finally {
            input.release();
        }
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
