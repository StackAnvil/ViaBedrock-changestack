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

import com.viaversion.nbt.tag.CompoundTag;
import org.junit.jupiter.api.Test;
import net.raphimc.viabedrock.protocol.model.ItemAirUseProperties;
import net.raphimc.viabedrock.protocol.model.ItemAnimationData;
import net.raphimc.viabedrock.protocol.model.ItemShooterProperties;
import net.raphimc.viabedrock.api.model.NativeItemStackData;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ItemIdentityTest {

    private static final NativeItemStackData STACK = NativeItemStackData.fromItem(new BedrockItem(1));

    @Test
    void preservesUnrelatedCustomDataAndDoesNotMutateSharedMappings() {
        final CompoundTag original = new CompoundTag();
        final CompoundTag nested = new CompoundTag();
        nested.putInt("value", 17);
        original.put("nested", nested);
        original.putInt("viabedrock:creative_entry", 23);
        original.putString(ItemDataRewriter.BEDROCK_IDENTIFIER_TAG, "old");
        final String identifier = "probe:custom_item";
        final CompoundTag result = ItemDataRewriter.withBedrockItemData(original, identifier, new ItemAnimationData(1440000, List.of("probe:tag"), 13, null, false), STACK);
        assertEquals(identifier, result.getString(ItemDataRewriter.BEDROCK_IDENTIFIER_TAG));
        assertEquals(1440000, result.getInt(ItemDataRewriter.BEDROCK_USE_DURATION_TAG));
        assertFalse(original.contains(ItemDataRewriter.BEDROCK_USE_DURATION_TAG));
        assertFalse(original.contains(ItemDataRewriter.BEDROCK_ANIMATION_TAG));
        assertEquals(13, result.getCompoundTag(ItemDataRewriter.BEDROCK_ANIMATION_TAG).getInt("swing_duration_ticks"));
        assertFalse(ItemDataRewriter.withBedrockItemData(result, identifier, ItemAnimationData.EMPTY, STACK)
                .contains(ItemDataRewriter.BEDROCK_ANIMATION_TAG));
        assertFalse(ItemDataRewriter.withBedrockItemData(result, identifier, ItemAnimationData.EMPTY, STACK)
                .contains(ItemDataRewriter.BEDROCK_USE_DURATION_TAG));
        assertEquals(original.getInt("viabedrock:creative_entry"), result.getInt("viabedrock:creative_entry"));
        assertEquals(nested, result.getCompoundTag("nested"));
        result.getCompoundTag("nested").putInt("value", 99);
        assertEquals(17, nested.getInt("value"));
        assertNotEquals(identifier, original.getString(ItemDataRewriter.BEDROCK_IDENTIFIER_TAG));
    }

    @Test
    void standaloneUseModifiersTravelWithTheStackEvenWithoutCompiledProperties() {
        final CompoundTag modifiers = new CompoundTag();
        modifiers.putFloat("use_duration", 0.15F);
        modifiers.putFloat("movement_modifier", 1F);
        final CompoundTag components = new CompoundTag();
        components.put("minecraft:use_modifiers", modifiers);
        final var airUse = ItemAirUseProperties.NONE.withComponentData(components, true);
        final var timed = ItemDataRewriter.withBedrockItemData(null, "probe:timed", ItemAnimationData.EMPTY, STACK, airUse);
        assertTrue(timed.getBoolean(ItemDataRewriter.BEDROCK_AIR_USE_TAG));
        assertEquals(3, timed.getInt(ItemDataRewriter.BEDROCK_TIMED_USE_TAG));
        final var ordinary = ItemDataRewriter.withBedrockItemData(timed, "probe:ordinary", ItemAnimationData.EMPTY, STACK);
        assertFalse(ordinary.contains(ItemDataRewriter.BEDROCK_TIMED_USE_TAG));
        assertFalse(ordinary.getBoolean(ItemDataRewriter.BEDROCK_AIR_USE_TAG));
    }

    @Test
    void emptyCreativeProjectileDoesNotConsumeTheNextPress() {
        final var shooter = new ItemShooterProperties(true, List.of(new ItemShooterProperties.Ammunition("minecraft:arrow", true, true, false)));
        final var use = new ItemAirUseProperties(false, false, true, null, shooter);
        final var tag = new CompoundTag();
        final var projectile = new CompoundTag();
        projectile.putString("Name", "minecraft:arrow");
        projectile.putByte("Count", (byte) 1);
        tag.put("chargedItem", projectile);
        final var item = new BedrockItem(1, (short) 0, (byte) 1, tag);
        final var loaded = ItemDataRewriter.withBedrockItemData(null, "test:shooter", ItemAnimationData.EMPTY, NativeItemStackData.fromItem(item), use);
        projectile.putString("Name", "");
        projectile.putByte("Count", (byte) 0);
        final var empty = ItemDataRewriter.withBedrockItemData(loaded, "test:shooter", ItemAnimationData.EMPTY, NativeItemStackData.fromItem(item), use);
        assertTrue(loaded.getBoolean(ItemDataRewriter.BEDROCK_CHARGE_ON_DRAW_TAG));
        assertFalse(empty.getBoolean(ItemDataRewriter.BEDROCK_CHARGE_ON_DRAW_TAG));
        assertTrue(empty.getBoolean(ItemDataRewriter.BEDROCK_USE_RELEASE_TAG));
    }

    @Test
    void replacesAirContinuationMetadataWithoutMutatingThePreviousStack() {
        final CompoundTag projectile = ItemDataRewriter.withBedrockItemData(null, "probe:shared_carrier",
                ItemAnimationData.EMPTY, STACK, new ItemAirUseProperties(true, false, true, null, null));
        final CompoundTag ordinary = ItemDataRewriter.withBedrockItemData(projectile, "probe:shared_carrier",
                ItemAnimationData.EMPTY, STACK);
        assertTrue(projectile.getBoolean(ItemDataRewriter.BEDROCK_AIR_USE_TAG));
        assertTrue(projectile.getBoolean(ItemDataRewriter.BEDROCK_USE_RELEASE_TAG));
        assertFalse(ordinary.getBoolean(ItemDataRewriter.BEDROCK_USE_RELEASE_TAG));
        assertFalse(ordinary.getBoolean(ItemDataRewriter.BEDROCK_AIR_USE_TAG));
        assertTrue(ordinary.contains(ItemDataRewriter.BEDROCK_AIR_USE_TAG));
    }

    @Test
    void keepsDifferentNativeAliasesDistinctDespiteTheirSharedJavaMapping() {
        final String first = "minecraft:apple";
        final String second = "probe:apple";
        final CompoundTag a = ItemDataRewriter.withBedrockItemData(null, first, ItemAnimationData.EMPTY, STACK);
        final CompoundTag b = ItemDataRewriter.withBedrockItemData(null, second, ItemAnimationData.EMPTY, STACK);
        assertNotEquals(a, b);
        assertEquals(a, ItemDataRewriter.withBedrockItemData(a, first, ItemAnimationData.EMPTY, STACK));
        assertEquals(b, ItemDataRewriter.withBedrockItemData(a, second, ItemAnimationData.EMPTY, STACK));
    }

}
