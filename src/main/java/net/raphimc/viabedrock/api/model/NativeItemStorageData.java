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

import net.pistonmaster.stackanvil.items.StorageWeight;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.IntTag;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.ItemStorageProperties;

/** Native storage weight is independent of the Java bundle component and its capacity rules. */
public record NativeItemStorageData(int modifier, int weight, int capacity) {

    public static final String TAG = "viabedrock:item_storage";
    public static final int VERSION = 1;

    public boolean visible() {
        return this.weight != 0;
    }

    public CompoundTag toTag() {
        final var tag = new CompoundTag();
        tag.putInt("version", VERSION);
        tag.putInt("modifier", this.modifier);
        tag.putInt("weight", this.weight);
        tag.putInt("capacity", this.capacity);
        return tag;
    }

    public static NativeItemStorageData fromTag(final CompoundTag tag) {
        return tag != null && tag.get("version") instanceof IntTag version && version.asInt() == VERSION
                && tag.get("modifier") instanceof IntTag modifier && tag.get("weight") instanceof IntTag weight
                && tag.get("capacity") instanceof IntTag capacity
                ? new NativeItemStorageData(modifier.asInt(), weight.asInt(), capacity.asInt()) : null;
    }

    public static NativeItemStorageData resolve(final BedrockItem item, final Source source) {
        final var result = StorageWeight.resolve(item, new StorageWeight.Source<BedrockItem>() {
            @Override
            public StorageWeight.Properties properties(final BedrockItem stack) {
                final var properties = source.properties(stack);
                return properties == null || !properties.complete() ? null : new StorageWeight.Properties(properties.modifier(), properties.capacity());
            }

            @Override
            public int cachedWeight(final BedrockItem stack) {
                return stack.tag() != null && stack.tag().get("bundle_weight") instanceof IntTag cached ? cached.asInt() : 0;
            }

            @Override
            public Integer identity(final BedrockItem stack) {
                return containerIdentity(stack);
            }

            @Override
            public BedrockItem[] contents(final int identity) {
                return source.contents(identity);
            }

            @Override
            public boolean empty(final BedrockItem stack) {
                return stack.isEmpty();
            }

            @Override
            public int amount(final BedrockItem stack) {
                return stack.amount();
            }

            @Override
            public int maximum(final BedrockItem stack) {
                return source.maximum(stack);
            }
        });
        return result == null ? null : new NativeItemStorageData(result.modifier(), result.weight(), result.capacity());
    }

    /** Native presence and typed lookup are separate: a present non-integer identity reads as zero. */
    public static Integer containerIdentity(final BedrockItem item) {
        final CompoundTag tag = item.tag();
        return tag == null || !tag.contains("bundle_id") ? null
                : tag.get("bundle_id") instanceof IntTag id ? id.asInt() : 0;
    }

    public interface Source {
        ItemStorageProperties properties(BedrockItem item);

        BedrockItem[] contents(int identity);

        int maximum(BedrockItem item);
    }

}
