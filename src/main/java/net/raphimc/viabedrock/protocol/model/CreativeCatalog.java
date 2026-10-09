/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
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
 */
package net.raphimc.viabedrock.protocol.model;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.IntTag;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.data.PotionContents;
import com.viaversion.viaversion.libs.fastutil.ints.Int2ObjectMap;
import com.viaversion.viaversion.libs.fastutil.ints.Int2ObjectOpenHashMap;
import net.raphimc.viabedrock.api.model.NativeItemStackData;
import net.raphimc.viabedrock.protocol.rewriter.ItemDataRewriter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/** The creative inventory advertised by one Bedrock server connection. */
public final class CreativeCatalog {

    private static final String ENTRY_KEY = "viabedrock:creative_entry";
    private static final CreativeCatalog EMPTY = new CreativeCatalog(List.of(), List.of());

    private final List<Group> groups;
    private final List<Entry> entries;
    private final Int2ObjectMap<Entry> byEntryId = new Int2ObjectOpenHashMap<>();
    private final Int2ObjectMap<Entry> byJavaItemId = new Int2ObjectOpenHashMap<>();

    public CreativeCatalog(final List<Group> groups, final List<Entry> entries) {
        this.groups = List.copyOf(groups);
        final List<Entry> marked = new ArrayList<>(entries.size());
        for (final Entry entry : entries) {
            final Item javaItem = entry.javaItem().copy();
            final CompoundTag data = javaItem.dataContainer().get(StructuredDataKey.CUSTOM_DATA);
            final CompoundTag markedData = data != null ? data.copy() : new CompoundTag();
            markedData.putInt(ENTRY_KEY, entry.netId());
            javaItem.dataContainer().set(StructuredDataKey.CUSTOM_DATA, markedData);

            final Entry markedEntry = new Entry(entry.netId(), entry.groupIndex(), entry.bedrockItem().copy(),
                    javaItem, entry.bedrockOnly(), entry.canonical());
            marked.add(markedEntry);
            this.byEntryId.put(entry.netId(), markedEntry);
            final Entry previous = this.byJavaItemId.get(javaItem.identifier());
            if (previous == null || markedEntry.canonical()) {
                this.byJavaItemId.put(javaItem.identifier(), markedEntry);
            }
        }
        this.entries = List.copyOf(marked);
    }

    public static CreativeCatalog empty() {
        return EMPTY;
    }

    public List<Group> groups() {
        return this.groups;
    }

    public List<Entry> entries() {
        return this.entries;
    }

    public boolean containsJavaItem(final int identifier) {
        return this.byJavaItemId.containsKey(identifier);
    }

    public Entry creativeEntry(final Item javaItem) {
        final CompoundTag data = javaItem.dataContainer().get(StructuredDataKey.CUSTOM_DATA);
        final int entryId = data != null && data.get(ENTRY_KEY) instanceof IntTag id ? id.asInt() : 0;
        if (entryId != 0) {
            final Entry entry = this.byEntryId.get(entryId);
            return entry != null && entry.javaItem().identifier() == javaItem.identifier() ? entry : null;
        }
        final NativeItemStackData nativeStack = data == null ? null
                : NativeItemStackData.fromTag(data.getCompoundTag(ItemDataRewriter.BEDROCK_STACK_TAG));
        if (nativeStack != null) {
            for (final Entry entry : this.entries) {
                final BedrockItem item = entry.bedrockItem();
                if (entry.javaItem().identifier() == javaItem.identifier()
                        && nativeStack.equals(NativeItemStackData.fromItem(item))) {
                    return entry;
                }
            }
            return null;
        }
        Entry match = null;
        boolean ambiguous = false;
        for (final Entry entry : this.entries) {
            if (entry.javaItem().identifier() != javaItem.identifier() || !sameVariants(javaItem, entry.javaItem())) {
                continue;
            }
            if (match == null || entry.canonical() && !match.canonical()) {
                match = entry;
                ambiguous = false;
            } else if (entry.canonical() == match.canonical()
                    && !NativeItemStackData.fromItem(entry.bedrockItem())
                            .equals(NativeItemStackData.fromItem(match.bedrockItem()))) {
                ambiguous = true;
            }
        }
        return ambiguous ? null : match;
    }

    private static boolean sameVariants(final Item left, final Item right) {
        return samePotion(left.dataContainer().get(StructuredDataKey.POTION_CONTENTS1_21_2),
                        right.dataContainer().get(StructuredDataKey.POTION_CONTENTS1_21_2))
                && Objects.equals(left.dataContainer().get(StructuredDataKey.BLOCK_STATE),
                        right.dataContainer().get(StructuredDataKey.BLOCK_STATE))
                && Objects.equals(left.dataContainer().get(StructuredDataKey.INSTRUMENT26_1),
                        right.dataContainer().get(StructuredDataKey.INSTRUMENT26_1));
    }

    private static boolean samePotion(final PotionContents left, final PotionContents right) {
        return left == right || left != null && right != null
                && Objects.equals(left.potion(), right.potion())
                && Objects.equals(left.customColor(), right.customColor())
                && Objects.equals(left.customName(), right.customName())
                && Arrays.equals(left.customEffects(), right.customEffects());
    }

    public record Group(int category, String name, Item icon) {
    }

    public record Entry(int netId, int groupIndex, BedrockItem bedrockItem, Item javaItem,
                        boolean bedrockOnly, boolean canonical) {
    }

}
