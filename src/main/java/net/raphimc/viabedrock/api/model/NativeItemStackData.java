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
import com.viaversion.nbt.tag.ByteTag;
import com.viaversion.nbt.tag.IntTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.LongTag;
import com.viaversion.nbt.tag.ShortTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.nbt.tag.Tag;
import net.raphimc.viabedrock.protocol.model.BedrockItem;

import java.util.Arrays;
import java.util.List;

/** Immutable decoded Bedrock stack data before Java conversion. Count stays in the Java stack. */
public record NativeItemStackData(int itemId, short auxiliaryValue, int blockRuntimeId, boolean hasBlockState, long blockingTicks,
                                  List<String> canPlace, List<String> canBreak, CompoundTag userData) {

    public static final int VERSION = 3;

    public NativeItemStackData {
        if (!hasBlockState && blockRuntimeId != 0) {
            throw new IllegalArgumentException("An absent block cannot have a runtime ID");
        }
        canPlace = List.copyOf(canPlace);
        canBreak = List.copyOf(canBreak);
        userData = userData == null ? null : userData.copy();
    }

    @Override
    public CompoundTag userData() {
        return this.userData == null ? null : this.userData.copy();
    }

    public static NativeItemStackData fromItem(final BedrockItem item) {
        return new NativeItemStackData(item.identifier(), item.data(), item.blockRuntimeId(), item.hasBlockState(), item.blockingTicks(),
                Arrays.asList(item.canPlace()), Arrays.asList(item.canBreak()), item.tag());
    }

    public CompoundTag toTag() {
        final CompoundTag tag = new CompoundTag();
        tag.putInt("version", VERSION);
        tag.putInt("item_id", this.itemId);
        tag.putShort("auxiliary_value", this.auxiliaryValue);
        tag.putInt("block_runtime_id", this.blockRuntimeId);
        tag.putByte("has_block_state", (byte) (this.hasBlockState ? 1 : 0));
        tag.putLong("blocking_ticks", this.blockingTicks);
        tag.put("can_place", strings(this.canPlace));
        tag.put("can_break", strings(this.canBreak));
        if (this.userData != null) {
            tag.put("user_data", this.userData.copy());
            final var listTypes = NativeItemListTypes.capture(this.userData);
            if (!listTypes.isEmpty()) {
                tag.put("user_data_list_types", listTypes);
            }
        }
        return tag;
    }

    /** Unknown versions and malformed snapshots have no native comparison context. */
    public static NativeItemStackData fromTag(final CompoundTag tag) {
        if (tag == null || !(tag.get("version") instanceof IntTag version) || version.asInt() != VERSION
                || !(tag.get("item_id") instanceof IntTag itemId)
                || !(tag.get("auxiliary_value") instanceof ShortTag auxiliary)
                || !(tag.get("block_runtime_id") instanceof IntTag blockRuntime)
                || !(tag.get("has_block_state") instanceof ByteTag hasBlockState)
                || hasBlockState.asByte() != 0 && hasBlockState.asByte() != 1
                || !(tag.get("blocking_ticks") instanceof LongTag blockingTicks)
                || tag.contains("user_data") && !(tag.get("user_data") instanceof CompoundTag)) {
            return null;
        }
        final var canPlace = readStrings(tag.get("can_place"));
        final var canBreak = readStrings(tag.get("can_break"));
        if (canPlace == null || canBreak == null) {
            return null;
        }
        try {
            final CompoundTag userData = NativeItemListTypes.restore(tag.getCompoundTag("user_data"), tag.get("user_data_list_types"));
            return new NativeItemStackData(itemId.asInt(), auxiliary.asShort(), blockRuntime.asInt(), hasBlockState.asByte() != 0, blockingTicks.asLong(),
                    canPlace, canBreak, userData);
        } catch (final IllegalArgumentException | IndexOutOfBoundsException invalid) {
            return null;
        }
    }

    private static ListTag<StringTag> strings(final List<String> values) {
        final var tag = new ListTag<>(StringTag.class);
        for (final String value : values) {
            tag.add(new StringTag(value));
        }
        return tag;
    }

    private static List<String> readStrings(final Tag tag) {
        if (!(tag instanceof ListTag<?> list)) {
            return null;
        }
        if (!list.isEmpty() && list.getElementType() != StringTag.class) {
            return null;
        }
        return list.getValue().stream().map(value -> ((StringTag) value).getValue()).toList();
    }

}
