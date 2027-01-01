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

import com.google.common.collect.MapMaker;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockItemMetadata;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.raphimc.viabedrock.protocol.rewriter.ItemDataRewriter;

/** The target's native shield NBT rules, before Java banner aliases change texture names. */
final class BedrockShieldPatterns {

    private static final Map<CustomData, Appearance> CACHE = new MapMaker().weakKeys().makeMap();
    private static final Appearance PLAIN = new Appearance(List.of());
    // Bedrock 1.26.60.5 native pattern registry. In particular, ld/lud are different from Java's texture names.
    static final Map<String, String> TEXTURES = Map.ofEntries(
            Map.entry("", "base"),
            Map.entry("bo", "border"),
            Map.entry("bri", "bricks"),
            Map.entry("mc", "circle"),
            Map.entry("cre", "creeper"),
            Map.entry("sku", "skull"),
            Map.entry("cr", "cross"),
            Map.entry("cbo", "curly_border"),
            Map.entry("ld", "diagonal_up_left"),
            Map.entry("rud", "diagonal_up_right"),
            Map.entry("lud", "diagonal_left"),
            Map.entry("rd", "diagonal_right"),
            Map.entry("flo", "flower"),
            Map.entry("gra", "gradient"),
            Map.entry("gru", "gradient_up"),
            Map.entry("hh", "half_horizontal"),
            Map.entry("hhb", "half_horizontal_bottom"),
            Map.entry("vh", "half_vertical"),
            Map.entry("vhr", "half_vertical_right"),
            Map.entry("ill", "illager"),
            Map.entry("moj", "mojang"),
            Map.entry("mr", "rhombus"),
            Map.entry("ss", "small_stripes"),
            Map.entry("bl", "square_bottom_left"),
            Map.entry("br", "square_bottom_right"),
            Map.entry("tl", "square_top_left"),
            Map.entry("tr", "square_top_right"),
            Map.entry("sc", "straight_cross"),
            Map.entry("bs", "stripe_bottom"),
            Map.entry("cs", "stripe_center"),
            Map.entry("dls", "stripe_downleft"),
            Map.entry("drs", "stripe_downright"),
            Map.entry("ls", "stripe_left"),
            Map.entry("ms", "stripe_middle"),
            Map.entry("rs", "stripe_right"),
            Map.entry("ts", "stripe_top"),
            Map.entry("bt", "triangle_bottom"),
            Map.entry("tt", "triangle_top"),
            Map.entry("bts", "triangles_bottom"),
            Map.entry("tts", "triangles_top"),
            Map.entry("pig", "piglin"),
            Map.entry("glb", "globe"),
            Map.entry("flw", "flow"),
            Map.entry("gus", "guster"));
    private static final int[] COLORS = {0x1D1D21, 0xB02E26, 0x5E7C16, 0x835432, 0x3C44AA, 0x8932B8, 0x169C9C, 0x9D9D97, 0x474F52, 0xF38BAA, 0x80C71F, 0xFED83D, 0x3AB3DA, 0xC74EBD, 0xF9801D, 0xF0F0F0};

    private BedrockShieldPatterns() {
    }

    static Appearance get(final ItemStack stack) {
        final var data = stack.get(DataComponents.CUSTOM_DATA);
        if (!"minecraft:shield".equals(BedrockItemMetadata.get(data).identifier())) {
            return PLAIN;
        }
        return CACHE.computeIfAbsent(data, value -> {
            final var snapshot = value.copyTag().getCompoundOrEmpty(ItemDataRewriter.BEDROCK_STACK_TAG);
            return snapshot.getIntOr("version", -1) == 3 ? read(snapshot.getCompoundOrEmpty("user_data")) : PLAIN;
        });
    }

    static Appearance read(final CompoundTag tag) {
        final var patterns = tag.getListOrEmpty("Patterns");
        if (!tag.contains("Base") && patterns.isEmpty()) {
            return PLAIN;
        }
        final var layers = new ArrayList<Layer>();
        final int base = tag.getIntOr("Base", 0);
        layers.add(layer("base", base == -1 ? 15 : base));
        // Native limits source entries before resolving each pattern, not the number of accepted layers.
        for (int i = 0; i < Math.min(6, patterns.size()); i++) {
            if (!(patterns.get(i) instanceof CompoundTag pattern)) {
                continue;
            }
            layers.add(layer(TEXTURES.getOrDefault(pattern.getStringOr("Pattern", ""), "base"),
                    pattern.getIntOr("Color", 0)));
        }
        return new Appearance(layers);
    }

    private static Layer layer(final String texture, final int value) {
        final int color = value & 255;
        return new Layer(texture, COLORS[color < COLORS.length ? color : 5]);
    }

    static void clear() {
        CACHE.clear();
    }

    record Layer(String texture, int rgb) {
    }

    record Appearance(List<Layer> layers) {
        Appearance {
            layers = List.copyOf(layers);
        }

        boolean patterned() {
            return !this.layers.isEmpty();
        }

        BedrockActorPattern draw(final BedrockShieldAtlas atlas) {
            final var result = new ArrayList<BedrockActorPattern.Layer>();
            for (final var layer : this.layers) {
                final var uv = atlas.sprites().get(layer.texture);
                if (uv == null) {
                    return null;
                }
                result.add(new BedrockActorPattern.Layer((layer.rgb >>> 16 & 255) / 255F,
                        (layer.rgb >>> 8 & 255) / 255F, (layer.rgb & 255) / 255F, 1F,
                        uv.offsetU(), uv.offsetV(), uv.scaleU(), uv.scaleV()));
            }
            return result.isEmpty() ? null : new BedrockActorPattern(result);
        }
    }

}
