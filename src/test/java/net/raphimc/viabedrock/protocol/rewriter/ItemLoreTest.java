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
import com.viaversion.nbt.tag.IntTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.nbt.tag.Tag;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.libs.mcstructs.text.TextComponent;
import com.viaversion.viaversion.libs.mcstructs.text.utils.TextUtils;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.ComponentFixtures;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemLoreTest {

    @Test
    void embeddedLineBreaksCannotOverflowTheJavaLoreComponent() throws Exception {
        final CompoundTag display = new CompoundTag();
        final ListTag<StringTag> entries = new ListTag<>(StringTag.class);
        for (int i = 0; i < 15; i++) {
            entries.add(new StringTag("a\n".repeat(15) + "b"));
        }
        entries.add(new StringTag("c\n".repeat(15) + "last visible\nextra"));
        display.put("Lore", entries);
        final var original = display.copy();
        final var buffer = Unpooled.buffer();
        try {
            StructuredDataKey.LORE.type().write(buffer, ItemDataRewriter.itemLore(display));
            final Tag[] decoded = StructuredDataKey.LORE.type().read(buffer);
            assertEquals(256, decoded.length);
            assertEquals("a", component(decoded[0]).asUnformattedString());
            assertEquals("last visible", component(decoded[255]).asUnformattedString());
            assertEquals(original, display);
        } finally {
            buffer.release();
        }
    }

    @Test
    void restrictionNoticesFollowTheAuthoredLoreAndFitTheJavaWireLimit() throws Exception {
        final var data = ComponentFixtures.components();
        final Tag authored = new StringTag("An authored clue");
        final Tag[] lore = new Tag[254];
        Arrays.fill(lore, authored);
        data.set(StructuredDataKey.LORE, lore);

        ItemRewriter.appendJavaRestrictions(data, List.of("§f:hollow_star: Backpack only", "Retained"));
        final Tag[] visible = data.get(StructuredDataKey.LORE);
        assertEquals(256, visible.length);
        assertEquals(authored, visible[253]);
        assertEquals("☆ Backpack only", component(visible[254]).asUnformattedString());
        assertEquals("Retained", component(visible[255]).asUnformattedString());

        // Preserve the full authored text if only part of the warning would fit.
        final Tag[] longLore = Arrays.copyOf(visible, 255);
        data.set(StructuredDataKey.LORE, longLore);
        ItemRewriter.appendJavaRestrictions(data, List.of("§f:solid_star: Fixed slot", "    - move"));
        assertArrayEquals(longLore, data.get(StructuredDataKey.LORE));
    }

    @Test
    void preservesEntryOrderBlankLinesAndEmbeddedLfThroughJavaWireData() throws Exception {
        final var display = new CompoundTag();
        final var entries = new ListTag<>(List.of(new StringTag("first\n\nlast\n"), new StringTag(""), new StringTag("next")));
        display.put("Lore", entries);
        final var before = display.copy();
        final Tag[] lines = ItemDataRewriter.itemLore(display);
        assertEquals(List.of("first", "", "last", "", "", "next"), texts(lines));
        assertEquals(before, display);
        final var buffer = Unpooled.buffer();
        try {
            StructuredDataKey.LORE.type().write(buffer, lines);
            final var decoded = StructuredDataKey.LORE.type().read(buffer);
            assertArrayEquals(lines, decoded);
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void carriesFormattingAcrossLfAndResetsItForEachNativeEntry() {
        final var display = new CompoundTag();
        display.put("Lore", new ListTag<>(List.of(new StringTag("§c§lfirst\nsecond"), new StringTag("third"))));
        final Tag[] lines = ItemDataRewriter.itemLore(display);
        for (int index = 0; index < lines.length; index++) {
            final var parts = new ArrayList<TextComponent>();
            TextUtils.iterateAll(component(lines[index]), part -> {
                if (!part.asSingleString().isEmpty()) {
                    parts.add(part);
                }
            });
            assertEquals(1, parts.size());
            final var style = parts.getFirst().getStyle();
            assertEquals(index < 2 ? 0xFF5555 : 0xAA00AA, style.getColor().getRgbValue());
            assertTrue(style.isItalic());
            assertEquals(index < 2, style.isBold());
        }
    }

    @Test
    void retainsWrongTypedMembersAsBlankLinesAndDistinguishesAbsentLore() {
        final var display = new CompoundTag();
        assertNull(ItemDataRewriter.itemLore(display));
        display.putString("Lore", "invalid");
        assertNull(ItemDataRewriter.itemLore(display));
        display.put("Lore", new ListTag<>(StringTag.class));
        assertEquals(0, ItemDataRewriter.itemLore(display).length);
        display.put("Lore", new ListTag<>(List.of(new IntTag(7), new IntTag(9))));
        assertEquals(List.of("", ""), texts(ItemDataRewriter.itemLore(display)));
    }

    @Test
    void resolvesNativeFireworkRawTextAndKeepsOrdinaryJsonLiteral() {
        final var display = new CompoundTag();
        display.put("Lore", new ListTag<>(List.of(
                new StringTag("{\"rawtext\":[{\"translate\":\"item.fireworks.flight\",\"with\":[\"3\"]},{\"text\":\"\\nBlue\"}]}"),
                new StringTag("{\"text\":\"literal\"}"), new StringTag("{malformed"))));
        final Tag[] lines = ItemDataRewriter.itemLore(display,
                key -> key.equals("item.fireworks.flight") ? "Flight Duration: %s" : key);
        assertEquals(List.of("Flight Duration: 3", "Blue", "{\"text\":\"literal\"}", "{malformed"), texts(lines));
    }

    private static TextComponent component(final Tag tag) {
        return ProtocolConstants.JAVA_TEXT_COMPONENT_SERIALIZER.deserializeNbtTree(tag);
    }

    private static List<String> texts(final Tag[] lines) {
        final var result = new ArrayList<String>();
        for (final var line : lines) {
            result.add(component(line).asUnformattedString());
        }
        return result;
    }

}
