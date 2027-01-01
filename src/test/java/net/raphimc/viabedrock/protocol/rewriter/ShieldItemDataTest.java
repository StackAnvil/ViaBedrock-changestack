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
package net.raphimc.viabedrock.protocol.rewriter;

import com.google.common.collect.ImmutableBiMap;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import net.raphimc.viabedrock.ComponentFixtures;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ShieldItemDataTest {

    private final MappingOverrides mappings = new MappingOverrides();

    @BeforeEach
    void installRegistry() throws Exception {
        final CompoundTag patterns = new CompoundTag();
        patterns.put("minecraft:stripe_top", new CompoundTag());
        patterns.put("minecraft:stripe_bottom", new CompoundTag());
        patterns.put("minecraft:base", new CompoundTag());
        patterns.put("minecraft:rhombus", new CompoundTag());
        patterns.put("minecraft:stripe_center", new CompoundTag());
        patterns.put("minecraft:border", new CompoundTag());
        patterns.put("minecraft:stripe_middle", new CompoundTag());
        patterns.put("minecraft:half_horizontal", new CompoundTag());
        patterns.put("minecraft:circle", new CompoundTag());
        final CompoundTag registries = new CompoundTag();
        registries.put("minecraft:banner_pattern", patterns);
        this.mappings.set("javaRegistries", registries);
        this.mappings.set("bedrockToJavaBannerPatterns", ImmutableBiMap.of(
                "bs", "minecraft:stripe_bottom", "ts", "minecraft:stripe_top", "mr", "minecraft:rhombus",
                "cs", "minecraft:stripe_center", "bo", "minecraft:border", "ms", "minecraft:stripe_middle",
                "hh", "minecraft:half_horizontal", "mc", "minecraft:circle"));
    }

    @AfterEach
    void restoreRegistry() throws Exception {
        this.mappings.close();
    }

    @Test
    void captainBannerUsesItsFullDesignWithoutWritingLayersToTheServerStack() throws Exception {
        final CompoundTag tag = new CompoundTag();
        tag.putInt("Type", 1);
        final CompoundTag before = tag.copy();
        final var data = convert("minecraft:banner", tag).dataContainer();
        final var layers = data.get(StructuredDataKey.BANNER_PATTERNS);
        final var tooltip = data.get(StructuredDataKey.TOOLTIP_DISPLAY26_4);
        assertEquals(Set.of(data.getData(StructuredDataKey.BANNER_PATTERNS).id()), tooltip.hiddenComponents());
        assertEquals(8, layers.length);
        assertEquals(3, layers[0].pattern().id());
        assertEquals(9, layers[0].dyeColor());
        assertEquals(5, layers[7].pattern().id());
        assertEquals(15, layers[7].dyeColor());
        assertEquals(before, tag);
        assertEquals(0, convert("minecraft:shield", tag).dataContainer().get(StructuredDataKey.BANNER_PATTERNS).length);
    }

    @Test
    void shieldCarriesItsBaseColorAndOrderedPatternsWithoutChangingNativeData() throws Exception {
        // The 1.26.60.5 native fixture shows a red front with a white bottom stripe.
        final CompoundTag tag = patternedTag();
        final CompoundTag before = tag.copy();
        final Item result = convert("minecraft:shield", tag);
        assertEquals(14, result.dataContainer().get(StructuredDataKey.BASE_COLOR));
        final var layers = result.dataContainer().get(StructuredDataKey.BANNER_PATTERNS);
        assertEquals(2, layers.length);
        assertEquals(1, layers[0].pattern().id());
        assertEquals(0, layers[0].dyeColor());
        assertEquals(0, layers[1].pattern().id());
        assertEquals(11, layers[1].dyeColor());
        assertEquals(before, tag);
    }

    @Test
    void plainShieldsAndUnrelatedItemsKeepTheirUndyedBase() throws Exception {
        assertNull(convert("minecraft:shield", null).dataContainer().get(StructuredDataKey.BASE_COLOR));
        final Item plain = convert("minecraft:shield", new CompoundTag());
        assertNull(plain.dataContainer().get(StructuredDataKey.BASE_COLOR));
        assertEquals(0, plain.dataContainer().get(StructuredDataKey.BANNER_PATTERNS).length);
        final Item other = convert("minecraft:stone", patternedTag());
        assertNull(other.dataContainer().get(StructuredDataKey.BASE_COLOR));
        assertNull(other.dataContainer().get(StructuredDataKey.BANNER_PATTERNS));
        final Item banner = convert("minecraft:banner", patternedTag());
        assertNull(banner.dataContainer().get(StructuredDataKey.BASE_COLOR));
        assertNull(banner.dataContainer().get(StructuredDataKey.TOOLTIP_DISPLAY26_4));
        assertEquals(2, banner.dataContainer().get(StructuredDataKey.BANNER_PATTERNS).length);
    }

    @Test
    void matchesNativeSentinelDefaultAndInvalidColorsBeforeLimitingSourcePatterns() throws Exception {
        final CompoundTag tag = patternedTag();
        tag.putInt("Base", -1);
        assertEquals(0, convert("minecraft:shield", tag).dataContainer().get(StructuredDataKey.BASE_COLOR));
        tag.putInt("Base", 16);
        assertEquals(10, convert("minecraft:shield", tag).dataContainer().get(StructuredDataKey.BASE_COLOR));
        tag.remove("Base");
        assertEquals(15, convert("minecraft:shield", tag).dataContainer().get(StructuredDataKey.BASE_COLOR));
        final ListTag<CompoundTag> patterns = new ListTag<>(CompoundTag.class);
        for (int i = 0; i < 7; i++) {
            final var layer = new CompoundTag();
            layer.putString("Pattern", i == 0 ? "unknown" : "bs");
            layer.putInt("Color", i == 0 ? 16 : 15);
            patterns.add(layer);
        }
        tag.put("Patterns", patterns);
        final var layers = convert("minecraft:shield", tag).dataContainer().get(StructuredDataKey.BANNER_PATTERNS);
        assertEquals(6, layers.length);
        assertEquals(2, layers[0].pattern().id());
        assertEquals(10, layers[0].dyeColor());
        for (int i = 1; i < layers.length; i++) {
            assertEquals(1, layers[i].pattern().id());
            assertEquals(0, layers[i].dyeColor());
        }
    }

    private static Item convert(final String identifier, final CompoundTag tag) throws Exception {
        final var data = ComponentFixtures.components();
        final Item result = new StructuredItem(1, 1, data);
        ItemDataRewriter.handleItem(null, identifier, new BedrockItem(358, (short) 0, (byte) 1, tag), tag, result);
        return result;
    }

    private static CompoundTag patternedTag() {
        final CompoundTag tag = new CompoundTag();
        tag.putInt("Base", 1);
        final ListTag<CompoundTag> layers = new ListTag<>(CompoundTag.class);
        final CompoundTag bottom = new CompoundTag();
        bottom.putString("Pattern", "bs");
        bottom.putInt("Color", 15);
        layers.add(bottom);
        final CompoundTag top = new CompoundTag();
        top.putString("Pattern", "ts");
        top.putInt("Color", 4);
        layers.add(top);
        tag.put("Patterns", layers);
        return tag;
    }

}
