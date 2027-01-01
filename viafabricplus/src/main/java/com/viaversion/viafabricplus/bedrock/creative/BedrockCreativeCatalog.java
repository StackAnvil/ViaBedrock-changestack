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
package com.viaversion.viafabricplus.bedrock.creative;

import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.raphimc.viabedrock.protocol.model.CreativeCatalog;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public final class BedrockCreativeCatalog {

    private BedrockCreativeCatalog() {
    }

    @Nullable
    public static CreativeCatalog current() {
        final UserConnection connection = ViaFabricPlus.api().userConnection();
        final ItemRewriter rewriter = connection != null ? connection.get(ItemRewriter.class) : null;
        return rewriter != null ? rewriter.creativeCatalog() : null;
    }

    /** Group entries once per tab build. The native group icon anchors the group in Java's more detailed tabs. */
    public static Map<Integer, List<CreativeCatalog.Entry>> entriesForDisplay(final CreativeCatalog catalog) {
        final Set<Integer> canonicalIds = catalog.entries().stream().filter(CreativeCatalog.Entry::canonical)
            .map(entry -> entry.javaItem().identifier()).collect(Collectors.toSet());
        final Map<Integer, List<CreativeCatalog.Entry>> entries = new HashMap<>();
        for (final CreativeCatalog.Entry entry : catalog.entries()) {
            if (!entry.canonical()) {
                continue;
            }
            int anchor = entry.javaItem().identifier();
            if (entry.groupIndex() >= 0 && entry.groupIndex() < catalog.groups().size()) {
                final var icon = catalog.groups().get(entry.groupIndex()).icon();
                if (!icon.isEmpty() && canonicalIds.contains(icon.identifier())) {
                    anchor = icon.identifier();
                }
            }
            entries.computeIfAbsent(anchor, _ -> new ArrayList<>()).add(entry);
        }
        return entries;
    }

    public static ItemStack toNative(final CreativeCatalog.Entry entry) {
        final var connection = Minecraft.getInstance().getConnection();
        if (connection == null) {
            return ItemStack.EMPTY;
        }
        final ItemStack result = toNative(entry.javaItem(), connection.registryAccess());
        result.setCount(1);
        return result;
    }

    public static ItemStack toNative(final Item item,
                                     final RegistryAccess registries) {
        return decode(item, new RegistryFriendlyByteBuf(Unpooled.buffer(), registries));
    }

    public static ItemStack decodeFrom(final Item item, final RegistryFriendlyByteBuf source) {
        return decode(item, new RegistryFriendlyByteBuf(Unpooled.buffer(), source.registries(), source.ids()));
    }

    private static ItemStack decode(final Item item, final RegistryFriendlyByteBuf buffer) {
        try {
            // Decode the same complete component patch used by normal inventory packets.
            VersionedTypes.V26_4.item.write(buffer, item);
            final ItemStack result = ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer);
            if (buffer.isReadable()) {
                throw new IllegalArgumentException("Trailing creative item data");
            }
            return result;
        } catch (final Exception exception) {
            throw new IllegalArgumentException("Cannot decode creative item data", exception);
        } finally {
            buffer.release();
        }
    }

}
