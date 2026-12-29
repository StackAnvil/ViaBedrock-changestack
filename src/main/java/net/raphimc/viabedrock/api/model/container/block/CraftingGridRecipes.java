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
package net.raphimc.viabedrock.api.model.container.block;

import com.viaversion.nbt.tag.ByteTag;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.NumberTag;
import com.viaversion.nbt.tag.StringTag;
import net.raphimc.viabedrock.api.model.NativeItemNames;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.Enchant_Type;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.CraftingDataStorage;
import net.raphimc.viabedrock.protocol.storage.CraftingDataTracker.RecipeMatch;
import net.raphimc.viabedrock.protocol.storage.MapTracker;

import java.util.List;

/** Resolve registered recipes whose outputs depend on the items in the grid. */
public final class CraftingGridRecipes {

    private CraftingGridRecipes() {
    }

    public static RecipeMatch match(final CraftingDataStorage data, final BedrockItem[] inputs, final ItemRewriter items, final MapTracker maps) {
        if (!"crafting_table".equals(data.recipe().getRecipeTag())) {
            return null;
        }
        return switch (data.recipe().getUniqueId()) {
            case "ShieldRecipe" -> decorateShield(data, inputs, items);
            case "BannerDuplicateRecipe" -> duplicateBanner(data, inputs, items);
            case "DecoratedPotRecipe" -> decoratedPot(data, inputs, items);
            case "RepairItemRecipe" -> repair(data, inputs, items);
            case "MapCloningRecipe", "BookCloningRecipe" -> cloneItems(data, inputs, items);
            case "MapExtendingRecipe" -> extendMap(data, inputs, items, maps);
            case "MapUpgradingRecipe" -> upgradeMap(data, inputs, items);
            default -> null;
        };
    }

    private static RecipeMatch decorateShield(final CraftingDataStorage data, final BedrockItem[] inputs, final ItemRewriter items) {
        final int[] amounts = new int[inputs.length];
        BedrockItem shield = null;
        BedrockItem banner = null;
        for (int i = 0; i < inputs.length; i++) {
            final var item = inputs[i];
            if (item.isEmpty()) {
                continue;
            }
            final var name = items.itemIdentifier(item);
            if ("minecraft:shield".equals(name) && shield == null && (item.tag() == null || !item.tag().contains("Base"))) {
                shield = item;
            } else if ("minecraft:banner".equals(name) && banner == null) {
                banner = item;
            } else {
                return null;
            }
            amounts[i] = 1;
        }
        if (shield == null || banner == null) {
            return null;
        }
        final var result = shield.copy();
        result.setNetId(null);
        result.setAmount(1);
        final var tag = result.tag() == null ? new CompoundTag() : result.tag();
        if (banner.tag() != null) {
            if (banner.tag().get("Patterns") instanceof ListTag<?> patterns && patterns.size() > 6) {
                return null;
            }
            if (banner.tag().getInt("Type", 0) == 1) {
                final var pattern = new CompoundTag();
                pattern.putString("Pattern", "ill");
                pattern.putInt("Color", 15);
                tag.put("Patterns", new ListTag<>(List.of(pattern)));
            } else {
                for (final var entry : banner.tag()) {
                    tag.put(entry.getKey(), entry.getValue().copy());
                }
            }
        }
        tag.putInt("Base", banner.data());
        result.setTag(tag);
        return new RecipeMatch(data, amounts, List.of(result));
    }

    private static RecipeMatch duplicateBanner(final CraftingDataStorage data, final BedrockItem[] inputs, final ItemRewriter items) {
        final int[] amounts = new int[inputs.length];
        BedrockItem patterned = null;
        Integer base = null;
        int count = 0;
        for (int i = 0; i < inputs.length; i++) {
            final var item = inputs[i];
            if (item.isEmpty()) {
                continue;
            }
            if (++count > 2 || !"minecraft:banner".equals(items.itemIdentifier(item))) {
                return null;
            }
            final var tag = item.tag();
            if (tag != null && tag.getInt("Type", 0) != 0) {
                return null;
            }
            final int color = tag == null ? item.data() & 15 : tag.getInt("Base", item.data() & 15);
            if (base != null && base != color) {
                return null;
            }
            base = color;
            if (tag != null && tag.get("Patterns") instanceof ListTag<?> patterns && !patterns.isEmpty()) {
                if (patterned != null) {
                    return null;
                }
                patterned = item;
            }
            amounts[i] = 1;
        }
        if (count != 2 || patterned == null) {
            return null;
        }
        final var result = patterned.copy();
        result.setNetId(null);
        result.setAmount(2);
        return new RecipeMatch(data, amounts, List.of(result));
    }

    private static RecipeMatch decoratedPot(final CraftingDataStorage data, final BedrockItem[] inputs, final ItemRewriter items) {
        if (inputs.length != 9) {
            return null;
        }
        final var sherds = new ListTag<>(StringTag.class);
        boolean decorated = false;
        final int[] amounts = new int[9];
        for (int i = 0; i < inputs.length; i++) {
            if (i % 2 == 0) {
                if (!inputs[i].isEmpty()) {
                    return null;
                }
                continue;
            }
            if (!items.matchesRecipeTag("minecraft:decorated_pot_sherds", inputs[i])) {
                return null;
            }
            final String name = items.itemIdentifier(inputs[i]);
            if (name == null) {
                return null;
            }
            sherds.add(new StringTag(name));
            decorated |= !"minecraft:brick".equals(name);
            amounts[i] = 1;
        }
        final var result = items.createNamedItem("minecraft:decorated_pot", 0, 1);
        if (result.isEmpty()) {
            return null;
        }
        final var tag = new CompoundTag();
        if (decorated) {
            tag.put("sherds", sherds);
        }
        result.setTag(tag);
        return new RecipeMatch(data, amounts, List.of(result));
    }

    private static RecipeMatch cloneItems(final CraftingDataStorage data, final BedrockItem[] inputs, final ItemRewriter items) {
        final boolean book = "BookCloningRecipe".equals(data.recipe().getUniqueId());
        final String source = book ? "minecraft:written_book" : "minecraft:filled_map";
        final String blank = book ? "minecraft:writable_book" : "minecraft:empty_map";
        BedrockItem filled = null;
        int blanks = 0;
        final int[] amounts = new int[inputs.length];
        for (int i = 0; i < inputs.length; i++) {
            final BedrockItem item = inputs[i];
            if (item.isEmpty()) {
                continue;
            }
            final String name = items.itemIdentifier(item);
            if (source.equals(name) && filled == null) {
                filled = item;
            } else if (blank.equals(name)) {
                blanks++;
            } else {
                return null;
            }
            amounts[i] = 1;
        }
        if (filled == null || blanks == 0) {
            return null;
        }
        if (book) {
            return cloneBook(data, amounts, filled, blanks);
        }
        final var result = new BedrockItem(filled.identifier(), filled.data(), (byte) (blanks + 1),
                filled.tag() == null ? null : filled.tag().copy());
        return new RecipeMatch(data, amounts, List.of(result));
    }

    private static RecipeMatch cloneBook(final CraftingDataStorage data, final int[] amounts, final BedrockItem book, final int blanks) {
        if (book.tag() == null || book.tag().getInt("generation") > 1) {
            return null;
        }
        final var tag = book.tag().copy();
        tag.putInt("generation", tag.getInt("generation") + 1);
        final String name = NativeItemNames.customName(tag, true);
        if (name != null) {
            final var display = tag.get("display") instanceof CompoundTag existing ? existing : new CompoundTag();
            display.putString("Name", "§o§f" + name + "§r");
            tag.put("display", display);
        }
        final var copies = new BedrockItem(book.identifier(), (short) 0, (byte) blanks, tag);
        final var original = new BedrockItem(book.identifier(), book.data(), (byte) 1, book.tag().copy());
        return new RecipeMatch(data, amounts, List.of(copies, original));
    }

    static boolean canExtend(final BedrockItem item, final MapTracker.MapData map) {
        return item.data() <= 2 && map != null && !map.locked() && map.scale() != null && map.scale() < 4;
    }

    static BedrockItem enlargedMap(final BedrockItem input, final List<Long> family) {
        final var tag = input.tag().copy();
        tag.putByte("map_is_init", (byte) 1);
        final int index = family.indexOf(tag.getLong("map_uuid"));
        if (index >= 0 && index + 1 < family.size()) {
            tag.putLong("map_uuid", family.get(index + 1));
        }
        return new BedrockItem(input.identifier(), input.data(), (byte) 1, tag);
    }

    private static RecipeMatch extendMap(final CraftingDataStorage data, final BedrockItem[] inputs,
                                         final ItemRewriter items, final MapTracker maps) {
        if (inputs.length != 9 || maps == null) {
            return null;
        }
        final var map = inputs[4];
        if (map.isEmpty() || !"minecraft:filled_map".equals(items.itemIdentifier(map))
                || map.tag() == null || !(map.tag().get("map_uuid") instanceof NumberTag id)
                || !canExtend(map, maps.mapData(id.asLong()))) {
            return null;
        }
        final int[] amounts = new int[inputs.length];
        for (int i = 0; i < inputs.length; i++) {
            if (i != 4 && (inputs[i].isEmpty() || !"minecraft:paper".equals(items.itemIdentifier(inputs[i])))) {
                return null;
            }
            amounts[i] = 1;
        }
        return new RecipeMatch(data, amounts, List.of(enlargedMap(map, maps.creationMapIds(id.asLong()))));
    }

    static boolean hasLocator(final BedrockItem map, final boolean filled) {
        return !filled && map.data() == 2 || map.tag() != null
                && map.tag().get("map_display_players") instanceof ByteTag flag && flag.asByte() != 0;
    }

    private static RecipeMatch upgradeMap(final CraftingDataStorage data, final BedrockItem[] inputs, final ItemRewriter items) {
        BedrockItem map = null;
        boolean compass = false;
        boolean filled = false;
        final int[] amounts = new int[inputs.length];
        for (int i = 0; i < inputs.length; i++) {
            final BedrockItem item = inputs[i];
            if (item.isEmpty()) {
                continue;
            }
            final String name = items.itemIdentifier(item);
            if ("minecraft:compass".equals(name) && !compass) {
                compass = true;
            } else if (map == null && ("minecraft:empty_map".equals(name) || "minecraft:filled_map".equals(name))) {
                map = item;
                filled = "minecraft:filled_map".equals(name);
            } else {
                return null;
            }
            amounts[i] = 1;
        }
        if (map == null || !compass || hasLocator(map, filled)) {
            return null;
        }
        final BedrockItem result;
        if (filled) {
            final var tag = map.tag() == null ? new CompoundTag() : map.tag().copy();
            tag.putByte("map_display_players", (byte) 1);
            result = new BedrockItem(map.identifier(), map.data(), (byte) 1, tag);
        } else {
            result = new BedrockItem(map.identifier(), (short) 2, (byte) 1);
        }
        return new RecipeMatch(data, amounts, List.of(result));
    }

    private static RecipeMatch repair(final CraftingDataStorage data, final BedrockItem[] inputs, final ItemRewriter items) {
        int first = -1;
        int second = -1;
        for (int i = 0; i < inputs.length; i++) {
            if (inputs[i].isEmpty()) {
                continue;
            }
            if (inputs[i].amount() != 1 || second >= 0) {
                return null;
            }
            if (first < 0) {
                first = i;
            } else {
                second = i;
            }
        }
        if (second < 0 || inputs[first].identifier() != inputs[second].identifier()) {
            return null;
        }
        final int maximum = AnvilRules.vanilla().maxDurability(items.itemIdentifier(inputs[first]));
        if (maximum <= 0) {
            return null;
        }

        final var left = inputs[first].tag();
        final var right = inputs[second].tag();
        final int damage = Math.max(0, AnvilRules.damage(left) + AnvilRules.damage(right) - maximum - maximum / 20);
        final var curses = AnvilRules.enchantments(left);
        AnvilRules.enchantments(right).forEach((id, level) -> curses.merge(id, level, Math::max));
        curses.keySet().removeIf(id -> id != Enchant_Type.CurseOfBinding.getValue()
                && id != Enchant_Type.CurseOfVanishing.getValue());
        final var tag = new CompoundTag();
        tag.putInt("Damage", damage);
        AnvilRules.writeEnchantments(tag, curses);
        final var result = new BedrockItem(inputs[first].identifier(), (short) 0, (byte) 1, tag);
        final int[] amounts = new int[inputs.length];
        amounts[first] = 1;
        amounts[second] = 1;
        return new RecipeMatch(data, amounts, List.of(result));
    }

}
