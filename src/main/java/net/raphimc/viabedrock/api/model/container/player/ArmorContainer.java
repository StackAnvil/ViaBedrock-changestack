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
package net.raphimc.viabedrock.api.model.container.player;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerID;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.Enchant_Type;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.GameType;
import net.raphimc.viabedrock.protocol.data.generated.java.Attributes;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.model.ItemArmorData;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.rewriter.GameTypeRewriter;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;

import java.util.Arrays;

public class ArmorContainer extends InventorySubContainer {

    private ItemArmorData.Totals lastSent;
    private int lastEfficiency;
    private boolean lastAquaAffinity;
    private boolean replacingItems;

    public ArmorContainer(final UserConnection user) {
        super(user, (byte) ContainerID.CONTAINER_ID_ARMOR.getValue(), ContainerType.ARMOR, 4);
    }

    @Override
    public boolean setItem(final int slot, final BedrockItem item) {
        final boolean changed = super.setItem(slot, item);
        if (changed && !this.replacingItems) {
            this.updateAttributes(false);
        }
        return changed;
    }

    @Override
    public boolean setItems(final BedrockItem[] items) {
        final boolean changed;
        this.replacingItems = true;
        try {
            changed = super.setItems(items);
        } finally {
            this.replacingItems = false;
        }
        if (changed) {
            this.updateAttributes(false);
        }
        return changed;
    }

    @Override
    public void clearItems() {
        super.clearItems();
        this.updateAttributes(false);
    }

    public void sendAttributes() {
        this.updateAttributes(true);
    }

    void updateAttributes(final boolean force) {
        final EntityTracker entities = this.user.get(EntityTracker.class);
        final ItemRewriter rewriter = this.user.get(ItemRewriter.class);
        if (entities == null || entities.getClientPlayer() == null || rewriter == null
                || this.user.getProtocolInfo() == null || this.user.getProtocolInfo().getServerState() != State.PLAY) {
            return;
        }
        final ItemArmorData.Totals totals = ItemArmorData.total(Arrays.stream(this.items).map(rewriter::armorData).toArray(ItemArmorData[]::new));
        final InventoryTracker inventory = this.user.get(InventoryTracker.class);
        final BedrockItem held = inventory.getInventoryContainer().getSelectedHotbarItem();
        final int efficiency = Math.max(0, held.enchantmentLevel(Enchant_Type.Efficiency));
        final boolean aquaAffinity = this.getItem(0).enchantmentLevel(Enchant_Type.AquaAffinity) > 0;
        if (!force && totals.equals(this.lastSent) && efficiency == this.lastEfficiency && aquaAffinity == this.lastAquaAffinity) {
            return;
        }
        final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_4.UPDATE_ATTRIBUTES, this.user);
        packet.write(Types.VAR_INT, entities.getClientPlayer().javaId());
        packet.write(Types.VAR_INT, 4);
        packet.write(Types.VAR_INT, BedrockProtocol.MAPPINGS.getJavaEntityAttributes().get(Attributes.ARMOR));
        packet.write(Types.DOUBLE, totals.protection());
        packet.write(Types.VAR_INT, 0);
        packet.write(Types.VAR_INT, BedrockProtocol.MAPPINGS.getJavaEntityAttributes().get(Attributes.ARMOR_TOUGHNESS));
        packet.write(Types.DOUBLE, totals.toughness());
        packet.write(Types.VAR_INT, 0);
        packet.write(Types.VAR_INT, BedrockProtocol.MAPPINGS.getJavaEntityAttributes().get(Attributes.MINING_EFFICIENCY));
        packet.write(Types.DOUBLE, efficiency > 0 ? (double) efficiency * efficiency + 1D : 0D);
        packet.write(Types.VAR_INT, 0);
        packet.write(Types.VAR_INT, BedrockProtocol.MAPPINGS.getJavaEntityAttributes().get(Attributes.SUBMERGED_MINING_SPEED));
        packet.write(Types.DOUBLE, aquaAffinity ? 1D : 0.2D);
        packet.write(Types.VAR_INT, 0);
        packet.send(BedrockProtocol.class);
        this.lastEfficiency = efficiency;
        this.lastAquaAffinity = aquaAffinity;
        this.lastSent = totals;
    }

    @Override
    public FullContainerName getFullContainerName(final int slot) {
        return new FullContainerName(ContainerEnumName.ArmorContainer, null);
    }

    @Override
    protected int maxStackSize(final int slot, final BedrockItem item) {
        return 1;
    }

    @Override
    public boolean canPlaceItem(final int slot, final BedrockItem item, final int amount) {
        if (!super.canPlaceItem(slot, item, amount)) {
            return false;
        }
        if (item.isEmpty()) {
            return !this.getItem(slot).isEmpty() || amount <= 1;
        }
        final Integer armorSlot = this.user.get(ItemRewriter.class).getItemRegistry().armorSlot(item);
        return amount == 1 && armorSlot != null && armorSlot == slot;
    }

    @Override
    public boolean canTakeItem(final int slot, final int amount) {
        if (!super.canTakeItem(slot, amount) || this.getItem(slot).itemLockMode() == 1) {
            return false;
        }
        final EntityTracker entities = this.user.get(EntityTracker.class);
        final var player = entities != null ? entities.getClientPlayer() : null;
        final GameType mode = player != null ? player.gameType() : GameType.Undefined;
        // Native armor inherits Default, but not Undefined, from the level mode.
        return GameTypeRewriter.isCreativeMode(mode, mode == GameType.Default
                ? this.user.get(GameSessionStorage.class).getLevelGameType() : GameType.Undefined)
                || this.getItem(slot).enchantmentLevel(Enchant_Type.CurseOfBinding) <= 0;
    }

    @Override
    public int bedrockSlot(final int javaSlot) {
        return javaSlot - 5;
    }

    @Override
    public int javaSlot(final int slot) {
        return 5 + slot;
    }

}
