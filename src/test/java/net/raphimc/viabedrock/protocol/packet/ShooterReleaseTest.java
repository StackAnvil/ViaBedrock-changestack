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
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.InteractionHand;
import net.raphimc.viabedrock.protocol.model.PlayerAbilities;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.api.model.container.player.OffhandContainer;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.GameType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.HandSlot;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemReleaseActionType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemVersion;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.GameMode;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.ItemEntry;
import net.raphimc.viabedrock.protocol.model.ItemRegistry;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryTransactionData;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class ShooterReleaseTest {

    @Test
    void infinitySpendsInventoryTippedArrowsButKeepsTheOffhandStack() {
        final var inventory = mock(InventoryTracker.class);
        final var main = mock(InventoryContainer.class);
        final var offhand = mock(OffhandContainer.class);
        when(inventory.getInventoryContainer()).thenReturn(main);
        when(inventory.getOffhandContainer()).thenReturn(offhand);
        when(main.size()).thenReturn(2);
        final var tipped = new BedrockItem(301, (short) 22, (byte) 4);
        when(offhand.getItem(0)).thenReturn(tipped);
        when(main.getItem(1)).thenReturn(BedrockItem.empty());
        final var enchantment = new CompoundTag();
        enchantment.putShort("id", (short) 22);
        enchantment.putShort("lvl", (short) 1);
        final var bow = new BedrockItem(303);
        bow.setTag(new CompoundTag());
        bow.tag().put("ench", new ListTag<>(List.of(enchantment)));
        final var release = new InventoryTransactionData.ReleaseItemTransactionData(ItemReleaseActionType.Release,
                0, bow, Position3f.ZERO, HandSlot.Mainhand);
        final var registry = registry(false);
        final var free = ShooterRelease.predict(registry, inventory, release, GameMode.SURVIVAL);
        assertNull(free.offhandRemaining());
        assertEquals(1, free.transaction().actions().size());
        assertEquals(1, free.transaction().actions().getFirst().toItem().tag().getInt("Damage"));

        when(offhand.getItem(0)).thenReturn(new BedrockItem(301));
        when(main.getItem(1)).thenReturn(tipped);
        final var shot = ShooterRelease.predict(registry, inventory, release, GameMode.SURVIVAL);
        assertNull(shot.offhandRemaining());
        assertArrayEquals(new byte[]{1, 0}, shot.transaction().legacySlots().getFirst().slots());
        assertEquals(3, shot.transaction().actions().getFirst().toItem().amount());
    }

    @Test
    void shortBowDrawReleasesOnceAndSuccessfulDrawDebitsTheLastArrowBeforeBreakingTheBow() {
        final var player = mock(ClientPlayerEntity.class, CALLS_REAL_METHODS);
        final var user = mock(UserConnection.class);
        final var items = mock(ItemRewriter.class);
        doReturn(user).when(player).user();
        doReturn(GameMode.SURVIVAL).when(player).javaGameMode();
        when(user.get(ItemRewriter.class)).thenReturn(items);
        when(items.getItemRegistry()).thenReturn(new ItemRegistry(new ItemEntry[]{
            new ItemEntry("minecraft:arrow", 301, false, ItemVersion.None, new CompoundTag()),
            new ItemEntry("minecraft:bow", 302, false, ItemVersion.None, new CompoundTag())}));
        final var inventory = mock(InventoryTracker.class);
        final var main = mock(InventoryContainer.class);
        final var offhand = mock(OffhandContainer.class);
        when(inventory.getInventoryContainer()).thenReturn(main);
        when(inventory.getOffhandContainer()).thenReturn(offhand);
        when(offhand.getItem(0)).thenReturn(BedrockItem.empty());
        when(main.size()).thenReturn(9);
        final var bow = new BedrockItem(302);
        bow.setTag(new CompoundTag());
        bow.tag().putInt("Damage", 384);
        when(main.getSelectedHotbarItem()).thenReturn(bow);
        final var arrow = new BedrockItem(301, (short) 0, (byte) 1);
        when(main.getItem(1)).thenReturn(arrow);
        when(player.age()).thenReturn(10, 12);
        player.setItemUseHand(InteractionHand.MAIN_HAND);
        player.startBowDraw(0);
        assertNull(InteractionPackets.releaseItemUse(player, inventory).transaction().actions());
        assertNull(InteractionPackets.releaseItemUse(player, inventory));

        when(player.age()).thenReturn(20, 23);
        player.startBowDraw(0);
        final var shot = InteractionPackets.releaseItemUse(player, inventory).transaction();
        assertEquals(2, shot.actions().size());
        assertEquals(1, shot.actions().getFirst().slot());
        assertTrue(shot.actions().getFirst().toItem().isEmpty());
        assertEquals(0, shot.actions().getLast().slot());
        assertTrue(shot.actions().getLast().toItem().isEmpty());
        assertEquals(0, shot.legacyRequestId());
        verify(inventory, never()).nextLegacyRequestId();
        assertEquals(1, arrow.amount());
        assertEquals(384, bow.tag().getInt("Damage"));
    }

    @Test
    void chargeStoresOneArrowAndDebitsTheSourceBeforeTheWeaponWithoutChangingLiveStacks() {
        final InventoryTracker inventory = mock(InventoryTracker.class);
        final var main = mock(InventoryContainer.class);
        when(inventory.getInventoryContainer()).thenReturn(main);
        final var offhand = mock(OffhandContainer.class);
        when(inventory.getOffhandContainer()).thenReturn(offhand);
        when(offhand.getItem(0)).thenReturn(BedrockItem.empty());
        when(inventory.nextLegacyRequestId()).thenReturn(-10);
        when(main.getSelectedHotbarSlot()).thenReturn((byte) 0);
        when(main.size()).thenReturn(9);
        when(main.getItem(anyInt())).thenReturn(BedrockItem.empty());
        final var arrows = new BedrockItem(301, (short) 0, (byte) 4);
        arrows.setNetId(57);
        when(main.getItem(8)).thenReturn(arrows);
        final var weapon = new BedrockItem(302);
        final var release = new InventoryTransactionData.ReleaseItemTransactionData(ItemReleaseActionType.Release,
                0, weapon, Position3f.ZERO, HandSlot.Mainhand);

        final var prediction = ShooterRelease.predict(registry(true), inventory, release, GameMode.SURVIVAL).transaction();
        assertEquals(-10, prediction.legacyRequestId());
        assertArrayEquals(new byte[]{8, 0}, prediction.legacySlots().getFirst().slots());
        assertEquals(2, prediction.actions().size());
        final var debit = prediction.actions().getFirst();
        assertEquals(8, debit.slot());
        assertEquals(3, debit.toItem().amount());
        assertNull(debit.fromItem().netId());
        final var loaded = prediction.actions().getLast().toItem();
        final CompoundTag projectile = loaded.tag().getCompoundTag("chargedItem");
        assertEquals("minecraft:arrow", projectile.getString("Name"));
        assertEquals(1, projectile.getByte("Count"));
        assertEquals(4, arrows.amount());
        assertEquals(57, arrows.netId());
        assertNull(weapon.tag());

        when(offhand.getItem(0)).thenReturn(arrows);
        final var offhandRelease = ShooterRelease.predict(registry(true), inventory, release, GameMode.SURVIVAL);
        assertEquals(3, offhandRelease.offhandRemaining().amount());
        assertEquals(57, offhandRelease.offhandRemaining().netId());
        final var chargedOffhand = offhandRelease.transaction();
        assertEquals(ContainerEnumName.OffhandContainer, chargedOffhand.legacySlots().getFirst().container());
        assertArrayEquals(new byte[]{1}, chargedOffhand.legacySlots().getFirst().slots());
        assertArrayEquals(new byte[]{0}, chargedOffhand.legacySlots().getLast().slots());
        assertEquals(1, chargedOffhand.actions().size());
        assertEquals(0, chargedOffhand.actions().getFirst().slot());
        assertTrue(ShooterRelease.predict(registry(false), inventory, release, GameMode.SURVIVAL).transaction().actions().isEmpty());

        when(offhand.getItem(0)).thenReturn(BedrockItem.empty());
        arrows.setAmount(1);
        final var immediate = ShooterRelease.predict(registry(false), inventory, release, GameMode.SURVIVAL).transaction();
        assertTrue(immediate.legacySlots().isEmpty());
        assertEquals(0, immediate.legacyRequestId());
        assertArrayEquals(new byte[]{0}, ShooterRelease.predict(registry(true), inventory, release, GameMode.SURVIVAL).transaction().legacySlots().getFirst().slots());
        assertTrue(immediate.actions().getFirst().toItem().isEmpty());
        assertEquals(1, immediate.actions().size());
        when(main.getItem(8)).thenReturn(BedrockItem.empty());
        assertNull(ShooterRelease.predict(registry(false), inventory, release, GameMode.SURVIVAL));
    }

    @Test
    void creativeChargeUsesAvailableOrPermittedAmmunitionWithoutDebitingIt() {
        final var inventory = mock(InventoryTracker.class);
        final var main = mock(InventoryContainer.class);
        final var offhand = mock(OffhandContainer.class);
        when(inventory.getInventoryContainer()).thenReturn(main);
        when(inventory.getOffhandContainer()).thenReturn(offhand);
        when(offhand.getItem(0)).thenReturn(BedrockItem.empty());
        when(inventory.nextLegacyRequestId()).thenReturn(-10);
        final var release = new InventoryTransactionData.ReleaseItemTransactionData(ItemReleaseActionType.Release,
                0, new BedrockItem(302), Position3f.ZERO, HandSlot.Mainhand);

        final var free = ShooterRelease.predict(registry(true, true), inventory, release, GameMode.CREATIVE);
        final var projectile = free.transaction().actions().getFirst().toItem().tag().getCompoundTag("chargedItem");
        assertEquals("minecraft:arrow", projectile.getString("Name"));
        assertEquals(1, projectile.getByte("Count"));
        final var restricted = registry(true, false);
        final var empty = ShooterRelease.predict(restricted, inventory, release, GameMode.CREATIVE);
        final var placeholder = empty.transaction().actions().getFirst().toItem().tag().getCompoundTag("chargedItem");
        assertEquals("", placeholder.getString("Name"));
        assertEquals(0, placeholder.getByte("Count"));

        when(offhand.getItem(0)).thenReturn(new BedrockItem(301, (short) 0, (byte) 4));
        final var supplied = ShooterRelease.predict(restricted, inventory, release, GameMode.CREATIVE);
        assertEquals(1, supplied.transaction().actions().size());
        assertEquals(projectile, supplied.transaction().actions().getFirst().toItem().tag().getCompoundTag("chargedItem"));
        assertNull(supplied.offhandRemaining());
        assertNull(ShooterRelease.predict(registry(false), inventory, release, GameMode.CREATIVE));
    }

    @Test
    void firingStoredAmmunitionDoesNotLoadAnotherArrowOnRelease() {
        final UserConnection user = mock(UserConnection.class);
        final var items = mock(ItemRewriter.class);
        when(user.get(ItemRewriter.class)).thenReturn(items);
        when(items.getItemRegistry()).thenReturn(registry(true));
        when(user.get(GameSessionStorage.class)).thenReturn(mock(GameSessionStorage.class));
        when(user.getProtocolInfo()).thenReturn(mock(ProtocolInfo.class));
        final var player = new ClientPlayerEntity(user, 1, UUID.randomUUID(), new PlayerAbilities(1, (byte) 0, (byte) 0));
        player.setGameType(GameType.Survival);
        final var inventory = mock(InventoryTracker.class);
        final var main = mock(InventoryContainer.class);
        when(inventory.getInventoryContainer()).thenReturn(main);
        when(inventory.nextLegacyRequestId()).thenReturn(-8);
        final var offhand = mock(OffhandContainer.class);
        when(inventory.getOffhandContainer()).thenReturn(offhand);
        when(offhand.getItem(0)).thenReturn(new BedrockItem(301, (short) 0, (byte) 2));
        final var loaded = new BedrockItem(302);
        final var tag = new CompoundTag();
        final var projectile = new CompoundTag();
        projectile.putString("Name", "minecraft:arrow");
        projectile.putByte("Count", (byte) 1);
        tag.put("chargedItem", projectile);
        loaded.setTag(tag);

        final var shot = InteractionPackets.beginItemUse(player, inventory, InteractionHand.MAIN_HAND, 0, loaded, "test:shooter", true);
        final var spent = shot.actions().getFirst().toItem();
        assertNull(spent.tag().get("chargedItem"));
        when(main.getSelectedHotbarItem()).thenReturn(spent);
        final var release = InteractionPackets.releaseItemUse(player, inventory).transaction();
        assertNull(release.actions());
        assertEquals(0, release.legacyRequestId());

        InteractionPackets.beginItemUse(player, inventory, InteractionHand.MAIN_HAND, 0, spent, "test:shooter", true);
        final var next = InteractionPackets.releaseItemUse(player, inventory);
        assertEquals(1, next.offhandRemaining().amount());
        assertNotNull(next.transaction().actions().getFirst().toItem().tag().get("chargedItem"));
    }

    private static ItemRegistry registry(final boolean charge) {
        return registry(charge, false);
    }

    private static ItemRegistry registry(final boolean charge, final boolean creative) {
        final var item = new CompoundTag();
        item.putString("name", "minecraft:arrow");
        final var ammo = new CompoundTag();
        ammo.put("item", item);
        ammo.putBoolean("search_inventory", true);
        ammo.putBoolean("use_offhand", true);
        ammo.putBoolean("use_in_creative", creative);
        final var shooter = new CompoundTag();
        shooter.put("ammunition", new ListTag<>(List.of(ammo)));
        shooter.putBoolean("charge_on_draw", charge);
        final var components = new CompoundTag();
        components.put("minecraft:shooter", shooter);
        final var data = new CompoundTag();
        data.put("components", components);
        return new ItemRegistry(new ItemEntry[]{
            new ItemEntry("minecraft:arrow", 301, false, ItemVersion.None, new CompoundTag()),
            new ItemEntry("minecraft:bow", 303, false, ItemVersion.None, new CompoundTag()),
            new ItemEntry("test:shooter", 302, true, ItemVersion.DataDriven, data)});
    }

}
