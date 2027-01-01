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
package net.raphimc.viabedrock.api.model.container.block;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.NumberTag;
import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import net.raphimc.viabedrock.protocol.model.BedrockItem;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The Bedrock client's anvil result and level cost, which it computes locally. The rule tables come from the bundled
 * {@code custom/anvil_rules.json}: durability, supported enchantments, level caps and conflicts from a BDS 1.26.60
 * script dump of the shared vanilla item code, and repair materials and cost multipliers from native 1.26.60.5 anvil
 * readings. The formula follows those readings:
 * <ul>
 *     <li>each repair material unit restores a quarter of the maximum durability and costs 1 level;</li>
 *     <li>combining two of the same item adds 12% of the maximum durability and costs 2 levels;</li>
 *     <li>an enchantment costs its multiplier for each level it gains, with equal levels merging one level higher up to
 *     the cap; book and item multipliers differ;</li>
 *     <li>enchantments that the item cannot take or that conflict with its own are skipped without a penalty;</li>
 *     <li>a combination that changes nothing has no result;</li>
 *     <li>repairs add both prior work costs and set the next penalty to twice the larger one plus one;</li>
 *     <li>renaming costs 1. A rename alone keeps the prior work penalty and costs at most 39 levels.</li>
 * </ul>
 */
public final class AnvilRules {

    private static final String ENCHANTED_BOOK = "minecraft:enchanted_book";
    private static AnvilRules vanilla;
    private final Map<String, Integer> durability;
    private final Map<String, List<String>> repair;
    private final Map<String, Set<Integer>> supported;
    private final Map<Integer, Enchantment> enchantments;

    AnvilRules(final JsonObject root) {
        this.durability = new HashMap<>();
        root.getAsJsonObject("durability").entrySet().forEach(entry -> this.durability.put(entry.getKey(), entry.getValue().getAsInt()));
        this.repair = new HashMap<>();
        root.getAsJsonObject("repair").entrySet().forEach(entry -> {
            final List<String> materials = new ArrayList<>();
            entry.getValue().getAsJsonArray().forEach(material -> materials.add(material.getAsString()));
            this.repair.put(entry.getKey(), List.copyOf(materials));
        });
        this.supported = new HashMap<>();
        root.getAsJsonObject("supported").entrySet().forEach(entry -> this.supported.put(entry.getKey(), ids(entry.getValue())));
        this.enchantments = new HashMap<>();
        root.getAsJsonObject("enchantments").entrySet().forEach(entry -> {
            final JsonObject value = entry.getValue().getAsJsonObject();
            this.enchantments.put(Integer.parseInt(entry.getKey()), new Enchantment(value.get("max_level").getAsInt(),
                    value.get("book_cost").getAsInt(), value.get("item_cost").getAsInt(), ids(value.get("conflicts"))));
        });
    }

    public static synchronized AnvilRules vanilla() {
        if (vanilla == null) {
            try (InputStream stream = AnvilRules.class.getResourceAsStream("/assets/viabedrock/data/custom/anvil_rules.json")) {
                if (stream == null) {
                    throw new IllegalStateException("Missing anvil rules");
                }
                vanilla = new AnvilRules(JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject());
            } catch (final IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return vanilla;
    }

    public Preview preview(final BedrockItem left, final BedrockItem right, final String name, final Items items) {
        if (left.isEmpty()) {
            return Preview.NONE;
        }
        final String leftId = items.id(left);
        final CompoundTag tag = left.tag() == null ? new CompoundTag() : left.tag().copy();
        int cost = 0;
        int consumed = 0;
        if (!right.isEmpty()) {
            final String rightId = items.id(right);
            final Integer maximum = this.durability.get(leftId);
            boolean changed = false;
            if (maximum != null && this.repairs(leftId, right, items)) {
                int damage = damage(tag);
                final int unit = maximum / 4;
                if (damage <= 0 || unit <= 0) {
                    return Preview.NONE;
                }
                while (damage > 0 && consumed < right.amount()) {
                    damage -= Math.min(damage, unit);
                    consumed++;
                }
                tag.putInt("Damage", damage);
                cost += consumed;
                changed = true;
            } else if (ENCHANTED_BOOK.equals(rightId) || rightId.equals(leftId)) {
                final boolean book = ENCHANTED_BOOK.equals(rightId);
                if (!book && maximum != null && damage(tag) > 0) {
                    final CompoundTag rightTag = right.tag();
                    final int remaining = maximum - damage(tag) + maximum - (rightTag == null ? 0 : damage(rightTag)) + maximum * 12 / 100;
                    tag.putInt("Damage", Math.max(0, maximum - remaining));
                    cost += 2;
                    changed = true;
                }
                final Map<Integer, Integer> merged = enchantments(tag);
                final Set<Integer> accepted = ENCHANTED_BOOK.equals(leftId) ? null : this.supported.getOrDefault(leftId, Set.of());
                for (final Map.Entry<Integer, Integer> entry : enchantments(right.tag()).entrySet()) {
                    final Enchantment definition = this.enchantments.get(entry.getKey());
                    if (definition == null || accepted != null && !accepted.contains(entry.getKey())
                            || merged.keySet().stream().anyMatch(existing -> !existing.equals(entry.getKey()) && definition.conflicts().contains(existing))) {
                        continue;
                    }
                    final int current = merged.getOrDefault(entry.getKey(), 0);
                    final int level = current == entry.getValue() ? Math.min(current + 1, definition.maxLevel()) : Math.max(current, entry.getValue());
                    if (level > current) {
                        cost += (book ? definition.bookCost() : definition.itemCost()) * (level - current);
                        merged.put(entry.getKey(), level);
                        changed = true;
                    }
                }
                writeEnchantments(tag, merged);
                consumed = 1;
            }
            if (!changed) {
                return Preview.NONE;
            }
        }
        if (changesName(left, name)) {
            final CompoundTag display = tag.get("display") instanceof CompoundTag existing ? existing : new CompoundTag();
            if (name.isEmpty()) {
                display.remove("Name");
                if (display.isEmpty()) {
                    tag.remove("display");
                }
            } else {
                display.putString("Name", name);
                tag.put("display", display);
            }
            cost += 1;
        } else if (right.isEmpty()) {
            return Preview.NONE;
        }
        final int leftPrior = priorWork(left.tag());
        final int rightPrior = right.isEmpty() ? 0 : priorWork(right.tag());
        int total = cost + leftPrior + rightPrior;
        if (right.isEmpty()) {
            total = Math.min(total, 39);
        } else {
            tag.putInt("RepairCost", Math.max(leftPrior, rightPrior) * 2 + 1);
        }
        final BedrockItem result = left.copy();
        result.setNetId(null);
        result.setTag(tag);
        return new Preview(result, total, consumed);
    }

    private boolean repairs(final String item, final BedrockItem material, final Items items) {
        final List<String> materials = this.repair.get(item);
        if (materials == null) {
            return false;
        }
        final String id = items.id(material);
        for (final String candidate : materials) {
            if (candidate.startsWith("#") ? items.tags(material).contains(candidate.substring(1)) : candidate.equals(id)) {
                return true;
            }
        }
        return false;
    }

    int maxDurability(final String identifier) {
        return this.durability.getOrDefault(identifier, 0);
    }

    static int damage(final CompoundTag tag) {
        return tag != null && tag.get("Damage") instanceof NumberTag value ? Math.max(0, value.asInt()) : 0;
    }

    private static int priorWork(final CompoundTag tag) {
        return tag != null && tag.get("RepairCost") instanceof NumberTag value ? Math.max(0, value.asInt()) : 0;
    }

    static boolean changesName(final BedrockItem item, final String name) {
        return name != null && !item.isEmpty() && !name.equals(customName(item));
    }

    static String customName(final BedrockItem item) {
        return item.tag() != null && item.tag().get("display") instanceof CompoundTag display ? display.getString("Name", "") : "";
    }

    static Map<Integer, Integer> enchantments(final CompoundTag tag) {
        final Map<Integer, Integer> result = new LinkedHashMap<>();
        if (tag != null && tag.get("ench") instanceof ListTag<?> list) {
            for (final Object entry : list) {
                if (entry instanceof CompoundTag enchantment && enchantment.get("id") instanceof NumberTag id
                        && enchantment.get("lvl") instanceof NumberTag level) {
                    result.merge(id.asInt(), level.asInt(), Math::max);
                }
            }
        }
        return result;
    }

    static void writeEnchantments(final CompoundTag tag, final Map<Integer, Integer> enchantments) {
        if (enchantments.isEmpty()) {
            return;
        }
        final ListTag<CompoundTag> list = new ListTag<>(CompoundTag.class);
        enchantments.forEach((id, level) -> {
            final CompoundTag enchantment = new CompoundTag();
            enchantment.putShort("id", id.shortValue());
            enchantment.putShort("lvl", level.shortValue());
            list.add(enchantment);
        });
        tag.put("ench", list);
    }

    private static Set<Integer> ids(final JsonElement array) {
        final Set<Integer> result = new HashSet<>();
        array.getAsJsonArray().forEach(value -> result.add(value.getAsInt()));
        return Set.copyOf(result);
    }

    /** Looks up the identity and item tags the rules match against. */
    public interface Items {
        String id(BedrockItem item);

        List<String> tags(BedrockItem item);
    }

    record Enchantment(int maxLevel, int bookCost, int itemCost, Set<Integer> conflicts) { }

    /** The anvil output, its level cost, and how many material items the craft consumes. */
    public record Preview(BedrockItem result, int cost, int consumed) {
        public static final Preview NONE = new Preview(BedrockItem.empty(), 0, 0);
    }

}
