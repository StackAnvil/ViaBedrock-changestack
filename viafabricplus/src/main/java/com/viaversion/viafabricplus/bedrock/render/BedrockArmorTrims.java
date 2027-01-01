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
package com.viaversion.viafabricplus.bedrock.render;

import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viaversion.api.connection.UserConnection;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.raphimc.viabedrock.api.model.NativeItemStackData;
import net.raphimc.viabedrock.protocol.rewriter.ItemDataRewriter;
import net.raphimc.viabedrock.protocol.storage.TrimDataStorage;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Native 1.26.60.5 trimmed armor textures. The attachable's render controller selects {@code variable.trim_path}
 * when {@code variable.has_trim} is set, and the client composites that texture from the default armor texture.
 */
final class BedrockArmorTrims {

    static final String PATTERN_DIRECTORY = "textures/trims/";
    static final String PALETTE_DIRECTORY = "textures/trims/color_palettes/";
    private static final Trim NONE = new Trim("", "");
    private static final Map<CustomData, Trim> TRIMS = new WeakHashMap<>();
    private static final Map<String, Layers> TEXTURES = new ConcurrentHashMap<>();

    private BedrockArmorTrims() {
    }

    /** Registers the native composite and returns its texture name, or null when the armor renders untrimmed. */
    static String register(final ItemStack stack, final boolean leggings, final String defaultTexture) {
        final Trim trim = trim(stack);
        if (trim == null || defaultTexture == null) {
            return null;
        }
        final UserConnection connection = ViaFabricPlus.api().userConnection();
        final TrimDataStorage data = connection == null ? null : connection.get(TrimDataStorage.class);
        // Native composition requires the level's TrimData registry.
        if (data == null) {
            return null;
        }
        final var material = data.material(trim.material()).orElse(null);
        final String name = defaultTexture + ":trimmed_" + trim.pattern() + "_" + trim.material();
        TEXTURES.put(name, layers(defaultTexture, trim, leggings, material != null && repairedBy(stack, material.itemName())));
        return name;
    }

    static Layers layers(final String defaultTexture, final Trim trim, final boolean leggings, final boolean darker) {
        return new Layers(defaultTexture, PATTERN_DIRECTORY + trim.pattern() + (leggings ? "_leggings" : ""),
                PALETTE_DIRECTORY + trim.material() + (darker ? "_darker" : ""), PALETTE_DIRECTORY + "trim_palette");
    }

    /** Pixels of a registered trimmed texture, or null when the name is not one or a layer cannot be composed. */
    static BufferedImage pixels(final String name, final Function<String, BufferedImage> textures) {
        final Layers layers = TEXTURES.get(name);
        if (layers == null) {
            return null;
        }
        final BufferedImage base = textures.apply(layers.base());
        final BufferedImage pattern = textures.apply(layers.pattern());
        final BufferedImage palette = textures.apply(layers.palette());
        final BufferedImage keys = textures.apply(layers.keys());
        if (base == null || pattern == null || palette == null || keys == null) {
            return null;
        }
        return compose(base, pattern, keys, palette);
    }

    /**
     * Native 0x142ca3950 maps each pattern pixel whose exact ARGB value is a key palette entry to the material entry at
     * the same position and keeps other pixels. Native 0x145a915f0 then copies every pattern pixel with non-zero alpha
     * over the base texture.
     */
    static BufferedImage compose(final BufferedImage base, final BufferedImage pattern, final BufferedImage keys,
                                 final BufferedImage palette) {
        // Native returns an empty image for palettes of different sizes; its layer resampling is not reproduced.
        if (keys.getWidth() * keys.getHeight() != palette.getWidth() * palette.getHeight()
                || pattern.getWidth() != base.getWidth() || pattern.getHeight() != base.getHeight()) {
            return null;
        }
        final Map<Integer, Integer> colors = new HashMap<>();
        for (int index = 0; index < keys.getWidth() * keys.getHeight(); index++) {
            colors.putIfAbsent(keys.getRGB(index % keys.getWidth(), index / keys.getWidth()),
                    palette.getRGB(index % palette.getWidth(), index / palette.getWidth()));
        }
        final BufferedImage result = new BufferedImage(base.getWidth(), base.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < base.getHeight(); y++) {
            for (int x = 0; x < base.getWidth(); x++) {
                final int layer = pattern.getRGB(x, y);
                result.setRGB(x, y, layer >>> 24 == 0 ? base.getRGB(x, y) : colors.getOrDefault(layer, layer));
            }
        }
        return result;
    }

    /** The native user data retained by ViaBedrock: Trim: {Material: string, Pattern: string}. */
    static Trim trim(final ItemStack stack) {
        final CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return null;
        }
        final Trim trim;
        synchronized (TRIMS) {
            trim = TRIMS.computeIfAbsent(data, value -> {
                final CompoundTag snapshot = value.copyTag().getCompoundOrEmpty(ItemDataRewriter.BEDROCK_STACK_TAG);
                if (snapshot.getIntOr("version", -1) != NativeItemStackData.VERSION) {
                    return NONE;
                }
                final Trim read = read(snapshot.getCompoundOrEmpty("user_data"));
                return read == null ? NONE : read;
            });
        }
        return trim == NONE ? null : trim;
    }

    static Trim read(final CompoundTag userData) {
        final CompoundTag trim = userData.getCompound("Trim").orElse(null);
        if (trim == null) {
            return null;
        }
        final String material = trim.getString("Material").orElse(null);
        final String pattern = trim.getString("Pattern").orElse(null);
        return material == null || pattern == null ? null : new Trim(pattern, material);
    }

    /**
     * Native selects the darker palette when the material's TrimData item matches the armor's repair item. The Java
     * repairable component carries the same repair items for vanilla armor.
     */
    private static boolean repairedBy(final ItemStack armor, final String itemName) {
        final var repairable = armor.get(DataComponents.REPAIRABLE);
        final Identifier identifier = Identifier.tryParse(itemName);
        if (repairable == null || identifier == null) {
            return false;
        }
        return BuiltInRegistries.ITEM.getOptional(identifier)
                .map(item -> repairable.isValidRepairItem(new ItemStack(item))).orElse(false);
    }

    static void clear() {
        synchronized (TRIMS) {
            TRIMS.clear();
        }
        TEXTURES.clear();
    }

    record Trim(String pattern, String material) {
    }

    record Layers(String base, String pattern, String palette, String keys) {
    }

}
