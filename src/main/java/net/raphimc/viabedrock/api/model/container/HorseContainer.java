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
package net.raphimc.viabedrock.api.model.container;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.libs.mcstructs.text.components.TranslationComponent;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class HorseContainer extends Container {

    private final long entityUniqueId;
    private final int javaEntityId;
    private final List<EquipmentSlot> equipment;
    private final int storageColumns;
    private final Map<Integer, List<EquipmentItem>> acceptedItems = new HashMap<>();

    private HorseContainer(final UserConnection user, final byte containerId, final Entity entity,
                           final List<EquipmentSlot> equipment, final int storageColumns, final int nativeSize) {
        super(user, containerId, ContainerType.HORSE,
                new TranslationComponent("container.horse"), null, nativeSize);
        this.entityUniqueId = entity.uniqueId();
        this.javaEntityId = entity.javaId();
        this.equipment = equipment;
        this.storageColumns = storageColumns;
    }

    public static HorseContainer create(final UserConnection user, final byte containerId, final Entity entity) {
        if (entity == null || entity.type() == null) {
            return null;
        }
        final List<EquipmentSlot> equipment;
        final int storageColumns;
        final int defaultSize;
        switch (entity.type()) {
            case "minecraft:horse", "minecraft:zombie_horse" -> {
                equipment = List.of(EquipmentSlot.SADDLE, EquipmentSlot.HORSE_ARMOR);
                storageColumns = 0;
                defaultSize = 2;
            }
            case "minecraft:camel", "minecraft:camel_husk" -> {
                equipment = List.of(EquipmentSlot.SADDLE);
                storageColumns = 0;
                defaultSize = 5;
            }
            case "minecraft:nautilus", "minecraft:zombie_nautilus" -> {
                equipment = List.of(EquipmentSlot.SADDLE, EquipmentSlot.NAUTILUS_ARMOR);
                storageColumns = 0;
                defaultSize = 5;
            }
            case "minecraft:donkey", "minecraft:mule" -> {
                equipment = List.of(EquipmentSlot.SADDLE);
                storageColumns = entity.entityFlags().contains(ActorFlags.CHESTED) ? 5 : 0;
                defaultSize = 16;
            }
            case "minecraft:llama", "minecraft:trader_llama" -> {
                equipment = List.of(EquipmentSlot.CARPET);
                if (entity.entityFlags().contains(ActorFlags.CHESTED)) {
                    final var strength = entity.entityData().get(ActorDataIds.STRENGTH);
                    if (strength == null || !(strength.value() instanceof Number value) || value.intValue() < 1 || value.intValue() > 5) {
                        return null;
                    }
                    storageColumns = value.intValue();
                } else {
                    storageColumns = 0;
                }
                defaultSize = 16;
            }
            default -> {
                return null;
            }
        }
        final var sizeData = entity.entityData().get(ActorDataIds.CONTAINER_SIZE);
        final int nativeSize = sizeData != null && sizeData.value() instanceof Number size
                && size.intValue() > 0 ? size.intValue() : defaultSize;
        if (nativeSize < equipment.size() + storageColumns * 3 || nativeSize > defaultSize) {
            return null;
        }
        return new HorseContainer(user, containerId, entity, equipment, storageColumns, nativeSize);
    }

    @Override
    public boolean setItems(final BedrockItem[] items) {
        if (items.length == this.equipment.size() + this.storageColumns * 3 && items.length != this.size()) {
            final BedrockItem[] complete = BedrockItem.emptyArray(this.size());
            System.arraycopy(items, 0, complete, 0, items.length);
            return super.setItems(complete);
        }
        return super.setItems(items);
    }

    public void updateEquipment(final CompoundTag tag) {
        final ListTag<CompoundTag> slots = tag.getListTag("slots", CompoundTag.class);
        if (slots == null) {
            return;
        }
        this.acceptedItems.clear();
        for (final CompoundTag slot : slots) {
            // A llama has only the body slot. UpdateEquip numbers it 1, but its stack is first in the inventory.
            final int slotNumber = this.bedrockSlot(slot.getInt("slotNumber", -1));
            if (slotNumber < 0 || slotNumber >= this.equipment.size()) {
                continue;
            }
            final List<EquipmentItem> accepted = new ArrayList<>();
            final ListTag<CompoundTag> entries = slot.getListTag("acceptedItems", CompoundTag.class);
            if (entries != null) {
                for (final CompoundTag entry : entries) {
                    final CompoundTag item = entry.getCompoundTag("slotItem");
                    if (item != null && item.getString("Name") != null) {
                        accepted.add(new EquipmentItem(item.getString("Name"), item.getShort("Aux", Short.MAX_VALUE)));
                    }
                }
            }
            this.acceptedItems.put(slotNumber, List.copyOf(accepted));
        }
    }

    public boolean matches(final byte containerId, final long entityUniqueId) {
        return this.containerId == containerId && this.entityUniqueId == entityUniqueId;
    }

    public void writeJavaOpen(final PacketWrapper wrapper) {
        wrapper.setPacketType(ClientboundPackets26_4.MOUNT_SCREEN_OPEN);
        wrapper.write(Types.VAR_INT, Byte.toUnsignedInt(this.containerId));
        wrapper.write(Types.VAR_INT, this.storageColumns);
        wrapper.write(Types.INT, this.javaEntityId);
    }

    @Override
    public int javaSize() {
        return 2 + this.storageColumns * 3;
    }

    @Override
    public int javaSlot(final int slot) {
        if (slot < 0 || slot >= this.size()) {
            return -1;
        }
        if (slot < this.equipment.size()) {
            return this.equipment.get(slot).index;
        }
        return slot < this.equipment.size() + this.storageColumns * 3
                ? 2 + slot - this.equipment.size() : -1;
    }

    @Override
    public int bedrockSlot(final int javaSlot) {
        if (javaSlot < 0 || javaSlot >= this.javaSize()) {
            return -1;
        }
        if (javaSlot < 2) {
            for (int slot = 0; slot < this.equipment.size(); slot++) {
                if (this.equipment.get(slot).index == javaSlot) {
                    return slot;
                }
            }
            return -1;
        }
        return this.equipment.size() + javaSlot - 2;
    }

    @Override
    protected BedrockItem[] itemsInJavaOrder(final BedrockItem[] items) {
        final BedrockItem[] mapped = BedrockItem.emptyArray(this.javaSize());
        for (int slot = 0; slot < items.length; slot++) {
            final int javaSlot = this.javaSlot(slot);
            if (javaSlot >= 0) {
                mapped[javaSlot] = items[slot];
            }
        }
        return mapped;
    }

    @Override
    public FullContainerName getFullContainerName(final int slot) {
        if (slot < 0 || slot >= this.size()) {
            throw new IllegalArgumentException("Invalid mount inventory slot: " + slot);
        }
        return new FullContainerName(slot < this.equipment.size()
                ? ContainerEnumName.HorseEquipContainer : ContainerEnumName.LevelEntityContainer, null);
    }

    @Override
    protected int maxStackSize(final int slot, final BedrockItem item) {
        return slot < this.equipment.size() ? 1 : super.maxStackSize(slot, item);
    }

    @Override
    public boolean canPlaceItem(final int slot, final BedrockItem item, final int amount) {
        if (amount < 0 || amount > item.amount() || this.javaSlot(slot) < 0) {
            return false;
        }
        if (item.isEmpty() || slot >= this.equipment.size()) {
            return true;
        }
        if (amount > 1) {
            return false;
        }
        final ItemRewriter items = this.user.get(ItemRewriter.class);
        final String identifier = items.itemIdentifier(item);
        if (identifier == null) {
            return false;
        }
        final List<EquipmentItem> accepted = this.acceptedItems.get(slot);
        if (accepted != null) {
            // UpdateEquip can name the old horse armor items or the shared carpet alias.
            return accepted.stream().anyMatch(candidate -> candidate.identifier().equals(identifier)
                    ? candidate.aux() == Short.MAX_VALUE || candidate.aux() == item.data()
                    : items.matchesRecipeItem(candidate.identifier(), candidate.aux(), item));
        }
        // A ContainerOpen may precede UpdateEquip. Vanilla rules remain safe until it arrives.
        return switch (this.equipment.get(slot)) {
            case SADDLE -> identifier.equals("minecraft:saddle");
            case HORSE_ARMOR -> identifier.startsWith("minecraft:horsearmor")
                    || identifier.startsWith("minecraft:") && identifier.endsWith("_horse_armor");
            case NAUTILUS_ARMOR -> identifier.startsWith("minecraft:") && identifier.endsWith("_nautilus_armor");
            case CARPET -> items.matchesRecipeItem("minecraft:carpet", Short.MAX_VALUE, item);
        };
    }

    @Override
    protected List<QuickMoveRange> quickMoveRanges(final short javaSlot, final SlotRef source) {
        final var inventory = this.user.get(InventoryTracker.class).getInventoryContainer();
        if (source.container() != inventory) {
            return super.quickMoveRanges(javaSlot, source);
        }
        final List<QuickMoveRange> ranges = new ArrayList<>();
        final BedrockItem item = source.container().getItem(source.bedrockSlot());
        for (int slot = 0; slot < this.equipment.size(); slot++) {
            if (this.getItem(slot).isEmpty() && this.canPlaceItem(slot, item, Math.min(item.amount(), this.maxStackSize(slot, item)))) {
                final int target = this.javaSlot(slot);
                ranges.add(new QuickMoveRange(this, target, target + 1));
                break;
            }
        }
        if (this.storageColumns > 0) {
            ranges.add(new QuickMoveRange(this, 2, this.javaSize()));
        } else if (ranges.isEmpty()) {
            // An unchested mount still allows moving between the player's main inventory and hotbar.
            ranges.add(new QuickMoveRange(inventory, javaSlot < this.javaSize() + 27 ? 36 : 9,
                    javaSlot < this.javaSize() + 27 ? 45 : 36));
        }
        return ranges;
    }

    private enum EquipmentSlot {
        SADDLE(0), HORSE_ARMOR(1), NAUTILUS_ARMOR(1), CARPET(1);

        private final int index;

        EquipmentSlot(final int index) {
            this.index = index;
        }
    }

    private record EquipmentItem(String identifier, short aux) { }

}
