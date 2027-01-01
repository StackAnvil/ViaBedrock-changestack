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
package net.raphimc.viabedrock.api.model;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.IntArrayTag;
import com.viaversion.nbt.tag.IntTag;
import com.viaversion.nbt.tag.StringTag;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.ItemStorageProperties;

import java.util.Arrays;
import java.util.List;
import java.util.function.IntFunction;

/** Retain native physical slots independently of Java's compacted bundle contents. */
public record NativeBundleTooltipData(int identity, int viewableSlots, List<Integer> amounts, String primaryName, String emptyDescription) {

    public static final String TAG = "viabedrock:bundle_tooltip";
    public static final int VERSION = 1;

    public NativeBundleTooltipData(final int identity, final int viewableSlots, final List<Integer> amounts) {
        this(identity, viewableSlots, amounts, null, null);
    }

    public NativeBundleTooltipData {
        amounts = List.copyOf(amounts);
        if (viewableSlots <= 0 || amounts.size() > 64 || amounts.stream().anyMatch(amount -> amount < 0 || amount > 255)) {
            throw new IllegalArgumentException("Unsupported native bundle tooltip contents");
        }
    }

    public NativeBundleTooltipData withPresentation(final String primaryName, final String emptyDescription) {
        return new NativeBundleTooltipData(this.identity, this.viewableSlots, this.amounts, primaryName, emptyDescription);
    }

    public CompoundTag toTag() {
        final var tag = new CompoundTag();
        tag.putInt("version", VERSION);
        tag.putInt("identity", this.identity);
        tag.putInt("viewable_slots", this.viewableSlots);
        tag.put("amounts", new IntArrayTag(this.amounts.stream().mapToInt(Integer::intValue).toArray()));
        if (this.primaryName != null) {
            tag.putString("primary_name", this.primaryName);
        }
        if (this.emptyDescription != null) {
            tag.putString("empty_description", this.emptyDescription);
        }
        return tag;
    }

    public static NativeBundleTooltipData fromTag(final CompoundTag tag) {
        if (tag == null || !(tag.get("version") instanceof IntTag version) || version.asInt() != VERSION
                || !(tag.get("identity") instanceof IntTag identity) || !(tag.get("viewable_slots") instanceof IntTag viewable)
                || !(tag.get("amounts") instanceof IntArrayTag amounts) || amounts.getValue().length > 64
                || tag.contains("primary_name") && !(tag.get("primary_name") instanceof StringTag)
                || tag.contains("empty_description") && !(tag.get("empty_description") instanceof StringTag)) {
            return null;
        }
        try {
            return new NativeBundleTooltipData(identity.asInt(), viewable.asInt(), Arrays.stream(amounts.getValue()).boxed().toList(),
                    tag.get("primary_name") instanceof StringTag name ? name.getValue() : null,
                    tag.get("empty_description") instanceof StringTag description ? description.getValue() : null);
        } catch (final IllegalArgumentException invalid) {
            return null;
        }
    }

    public static NativeBundleTooltipData resolve(final BedrockItem item, final ItemStorageProperties properties,
                                                  final IntFunction<BedrockItem[]> contents) {
        final Integer identity = NativeItemStorageData.containerIdentity(item);
        if (item.isEmpty() || !properties.storage() || properties.viewableSlots() == null || properties.viewableSlots() <= 0
                || identity == null) {
            return null;
        }
        final var items = contents.apply(identity);
        if (items == null || items.length > 64) {
            return null;
        }
        return new NativeBundleTooltipData(identity, properties.viewableSlots(), Arrays.stream(items)
                .map(child -> child.isEmpty() ? 0 : child.amount()).toList());
    }

}
