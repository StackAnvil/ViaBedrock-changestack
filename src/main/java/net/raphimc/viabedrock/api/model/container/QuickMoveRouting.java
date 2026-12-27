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

import net.raphimc.viabedrock.api.model.container.Container.QuickMoveRange;
import net.raphimc.viabedrock.api.model.container.Container.SlotRef;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.CraftingDataTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class QuickMoveRouting {

    private static final Set<String> FURNACE_FUEL_ITEMS = Set.of(
            "minecraft:coal_block", "minecraft:blaze_rod", "minecraft:lava_bucket",
            "minecraft:dried_kelp_block", "minecraft:stick", "minecraft:bamboo",
            "minecraft:scaffolding", "minecraft:bamboo_mosaic");
    private static final Set<String> FURNACE_FUEL_TAGS = Set.of(
            "minecraft:coals", "minecraft:planks", "minecraft:wooden_slabs",
            "minecraft:wooden_tier", "minecraft:boats");

    private QuickMoveRouting() {
    }

    static List<QuickMoveRange> ranges(final Container menu, final short javaSlot, final SlotRef source) {
        final InventoryTracker inventoryTracker = menu.user.get(InventoryTracker.class);
        final InventoryContainer inventory = inventoryTracker.getInventoryContainer();
        if (menu instanceof InventoryContainer) {
            final List<QuickMoveRange> ranges = new ArrayList<>();
            if (javaSlot >= 9 && javaSlot < 45) {
                ranges.add(new QuickMoveRange(inventoryTracker.getArmorContainer(), 5, 9));
                ranges.add(new QuickMoveRange(inventoryTracker.getOffhandContainer(), 45, 46));
            }

            if (javaSlot >= 9 && javaSlot < 36) {
                ranges.add(new QuickMoveRange(inventory, 36, 45));
            } else if (javaSlot >= 36 && javaSlot < 45) {
                ranges.add(new QuickMoveRange(inventory, 9, 36));
            } else {
                ranges.add(new QuickMoveRange(inventory, 9, 45));
            }
            return ranges;
        }

        if (source.container() != inventory
                && source.container() != inventoryTracker.getArmorContainer()
                && source.container() != inventoryTracker.getOffhandContainer()) {
            return List.of(new QuickMoveRange(inventory, 0, inventory.size()));
        }

        return switch (menu.type) {
            case FURNACE, BLAST_FURNACE, SMOKER -> {
                final BedrockItem item = source.container().getItem(source.bedrockSlot());
                final String identifier = menu.user.get(ItemRewriter.class)
                        .itemIdentifier(item);
                final Set<String> tags = BedrockProtocol.MAPPINGS.getBedrockItemTags()
                        .getOrDefault(identifier, Set.of());
                if (isKnownFurnaceFuel(identifier, tags)) {
                    yield List.of(new QuickMoveRange(menu, 1, 2));
                }
                yield List.of(new QuickMoveRange(menu, 0, 1),
                        new QuickMoveRange(menu, 1, 2));
            }
            case BREWING_STAND -> {
                final BedrockItem item = source.container().getItem(source.bedrockSlot());
                final String identifier = menu.user.get(ItemRewriter.class).itemIdentifier(item);
                yield switch (identifier) {
                    case "minecraft:potion", "minecraft:splash_potion", "minecraft:lingering_potion" ->
                        List.of(new QuickMoveRange(menu, 0, 3));
                    case "minecraft:blaze_powder" -> List.of(new QuickMoveRange(menu, 4, 5));
                    case null, default -> menu.user.get(CraftingDataTracker.class).isBrewingReagent(item)
                            ? List.of(new QuickMoveRange(menu, 3, 4))
                            : oppositeInventoryRange(inventory, source);
                };
            }
            case BEACON, ENCHANTMENT -> {
                final BedrockItem item = source.container().getItem(source.bedrockSlot());
                // Try one destination at a time. A partial lapis merge leaves the remainder in the inventory.
                if (menu.type == ContainerType.ENCHANTMENT && accepts(menu, 1, item)) {
                    yield List.of(new QuickMoveRange(menu, 1, 2));
                }
                yield accepts(menu, 0, item) ? List.of(new QuickMoveRange(menu, 0, 1))
                        : oppositeInventoryRange(inventory, source);
            }
            case ANVIL -> List.of(new QuickMoveRange(menu, 0, 2));
            case SMITHING_TABLE -> List.of(new QuickMoveRange(menu, 0, 3));
            case STONECUTTER -> List.of(new QuickMoveRange(menu, 0, 1));
            case LOOM -> List.of(new QuickMoveRange(menu, 0, 3));
            case CARTOGRAPHY -> List.of(new QuickMoveRange(menu, 0, 2));
            case WORKBENCH -> oppositeInventoryRange(inventory, source);
            case GRINDSTONE -> List.of(new QuickMoveRange(menu, 0, 2));
            case CRAFTER -> List.of(new QuickMoveRange(menu, 0, 9));
            default -> List.of(new QuickMoveRange(menu, 0, menu.javaSize()));
        };
    }

    private static boolean accepts(final Container menu, final int javaSlot, final BedrockItem item) {
        final int slot = menu.bedrockSlot(javaSlot);
        if (!menu.canPlaceItem(slot, item, 1)) {
            return false;
        }
        final BedrockItem current = menu.getItem(slot);
        return current.isEmpty() || current.amount() < menu.maxStackSize(slot, item)
                && menu.user.get(ItemRewriter.class).canMerge(item, current);
    }

    private static List<QuickMoveRange> oppositeInventoryRange(final InventoryContainer inventory, final SlotRef source) {
        return source.bedrockSlot() < 9
                ? List.of(new QuickMoveRange(inventory, 9, inventory.size()))
                : List.of(new QuickMoveRange(inventory, 0, 9));
    }

    static List<Destination> destinations(final List<QuickMoveRange> ranges) {
        final List<Destination> destinations = new ArrayList<>();
        Destination current = null;
        for (final QuickMoveRange range : ranges) {
            for (int javaSlot = range.startJavaSlot(); javaSlot < range.endJavaSlot(); javaSlot++) {
                final Container container = range.container();
                final int slot = container.bedrockSlot(javaSlot);
                if (container.itemIndex(slot) < 0 || container.itemIndex(slot) >= container.size()) {
                    continue;
                }
                final FullContainerName name = container.getFullContainerName(slot);
                if (current == null || current.container() != container || !current.name().equals(name)) {
                    current = new Destination(container, name, new ArrayList<>());
                    destinations.add(current);
                }
                current.slots().add(slot);
            }
        }
        return destinations;
    }

    private static boolean isKnownFurnaceFuel(final String identifier, final Set<String> tags) {
        return FURNACE_FUEL_ITEMS.contains(identifier)
                || tags.stream().anyMatch(FURNACE_FUEL_TAGS::contains);
    }

    record Destination(Container container, FullContainerName name, List<Integer> slots) { }

}
