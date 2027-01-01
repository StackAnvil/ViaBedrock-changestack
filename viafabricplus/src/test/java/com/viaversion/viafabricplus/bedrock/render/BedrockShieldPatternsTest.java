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

import java.awt.image.BufferedImage;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.raphimc.viabedrock.protocol.rewriter.ItemDataRewriter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockShieldPatternsTest {

    @Test
    void keepsNativeColorsTextureAliasesAndFirstSixSourcePatternsInDrawOrder() {
        final var tag = new CompoundTag();
        tag.putInt("Base", 1);
        final var patterns = new ListTag();
        for (final String code : List.of("bs", "ld", "lud", "rd", "rud", "unknown", "flw")) {
            final var layer = new CompoundTag();
            layer.putString("Pattern", code);
            layer.putInt("Color", 15);
            patterns.add(layer);
        }
        tag.put("Patterns", patterns);
        final var original = tag.copy();
        final var appearance = BedrockShieldPatterns.read(tag);
        assertEquals(7, appearance.layers().size());
        assertEquals(List.of("base", "stripe_bottom", "diagonal_up_left", "diagonal_left",
                "diagonal_right", "diagonal_up_right", "base"), appearance.layers().stream().map(BedrockShieldPatterns.Layer::texture).toList());
        final var atlas = BedrockShieldAtlas.build(_ -> new BufferedImage(2, 3, BufferedImage.TYPE_INT_ARGB));
        final var draw = appearance.draw(atlas);
        assertEquals(7, draw.layers().size());
        assertEquals(176 / 255F, draw.layers().getFirst().red());
        assertEquals(46 / 255F, draw.layers().getFirst().green());
        assertEquals(38 / 255F, draw.layers().getFirst().blue());
        assertEquals(240 / 255F, draw.layers().get(1).red());
        final var stripe = atlas.sprites().get("stripe_bottom");
        assertEquals(stripe.offsetU(), draw.layers().get(1).offsetU());
        assertEquals(stripe.scaleV(), draw.layers().get(1).scaleV());
        assertEquals(original, tag);
    }

    @Test
    void clearsAppearanceWhenTheSameShieldReceivesThePlainSnapshot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!Items.SHIELD.builtInRegistryHolder().areComponentsBound()) {
            Items.SHIELD.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        }
        final var stack = new ItemStack(Items.SHIELD);
        final var source = new CompoundTag();
        source.putInt("Base", 1);
        final var snapshot = new CompoundTag();
        snapshot.putInt("version", 3);
        snapshot.put("user_data", source);
        final var data = new CompoundTag();
        data.putString(ItemDataRewriter.BEDROCK_IDENTIFIER_TAG, "minecraft:shield");
        data.put(ItemDataRewriter.BEDROCK_STACK_TAG, snapshot);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        assertTrue(BedrockShieldPatterns.get(stack).patterned());
        source.remove("Base");
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        assertFalse(BedrockShieldPatterns.get(stack).patterned());
        source.putInt("Base", -1);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        assertEquals(0xF0F0F0, BedrockShieldPatterns.get(stack).layers().getFirst().rgb());
        data.putString(ItemDataRewriter.BEDROCK_IDENTIFIER_TAG, "minecraft:stone");
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        assertFalse(BedrockShieldPatterns.get(stack).patterned());
        BedrockShieldPatterns.clear();
    }

    @Test
    void preservesSpriteDimensionsAndExtrudesEdgesWithoutAllocatingAnAtlasForMissingBase() {
        final var base = new BufferedImage(2, 1, BufferedImage.TYPE_INT_ARGB);
        base.setRGB(0, 0, 0xFF123456);
        base.setRGB(1, 0, 0xFFABCDEF);
        final var stripe = new BufferedImage(3, 2, BufferedImage.TYPE_INT_ARGB);
        stripe.setRGB(2, 1, 0x80335577);
        final var atlas = BedrockShieldAtlas.build(path -> path.endsWith("/base") ? base : path.endsWith("/stripe_bottom") ? stripe : null);
        assertNotNull(atlas);
        final var uv = atlas.sprites().get("base");
        final int x = Math.round(uv.offsetU() * atlas.image().getWidth());
        final int y = Math.round(uv.offsetV() * atlas.image().getHeight());
        assertEquals(base.getWidth(), Math.round(uv.scaleU() * atlas.image().getWidth()));
        assertEquals(base.getHeight(), Math.round(uv.scaleV() * atlas.image().getHeight()));
        assertEquals(0xFF123456, atlas.image().getRGB(x - 1, y - 1));
        assertEquals(0xFFABCDEF, atlas.image().getRGB(x + 2, y + 1));
        assertNull(BedrockShieldAtlas.build(path -> path.endsWith("/stripe_bottom") ? stripe : null));
    }

}
