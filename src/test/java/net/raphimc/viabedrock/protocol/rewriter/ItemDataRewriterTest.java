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
import com.viaversion.nbt.stringified.SNBT;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.viaversion.api.minecraft.data.StructuredData;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.minecraft.item.data.BlockStateProperties;
import com.viaversion.viaversion.api.minecraft.item.data.Enchantments;
import com.viaversion.viaversion.api.minecraft.item.data.EnumTypes;
import com.viaversion.viaversion.api.minecraft.item.data.FireworkExplosion;
import com.viaversion.viaversion.api.minecraft.item.data.Fireworks;
import com.viaversion.viaversion.api.minecraft.item.data.PotionContents;
import com.viaversion.viaversion.api.minecraft.item.data.PotionEffect;
import com.viaversion.viaversion.api.minecraft.item.data.SuspiciousStewEffect;
import com.viaversion.viaversion.api.minecraft.item.data.WritableBook;
import com.viaversion.viaversion.api.minecraft.item.data.WrittenBook;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.libs.gson.JsonParser;
import net.raphimc.viabedrock.ComponentFixtures;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.Enchant_Type;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.fail;

class ItemDataRewriterTest {

    @Test
    void shulkerTooltipKeepsSparseContentsAndSkipsMissingOrInvalidSlots() throws Exception {
        final var items = new ListTag<>(CompoundTag.class);
        for (final int slot : new int[]{26, 27, 1, 0}) {
            final var saved = new CompoundTag();
            saved.putByte("Slot", (byte) slot);
            items.add(saved);
        }
        items.add(new CompoundTag());
        final var tag = new CompoundTag();
        tag.put("Items", items);
        final var original = tag.copy();
        final var box = new StructuredItem(5, 1, ComponentFixtures.components());
        final var first = new StructuredItem(6, 12, ComponentFixtures.components());
        final var last = new StructuredItem(7, 3, ComponentFixtures.components());

        ItemDataRewriter.handleShulkerBox(tag, box, entry -> switch (entry.getByte("Slot", (byte) -1)) {
            case 26 -> last;
            case 1 -> null;
            case 0 -> first;
            default -> throw new AssertionError("Unexpected item outside the box");
        });

        final Item[] contents = box.dataContainer().get(VersionedTypes.V26_4.structuredDataKeys().container);
        assertEquals(12, contents[0].amount());
        assertNull(contents[1]);
        assertNull(contents[25]);
        assertEquals(7, contents[26].identifier());
        assertEquals(original, tag);
    }

    @Test
    void booksStoreEnchantmentsWhileEquipmentAppliesThem() throws Exception {
        final CompoundTag tag = SNBT.deserializeCompoundTag("{ench:[{id:9s,lvl:3s}]}");
        final var expected = new Enchantments(true);
        expected.add(0, 3);

        try (var mappings = new MappingOverrides()) {
            mappings.set("bedrockToJavaEnchantments", Map.of(Enchant_Type.Sharpness, "minecraft:sharpness"));
            mappings.set("javaRegistries", SNBT.deserializeCompoundTag("{'minecraft:enchantment':{'minecraft:sharpness':{}}}"));

            final var book = new StructuredItem(1, 1, ComponentFixtures.components());
            ItemDataRewriter.handleItem(null, "minecraft:enchanted_book", new BedrockItem(531, (short) 0, (byte) 1, tag), tag, book);
            assertEquals(expected, book.dataContainer().get(StructuredDataKey.STORED_ENCHANTMENTS1_21_5));
            assertNull(book.dataContainer().get(StructuredDataKey.ENCHANTMENTS1_21_5));

            final var sword = new StructuredItem(2, 1, ComponentFixtures.components());
            ItemDataRewriter.handleItem(null, "minecraft:diamond_sword", new BedrockItem(2, (short) 0, (byte) 1, tag), tag, sword);
            assertEquals(expected, sword.dataContainer().get(StructuredDataKey.ENCHANTMENTS1_21_5));
            assertNull(sword.dataContainer().get(StructuredDataKey.STORED_ENCHANTMENTS1_21_5));
        }
    }

    @Test
    void inventoryPotsKeepTheFrontPatternAfterPlainAndUnknownSides() throws Exception {
        final CompoundTag tag = SNBT.deserializeCompoundTag("{sherds:['minecraft:angler_pottery_sherd','minecraft:brick','pack:missing','minecraft:heart_pottery_sherd','minecraft:brick']}");
        try (var mappings = new MappingOverrides()) {
            mappings.set("bedrockToJavaMetaItems", Map.of());
            mappings.set("javaItems", ImmutableBiMap.of("minecraft:angler_pottery_sherd", 7, "minecraft:brick", 8, "minecraft:heart_pottery_sherd", 9));
            final var pot = new StructuredItem(1, 1, ComponentFixtures.components());
            ItemDataRewriter.handleItem(null, "minecraft:decorated_pot", new BedrockItem(-551, (short) 0, (byte) 1, tag), tag, pot);

            final var decorations = pot.dataContainer().get(VersionedTypes.V26_4.structuredDataKeys().potDecorations);
            assertEquals(7, decorations.back().identifier());
            assertNull(decorations.left());
            assertNull(decorations.right());
            assertEquals(9, decorations.front().identifier());
        }
    }

    @Test
    void loadedAmmunitionPassesItsCompleteStackThroughTheItemConverter() {
        for (String ammunition : new String[]{"minecraft:arrow", "minecraft:firework_rocket"}) {
            final CompoundTag charged = new CompoundTag();
            charged.putString("Name", ammunition);
            charged.putByte("Count", (byte) 1);
            charged.putShort("Damage", (short) 15);
            final CompoundTag nested = new CompoundTag();
            nested.putByte("Flight", (byte) 3);
            charged.put("tag", nested);
            final CompoundTag tag = new CompoundTag();
            tag.put("chargedItem", charged);
            final CompoundTag before = tag.copy();
            final StructuredData<?> component = ammunition.equals("minecraft:arrow")
                    ? StructuredData.of(StructuredDataKey.POTION_CONTENTS1_21_2,
                            new PotionContents(14, null, new PotionEffect[0]), 1)
                    : StructuredData.of(StructuredDataKey.FIREWORKS, new Fireworks(3, new FireworkExplosion[0]), 2);
            final StructuredDataContainer data = new StructuredDataContainer(new StructuredData<?>[]{component});
            final Item converted = new StructuredItem(17, 1, data);
            final Item[] projectiles = ItemDataRewriter.chargedProjectiles(tag, input -> {
                assertSame(charged, input);
                assertEquals(15, input.getShort("Damage"));
                assertSame(nested, input.getCompoundTag("tag"));
                return converted;
            });
            assertEquals(1, projectiles.length);
            assertSame(converted, projectiles[0]);
            assertSame(data, projectiles[0].dataContainer());
            assertEquals(before, tag);
            tag.remove("chargedItem");
            assertEquals(0, ItemDataRewriter.chargedProjectiles(tag, input -> converted).length);
        }
    }

    @Test
    void invalidChargesAndMissingMappingsProduceNoProjectiles() {
        final Function<CompoundTag, Item> unexpected = input -> {
            fail("An invalid charge must not reach the nested item converter");
            return null;
        };
        assertEquals(0, ItemDataRewriter.chargedProjectiles(null, unexpected).length);
        final CompoundTag tag = new CompoundTag();
        assertEquals(0, ItemDataRewriter.chargedProjectiles(tag, unexpected).length);
        tag.putString("chargedItem", "invalid");
        assertEquals(0, ItemDataRewriter.chargedProjectiles(tag, unexpected).length);
        final CompoundTag charged = new CompoundTag();
        tag.put("chargedItem", charged);
        charged.putString("Name", "minecraft:arrow");
        assertEquals(0, ItemDataRewriter.chargedProjectiles(tag, unexpected).length);
        charged.putByte("Count", (byte) 1);
        charged.putString("Name", "minecraft:crossbow");
        charged.put("tag", tag.copy());
        assertEquals(0, ItemDataRewriter.chargedProjectiles(tag, unexpected).length);
        charged.putString("Name", "minecraft:arrow");
        assertEquals(0, ItemDataRewriter.chargedProjectiles(tag, input -> null).length);
        assertEquals(0, ItemDataRewriter.chargedProjectiles(tag, input -> StructuredItem.empty()).length);
    }

    @Test
    void convertsMappedPotionAndCustomEffectsToJavaComponents() {
        final CompoundTag override = new CompoundTag();
        override.putString("Potion", "minecraft:long_night_vision");
        override.putInt("CustomPotionColor", 4013879);
        final CompoundTag wither = new CompoundTag();
        wither.putString("id", "minecraft:wither");
        wither.putInt("amplifier", 1);
        wither.putInt("duration", 800);
        final ListTag<CompoundTag> effects = new ListTag<>(CompoundTag.class);
        effects.add(wither);
        override.put("custom_potion_effects", effects);

        final PotionContents result = ItemDataRewriter.potionContents(override);

        assertNotNull(result);
        assertEquals(5, result.potion());
        assertEquals(4013879, result.customColor());
        assertEquals(1, result.customEffects().length);
        assertEquals(19, result.customEffects()[0].effect());
        assertEquals(1, result.customEffects()[0].effectData().amplifier());
        assertEquals(800, result.customEffects()[0].effectData().duration());
    }

    @Test
    void translatesTrialAndFreezingPotionVariantsFromNativeAuxiliaryValuesForEveryContainerAndArrow() throws Exception {
        try (var input = new InputStreamReader(ItemDataRewriterTest.class.getResourceAsStream(
                "/assets/viabedrock/data/custom/item_mappings.json"), StandardCharsets.UTF_8)) {
            final var mappings = JsonParser.parseReader(input).getAsJsonObject();
            for (final String item : new String[]{"minecraft:potion", "minecraft:splash_potion",
                "minecraft:lingering_potion", "minecraft:arrow"}) {
                final var metas = mappings.getAsJsonObject(item).getAsJsonObject("meta");
                for (int nativePotion = 43; nativePotion <= 48; nativePotion++) {
                    final int auxiliary = nativePotion + (item.equals("minecraft:arrow") ? 1 : 0);
                    final var override = SNBT.deserializeCompoundTag(metas.getAsJsonObject(Integer.toString(auxiliary))
                            .get("java_tag").getAsString());
                    final PotionContents result = ItemDataRewriter.potionContents(override);
                    assertNotNull(result);
                    assertEquals(nativePotion - 1, result.potion());
                    assertEquals(0, result.customEffects().length);
                }
            }
        }
    }

    @Test
    void stewKeepsBedrockDurationsAndSkipsUnknownVariants() throws Exception {
        final SuspiciousStewEffect blindness = stewEffect(11);
        assertEquals("minecraft:blindness", EnumTypes.MOB_EFFECT.keys()[blindness.mobEffect()].toString());
        assertEquals(140, blindness.duration());
        final SuspiciousStewEffect saturation = stewEffect(5);
        assertEquals("minecraft:saturation", EnumTypes.MOB_EFFECT.keys()[saturation.mobEffect()].toString());
        assertEquals(6, saturation.duration());
        assertNull(stewEffect(13));
        assertNull(stewEffect(Short.MAX_VALUE));
    }

    private static SuspiciousStewEffect stewEffect(final int data) throws ReflectiveOperationException {
        final var item = new StructuredItem(1, 1, ComponentFixtures.components());
        ItemDataRewriter.handleItem(null, "minecraft:suspicious_stew", new BedrockItem(602, (short) data, (byte) 1), null, item);
        final var effects = item.dataContainer().get(StructuredDataKey.SUSPICIOUS_STEW_EFFECTS);
        return effects == null ? null : effects[0];
    }

    @Test
    void nativeOminousBottleLevelsReachTheirJavaComponentWithoutNbtOverrides() throws Exception {
        final var data = ComponentFixtures.components();
        final Item javaItem = new StructuredItem(1, 1, data);
        for (short amplifier = 0; amplifier <= 4; amplifier++) {
            final BedrockItem nativeItem = new BedrockItem(500, amplifier, (byte) 1, null);
            ItemDataRewriter.handleItem(null, "minecraft:ominous_bottle", nativeItem, null, javaItem);
            assertEquals((int) amplifier, data.get(StructuredDataKey.OMINOUS_BOTTLE_AMPLIFIER));
            assertEquals(amplifier, nativeItem.data());
        }
        final BedrockItem invalid = new BedrockItem(500, (short) 5, (byte) 1, null);
        ItemDataRewriter.handleItem(null, "minecraft:ominous_bottle", invalid, null, javaItem);
        assertEquals(4, data.get(StructuredDataKey.OMINOUS_BOTTLE_AMPLIFIER));
    }

    @Test
    void convertsMappedBlockStateValuesWithoutMutatingSource() {
        final CompoundTag blockState = new CompoundTag();
        blockState.putInt("level", 10);
        blockState.putString("facing", "north");

        final BlockStateProperties result = ItemDataRewriter.blockStateProperties(blockState);

        assertNotNull(result);
        assertEquals("10", result.properties().get("level"));
        assertEquals("north", result.properties().get("facing"));
        assertEquals(10, blockState.getInt("level"));
        assertNull(ItemDataRewriter.blockStateProperties(new CompoundTag()));
    }

    @Test
    void goatHornUsesTheNegotiatedInstrumentRegistryAndOmitsUnknownInstruments() throws ReflectiveOperationException {
        final var registries = new CompoundTag();
        final var instruments = new CompoundTag();
        instruments.put("minecraft:ponder_goat_horn", new CompoundTag());
        instruments.put("minecraft:sing_goat_horn", new CompoundTag());
        registries.put("minecraft:instrument", instruments);

        final var override = new CompoundTag();
        override.putString("instrument", "minecraft:sing_goat_horn");
        final var sing = ComponentFixtures.components();
        ItemDataRewriter.applyJavaOverride(override, sing, registries);
        assertEquals(1, sing.get(StructuredDataKey.INSTRUMENT26_3).id());

        override.putString("instrument", "minecraft:missing");
        final var unknown = ComponentFixtures.components();
        ItemDataRewriter.applyJavaOverride(override, unknown, registries);
        assertNull(unknown.get(StructuredDataKey.INSTRUMENT26_3));
    }

    @Test
    void bookTextFitsJavaWithoutSplittingCharactersOrChangingTheOriginal() {
        final CompoundTag tag = new CompoundTag();
        final CompoundTag first = new CompoundTag();
        final CompoundTag second = new CompoundTag();
        final String page = "x".repeat(1023);
        final String title = "A".repeat(31);
        first.putString("text", page + "🐈");
        second.putString("text", page + "z");
        tag.put("pages", new ListTag<>(List.of(first, second)));
        tag.putString("title", title + "🐈");
        final CompoundTag original = tag.copy();

        final WritableBook writable = ItemDataRewriter.writableBook(tag, Function.identity());
        assertEquals(page, writable.pages()[0].raw());
        assertEquals(page + "z", writable.pages()[1].raw());
        assertEquals(title, ItemDataRewriter.writtenBook(tag, Function.identity()).title().raw());
        assertEquals(original, tag);

        tag.putString("title", title + "Z");
        first.putString("text", page + "xy");
        assertEquals(title + "Z", ItemDataRewriter.writtenBook(tag, Function.identity()).title().raw());
        assertEquals(page + "x", ItemDataRewriter.writableBook(tag, Function.identity()).pages()[0].raw());
    }

    @Test
    void signedAndEditablePagesResolveRawMessagesWithoutChangingTheStoredBook() {
        final CompoundTag first = new CompoundTag();
        first.putString("text", """
                {"rawtext":[{"rawtext":[{"text":"Fresh "},{"translate":"item.apple.name"}]}]}
                """);
        first.putString("filteredText", """
                {"rawtext":[{"translate":"item.apple.name"}]}
                """);
        final CompoundTag second = new CompoundTag();
        second.putString("text", "{unfinished");
        second.putString("filteredText", "");
        final CompoundTag tag = new CompoundTag();
        tag.put("pages", new ListTag<>(List.of(first, second)));
        final CompoundTag original = tag.copy();
        final Function<String, String> translator = Map.of("item.apple.name", "Apple")::get;

        final WritableBook writable = ItemDataRewriter.writableBook(tag, translator);
        assertEquals("Fresh Apple", writable.pages()[0].raw());
        assertEquals("Apple", writable.pages()[0].filtered());
        assertEquals("{unfinished", writable.pages()[1].raw());
        assertEquals("", writable.pages()[1].filtered());
        final WrittenBook signed = ItemDataRewriter.writtenBook(tag, translator);
        assertEquals(TextUtil.stringToNbt("Fresh Apple"), signed.pages()[0].raw());
        assertEquals(TextUtil.stringToNbt("Apple"), signed.pages()[0].filtered());
        assertEquals(original, tag);
    }

    @Test
    void preservesBookPageOrderAndSignedMetadata() {
        final CompoundTag tag = new CompoundTag();
        final ListTag<CompoundTag> pages = new ListTag<>(CompoundTag.class);
        final CompoundTag first = new CompoundTag();
        first.putString("text", "First page");
        pages.add(first);
        final CompoundTag second = new CompoundTag();
        second.putString("text", "Second page");
        pages.add(second);
        tag.put("pages", pages);
        tag.putString("title", "Field notes");
        tag.putString("author", "Alex");
        tag.putInt("generation", 2);

        final WritableBook writable = ItemDataRewriter.writableBook(tag, Function.identity());
        final WrittenBook written = ItemDataRewriter.writtenBook(tag, Function.identity());

        assertEquals("First page", writable.pages()[0].raw());
        assertEquals("Second page", writable.pages()[1].raw());
        assertEquals("Field notes", written.title().raw());
        assertEquals("Alex", written.author());
        assertEquals(2, written.generation());
        assertEquals(2, written.pages().length);
        assertNotNull(written.pages()[0].raw());
    }

}
