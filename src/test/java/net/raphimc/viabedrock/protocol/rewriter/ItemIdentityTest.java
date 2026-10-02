/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.rewriter;

import com.viaversion.nbt.tag.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ItemIdentityTest {

    @Test
    void preservesUnrelatedCustomDataAndDoesNotMutateSharedMappings() {
        final CompoundTag original = new CompoundTag();
        final CompoundTag nested = new CompoundTag();
        nested.putInt("value", 17);
        original.put("nested", nested);
        original.putInt("viabedrock:creative_entry", 23);
        original.putString(ItemDataRewriter.BEDROCK_IDENTIFIER_TAG, "old");
        final String identifier = "probe:custom_item";
        final CompoundTag result = ItemDataRewriter.withBedrockIdentifier(original, identifier);
        assertEquals(identifier, result.getString(ItemDataRewriter.BEDROCK_IDENTIFIER_TAG));
        assertEquals(original.getInt("viabedrock:creative_entry"), result.getInt("viabedrock:creative_entry"));
        assertEquals(nested, result.getCompoundTag("nested"));
        result.getCompoundTag("nested").putInt("value", 99);
        assertEquals(17, nested.getInt("value"));
        assertNotEquals(identifier, original.getString(ItemDataRewriter.BEDROCK_IDENTIFIER_TAG));
    }

    @Test
    void keepsDifferentNativeAliasesDistinctDespiteTheirSharedJavaMapping() {
        final String first = "minecraft:apple";
        final String second = "probe:apple";
        final CompoundTag a = ItemDataRewriter.withBedrockIdentifier(null, first);
        final CompoundTag b = ItemDataRewriter.withBedrockIdentifier(null, second);
        assertNotEquals(a, b);
        assertEquals(a, ItemDataRewriter.withBedrockIdentifier(a, first));
        assertEquals(b, ItemDataRewriter.withBedrockIdentifier(a, second));
    }

}
