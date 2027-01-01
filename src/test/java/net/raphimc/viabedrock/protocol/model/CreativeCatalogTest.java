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
package net.raphimc.viabedrock.protocol.model;

import com.viaversion.nbt.tag.CompoundTag;
import net.raphimc.viabedrock.ComponentFixtures;
import net.raphimc.viabedrock.api.model.NativeItemStackData;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemVersion;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.CreativeItemCategory;
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.minecraft.item.data.BannerPatternLayer;
import com.viaversion.viaversion.api.minecraft.item.data.Enchantments;
import com.viaversion.viaversion.api.minecraft.item.data.FireworkExplosion;
import com.viaversion.viaversion.api.minecraft.item.data.Fireworks;
import com.viaversion.viaversion.api.minecraft.item.data.PotionContents;
import com.viaversion.viaversion.api.minecraft.item.data.PotionEffect;
import com.viaversion.viaversion.api.minecraft.item.data.SuspiciousStewEffect;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.raphimc.viabedrock.api.model.container.NativeItemStackMatcher;
import net.pistonmaster.stackanvil.inventory.RecipeCollection;
import net.raphimc.viabedrock.protocol.rewriter.ItemDataRewriter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CreativeCatalogTest {

    @Test
    void resolvesDistinctBedrockEntriesMappedToTheSameJavaItem() throws ReflectiveOperationException {
        final Item paper = javaItem(1);
        final CreativeCatalog catalog = new CreativeCatalog(List.of(), List.of(
                new CreativeCatalog.Entry(11, 0, new BedrockItem(100), paper, true, false),
                new CreativeCatalog.Entry(12, 0, new BedrockItem(101), paper, true, false)), new ItemRegistry(new ItemEntry[0]));

        assertEquals(100, catalog.creativeEntry(catalog.entries().get(0).javaItem()).bedrockItem().identifier());
        assertEquals(101, catalog.creativeEntry(catalog.entries().get(1).javaItem()).bedrockItem().identifier());
        assertEquals(11, catalog.creativeEntry(catalog.entries().get(0).javaItem()).netId());
        assertEquals(12, catalog.creativeEntry(catalog.entries().get(1).javaItem()).netId());
        assertEquals(11, catalog.entries().get(0).javaItem().dataContainer().get(StructuredDataKey.CUSTOM_DATA)
                .getInt("viabedrock:creative_entry"));
        assertNull(catalog.creativeEntry(paper));
        assertNull(catalog.creativeEntry(javaItem(2)));
    }

    @Test
    void reusedEntryIdRejectsStaleSelectionsAfterTheNativeStackChanges() throws ReflectiveOperationException {
        final ItemRegistry registry = new ItemRegistry(new ItemEntry[0]);
        final CreativeCatalog original = new CreativeCatalog(List.of(), List.of(markedPotion(31)), registry);
        final Item selection = original.entries().get(0).javaItem().copy();
        selection.setAmount(16);

        final CreativeCatalog refreshed = new CreativeCatalog(List.of(), List.of(markedPotion(31)), registry);
        assertEquals(11, refreshed.creativeEntry(selection).netId());
        final CreativeCatalog replaced = new CreativeCatalog(List.of(), List.of(markedPotion(43)), registry);
        assertNull(replaced.creativeEntry(selection));
    }

    private static CreativeCatalog.Entry markedPotion(final int variant) throws ReflectiveOperationException {
        final BedrockItem nativeItem = new BedrockItem(100, (short) variant, (byte) 1);
        final Item item = javaItem(3);
        final CompoundTag data = new CompoundTag();
        data.put(ItemDataRewriter.BEDROCK_STACK_TAG, NativeItemStackData.fromItem(nativeItem).toTag());
        item.dataContainer().set(StructuredDataKey.CUSTOM_DATA, data);
        return new CreativeCatalog.Entry(11, 0, nativeItem, item, false, true);
    }

    @Test
    void prefersCanonicalEntryForUntaggedJavaItems() throws ReflectiveOperationException {
        final Item mapped = javaItem(2);
        final CreativeCatalog catalog = new CreativeCatalog(List.of(), List.of(
                new CreativeCatalog.Entry(21, 0, new BedrockItem(200), mapped, true, false),
                new CreativeCatalog.Entry(22, 0, new BedrockItem(201), mapped, false, true)), new ItemRegistry(new ItemEntry[0]));

        assertEquals(201, catalog.creativeEntry(mapped).bedrockItem().identifier());
        assertEquals(22, catalog.creativeEntry(mapped).netId());
        assertEquals(200, catalog.creativeEntry(catalog.entries().get(0).javaItem()).bedrockItem().identifier());
        assertEquals(201, catalog.creativeEntry(catalog.entries().get(1).javaItem()).bedrockItem().identifier());
    }

    @Test
    void retainsPotionVariantIdentityThroughCreativeSelectionAndOwnedStacks() throws ReflectiveOperationException {
        final Item strength = javaItem(3);
        final Item oozing = javaItem(3);
        strength.dataContainer().set(StructuredDataKey.POTION_CONTENTS1_21_2,
                new PotionContents(30, null,
                        new PotionEffect[0]));
        oozing.dataContainer().set(StructuredDataKey.POTION_CONTENTS1_21_2,
                new PotionContents(42, null,
                        new PotionEffect[0]));
        final BedrockItem nativeStrength = new BedrockItem(100, (short) 31, (byte) 1, null);
        final BedrockItem nativeOozing = new BedrockItem(100, (short) 43, (byte) 1, null);
        final CreativeCatalog catalog = new CreativeCatalog(List.of(), List.of(
                new CreativeCatalog.Entry(11, 0, nativeStrength, strength, false, true),
                new CreativeCatalog.Entry(12, 0, nativeOozing, oozing, false, true)), new ItemRegistry(new ItemEntry[0]));
        assertEquals(11, catalog.creativeEntry(strength.copy()).netId());
        assertEquals(12, catalog.creativeEntry(oozing.copy()).netId());
        assertNull(catalog.creativeEntry(javaItem(3)));
        final Item owned = javaItem(3);
        final var context = new CompoundTag();
        context.put(ItemDataRewriter.BEDROCK_STACK_TAG,
                NativeItemStackData.fromItem(nativeStrength).toTag());
        owned.dataContainer().set(StructuredDataKey.CUSTOM_DATA, context);
        assertEquals(11, catalog.creativeEntry(owned).netId());
    }

    @Test
    void separatesPlainAndPatternedBannersForUnmarkedJavaRequests() throws ReflectiveOperationException {
        final Item plain = javaItem(5);
        plain.dataContainer().set(StructuredDataKey.BANNER_PATTERNS, new BannerPatternLayer[0]);
        final Item patterned = javaItem(5);
        patterned.dataContainer().set(StructuredDataKey.BANNER_PATTERNS, new BannerPatternLayer[]{
            new BannerPatternLayer(Holder.of(4), 9), new BannerPatternLayer(Holder.of(2), 15)
        });
        final CreativeCatalog catalog = variants(plain, patterned);

        final Item requested = javaItem(5);
        assertEquals(11, catalog.creativeEntry(requested).netId());
        requested.dataContainer().set(StructuredDataKey.BANNER_PATTERNS, new BannerPatternLayer[]{
            new BannerPatternLayer(Holder.of(4), 9), new BannerPatternLayer(Holder.of(2), 15)
        });
        assertEquals(12, catalog.creativeEntry(requested).netId());
        requested.dataContainer().set(StructuredDataKey.BANNER_PATTERNS, new BannerPatternLayer[]{
            new BannerPatternLayer(Holder.of(4), 9), new BannerPatternLayer(Holder.of(2), 8)
        });
        assertNull(catalog.creativeEntry(requested));
    }

    @Test
    void matchesJavaStewRecipesAndKeepsTheChosenBedrockFlower() throws ReflectiveOperationException {
        final var catalog = new CreativeCatalog(List.of(), List.of(stew(11, 3), stew(12, 11), stew(13, 5), stew(14, 12)),
                new ItemRegistry(new ItemEntry[0]));
        final Item javaStew = javaItem(5);
        // Java 26.4.1 azure bluet and dandelion recipes.
        javaStew.dataContainer().set(StructuredDataKey.SUSPICIOUS_STEW_EFFECTS, new SuspiciousStewEffect[]{new SuspiciousStewEffect(14, 220)});
        assertEquals(11, catalog.creativeEntry(javaStew).netId());
        javaStew.dataContainer().set(StructuredDataKey.SUSPICIOUS_STEW_EFFECTS, new SuspiciousStewEffect[]{new SuspiciousStewEffect(22, 7)});
        assertEquals(13, catalog.creativeEntry(javaStew).netId());
        javaStew.dataContainer().set(StructuredDataKey.SUSPICIOUS_STEW_EFFECTS, new SuspiciousStewEffect[]{new SuspiciousStewEffect(14, 219)});
        assertNull(catalog.creativeEntry(javaStew));
        assertEquals(12, catalog.creativeEntry(catalog.entries().get(1).javaItem()).netId());
    }

    private static CreativeCatalog.Entry stew(final int netId, final int data) throws ReflectiveOperationException {
        final Item java = javaItem(5);
        final var nativeItem = new BedrockItem(602, (short) data, (byte) 1);
        ItemDataRewriter.handleItem(null, "minecraft:suspicious_stew", nativeItem, null, java);
        return new CreativeCatalog.Entry(netId, 0, nativeItem, java, false, true);
    }

    @Test
    void matchesUnmarkedJavaHornsByInstrument() throws ReflectiveOperationException {
        final Item ponder = javaItem(5);
        ponder.dataContainer().set(StructuredDataKey.INSTRUMENT26_3, Holder.of(0));
        final Item sing = javaItem(5);
        sing.dataContainer().set(StructuredDataKey.INSTRUMENT26_3, Holder.of(1));
        final var catalog = variants(ponder, sing);

        final Item requested = javaItem(5);
        requested.dataContainer().set(StructuredDataKey.INSTRUMENT26_3, Holder.of(1));
        assertEquals(12, catalog.creativeEntry(requested).netId());
        requested.dataContainer().set(StructuredDataKey.INSTRUMENT26_3, Holder.of(2));
        assertNull(catalog.creativeEntry(requested));
    }

    @Test
    void matchesStoredBookLevelsWithoutCatalogMarkers() throws ReflectiveOperationException {
        final var catalog = variants(enchantedBook(2), enchantedBook(4));
        assertEquals(12, catalog.creativeEntry(enchantedBook(4)).netId());
        assertNull(catalog.creativeEntry(enchantedBook(3)));
        assertNull(catalog.creativeEntry(javaItem(5)));
    }

    @Test
    void omittedBottleAmplifierSelectsOnlyTheFirstPotency() throws ReflectiveOperationException {
        final Item first = javaItem(5);
        first.dataContainer().set(StructuredDataKey.OMINOUS_BOTTLE_AMPLIFIER, 0);
        final Item last = javaItem(5);
        last.dataContainer().set(StructuredDataKey.OMINOUS_BOTTLE_AMPLIFIER, 4);
        final var catalog = variants(first, last);
        assertEquals(11, catalog.creativeEntry(javaItem(5)).netId());
        assertEquals(12, catalog.creativeEntry(last.copy()).netId());
    }

    @Test
    void matchesRocketPayloadsByColorValuesAndKeepsPlainRocketsSeparate() throws ReflectiveOperationException {
        final Item plain = javaItem(5);
        plain.dataContainer().set(StructuredDataKey.FIREWORKS, new Fireworks(1, new FireworkExplosion[0]));
        final var catalog = variants(plain, rocket(0x169C9C));
        assertEquals(11, catalog.creativeEntry(javaItem(5)).netId());
        assertEquals(12, catalog.creativeEntry(rocket(0x169C9C)).netId());
        assertNull(catalog.creativeEntry(rocket(0xF0F0F0)));
    }

    private static Item rocket(final int color) throws ReflectiveOperationException {
        final Item rocket = javaItem(5);
        final var burst = new FireworkExplosion(0, new int[]{color}, new int[0], false, false);
        rocket.dataContainer().set(StructuredDataKey.FIREWORKS, new Fireworks(1, new FireworkExplosion[]{burst}));
        return rocket;
    }

    private static Item enchantedBook(final int level) throws ReflectiveOperationException {
        final Item book = javaItem(5);
        final var enchantments = new Enchantments(true);
        enchantments.add(3, level);
        book.dataContainer().set(StructuredDataKey.STORED_ENCHANTMENTS1_21_5, enchantments);
        return book;
    }

    private static CreativeCatalog variants(final Item first, final Item second) {
        return new CreativeCatalog(List.of(), List.of(
                new CreativeCatalog.Entry(11, 0, new BedrockItem(100, (short) 0, (byte) 1), first, false, true),
                new CreativeCatalog.Entry(12, 0, new BedrockItem(100, (short) 1, (byte) 1), second, false, true)), new ItemRegistry(new ItemEntry[0]));
    }

    @Test
    void rejectsAmbiguousFireworkAndBookVariantsWithoutPaletteOrNativeIdentity() throws ReflectiveOperationException {
        final Item item = javaItem(5);
        final var firstTag = new CompoundTag();
        firstTag.putInt("value", 1);
        final var secondTag = new CompoundTag();
        secondTag.putInt("value", 2);
        final var first = new BedrockItem(100, (short) 0, (byte) 1, firstTag);
        final var second = new BedrockItem(100, (short) 0, (byte) 1, secondTag);
        final var catalog = new CreativeCatalog(List.of(), List.of(
                new CreativeCatalog.Entry(31, 0, first, item, false, true),
                new CreativeCatalog.Entry(32, 0, second, item, false, true)), new ItemRegistry(new ItemEntry[0]));
        assertNull(catalog.creativeEntry(item));
        final Item owned = javaItem(5);
        final var context = new CompoundTag();
        context.put(ItemDataRewriter.BEDROCK_STACK_TAG,
                NativeItemStackData.fromItem(second).toTag());
        owned.dataContainer().set(StructuredDataKey.CUSTOM_DATA, context);
        assertEquals(32, catalog.creativeEntry(owned).netId());
        assertEquals(31, catalog.creativeEntry(catalog.entries().getFirst().javaItem()).netId());
    }

    @Test
    void searchRetainsDefinitionCategoriesInRegistryOrderAndPreservesEntryIdentity() throws ReflectiveOperationException {
        final var definitions = new ArrayList<ItemEntry>();
        for (int category = 0; category <= 6; category++) {
            final var properties = new CompoundTag();
            properties.putInt("creative_category", category);
            final var components = new CompoundTag();
            components.put("item_properties", properties);
            final var data = new CompoundTag();
            data.put("components", components);
            definitions.add(new ItemEntry("test:category" + category, 30000 + category, true,
                    ItemVersion.DataDriven, data));
        }
        final var registry = new ItemRegistry(definitions.toArray(ItemEntry[]::new));
        final var entries = new ArrayList<CreativeCatalog.Entry>();
        for (final int identifier : new int[]{30004, 30000, 30003, 30001, 30004, 31000, 30002, 30005, 30006}) {
            entries.add(new CreativeCatalog.Entry(entries.size() + 1, 999,
                    new BedrockItem(identifier, (short) 7, (byte) (identifier == 30002 ? 0 : 64)), javaItem(1), true, false));
        }
        final var catalog = new CreativeCatalog(List.of(new CreativeCatalog.Group(5, "", new BedrockItem(1), javaItem(1))), entries, registry);
        assertEquals(List.of(1, 3, 4, 5, 7), catalog.searchEntries().stream().map(CreativeCatalog.Entry::netId).toList());
        assertEquals(9, catalog.entries().size());
        assertEquals(0, catalog.searchEntries().getLast().bedrockItem().amount());
        for (final var entry : catalog.searchEntries()) {
            assertSame(catalog.entries().get(entry.netId() - 1), entry);
        }
        assertThrows(UnsupportedOperationException.class, () -> catalog.searchEntries().clear());
        final var replaced = new CreativeCatalog(catalog.groups(), catalog.entries(), new ItemRegistry(new ItemEntry[0]));
        assertEquals(0, replaced.searchEntries().size());
        assertEquals(5, catalog.searchEntries().size());
    }

    @Test
    void groupMembershipUpdatesSharedCategoriesBeforeSearchAndAcrossCatalogReplacement() throws ReflectiveOperationException {
        final var registry = registry(100, 101);
        final var groups = List.of(new CreativeCatalog.Group(1, "visible", new BedrockItem(1), javaItem(1)),
                new CreativeCatalog.Group(5, "hidden", new BedrockItem(2), javaItem(2)));
        final var catalog = new CreativeCatalog(groups, List.of(
                creativeEntry(1, 0, 100, 0), creativeEntry(2, 0, 101, 0),
                creativeEntry(3, 1, 100, 5), creativeEntry(4, 999, 100, 17)), registry);
        assertEquals(5, registry.creativeCategory(100));
        assertEquals(1, registry.creativeCategory(101));
        assertEquals(List.of(2), catalog.searchEntries().stream().map(CreativeCatalog.Entry::netId).toList());
        assertEquals(List.of(1, 2), catalog.categoryEntries(CreativeItemCategory.Construction).stream().map(CreativeCatalog.Entry::netId).toList());
        assertEquals(List.of(3), catalog.categoryEntries(CreativeItemCategory.ItemCommandOnly).stream().map(CreativeCatalog.Entry::netId).toList());
        assertEquals(-1, catalog.entries().getLast().groupIndex());
        final var ungrouped = new CreativeCatalog(List.of(), List.of(creativeEntry(5, -1, 100, 0)), registry);
        assertTrue(ungrouped.searchEntries().isEmpty());
        assertEquals(5, registry.creativeCategory(100));
        final var equipment = new CreativeCatalog(List.of(new CreativeCatalog.Group(3, "changed", new BedrockItem(1), javaItem(1))),
                List.of(creativeEntry(6, 0, 100, 0)), registry);
        assertEquals(3, registry.creativeCategory(100));
        assertEquals(1, equipment.searchEntries().size());
        assertSame(equipment.entries().getFirst(), equipment.categoryEntries(CreativeItemCategory.Equipment).getFirst());
        assertEquals(List.of(2), catalog.searchEntries().stream().map(CreativeCatalog.Entry::netId).toList());
    }

    @Test
    void nativeGroupRegistrationUsesCategoryNamesAndRegisteredVectorIndices() throws ReflectiveOperationException {
        final var groups = List.of(new CreativeCatalog.Group(0, "ignored", new BedrockItem(1), javaItem(1)),
                new CreativeCatalog.Group(1, "same", new BedrockItem(1), javaItem(1)), new CreativeCatalog.Group(1, "same", new BedrockItem(2), javaItem(2)),
                new CreativeCatalog.Group(2, "same", new BedrockItem(2), javaItem(2)), new CreativeCatalog.Group(1, "", new BedrockItem(3), javaItem(3)),
                new CreativeCatalog.Group(1, "", new BedrockItem(4), javaItem(4)));
        final var catalog = new CreativeCatalog(groups, List.of(
                creativeEntry(1, 0, 100, 0), creativeEntry(2, 1, 101, 0),
                creativeEntry(3, 2, 102, 0), creativeEntry(4, 3, 103, 0),
                creativeEntry(5, 4, 104, 0), creativeEntry(6, 5, 105, 0)), registry(100, 101, 102, 103, 104, 105));
        assertEquals(4, catalog.groups().size());
        assertEquals(List.of(0, 1, 2, 3, -1, -1), catalog.entries().stream().map(CreativeCatalog.Entry::groupIndex).toList());
        assertEquals(List.of(1, 3, 4), catalog.categoryEntries(CreativeItemCategory.Construction).stream().map(CreativeCatalog.Entry::netId).toList());
        assertEquals(List.of(2), catalog.categoryEntries(CreativeItemCategory.Nature).stream().map(CreativeCatalog.Entry::netId).toList());
        assertTrue(catalog.groups().get(2).icon().isEmpty());
        assertTrue(catalog.groups().get(3).icon().isEmpty());
        assertNotSame(catalog.groups().get(2), catalog.groups().get(3));
    }

    @Test
    void categorySourcesFollowGroupOrderAndRetainDuplicateMemberIdentity() throws ReflectiveOperationException {
        final var catalog = new CreativeCatalog(List.of(new CreativeCatalog.Group(1, "a", new BedrockItem(1), javaItem(1)),
                new CreativeCatalog.Group(1, "b", new BedrockItem(2), javaItem(2))), List.of(
                creativeEntry(11, 1, 100, 0), creativeEntry(12, 0, 101, 0),
                creativeEntry(13, 1, 100, 0), creativeEntry(14, 0, 102, 0),
                creativeEntry(15, 1, 103, 0)), registry(100, 101, 102, 103));
        final var source = catalog.categoryEntries(CreativeItemCategory.Construction);
        assertEquals(List.of(12, 14, 11, 13, 15), source.stream().map(CreativeCatalog.Entry::netId).toList());
        assertEquals(List.of(11, 13, 15), catalog.groupEntries(1).stream().map(CreativeCatalog.Entry::netId).toList());
        assertSame(catalog.entries().getFirst(), source.get(2));
        assertSame(catalog.entries().get(2), source.get(3));
        assertTrue(catalog.categoryEntries(CreativeItemCategory.Undefined).isEmpty());
        assertThrows(UnsupportedOperationException.class, source::clear);
        assertThrows(UnsupportedOperationException.class, () -> catalog.groupEntries(1).clear());
    }

    @Test
    void collectionResolvesTheFirstWildcardCatalogEntryBeforeItsSourceGroup() throws ReflectiveOperationException {
        final var catalog = new CreativeCatalog(List.of(
                new CreativeCatalog.Group(1, "first", new BedrockItem(50), javaItem(1)),
                new CreativeCatalog.Group(2, "second", new BedrockItem(51), javaItem(1))), List.of(
                creativeEntry(1, 0, 100, Short.MAX_VALUE), creativeEntry(2, 1, 100, 7),
                creativeEntry(3, 1, 101, 0)), registry(50, 51, 100, 101));
        final var source = catalog.categoryEntries(CreativeItemCategory.Nature).stream()
                .map(CreativeCatalog.Entry::bedrockItem).toList();
        final var population = collectionSource(catalog);
        final var snapshot = new RecipeCollection<>(population).refresh(source.stream().map(population::populate).toList(), true, false, true);
        assertEquals(2, snapshot.rows().size());
        assertTrue(snapshot.rows().getFirst() instanceof RecipeCollection.Item<?, ?>);
        assertSame(catalog.entries().getFirst(), ((RecipeCollection.Item<CreativeCatalog.CollectionEntry, CreativeCatalog.Group>) snapshot.rows().getFirst()).entry().catalogEntry());
        assertSame(catalog.groups().get(1), ((RecipeCollection.Header<CreativeCatalog.CollectionEntry, CreativeCatalog.Group>) snapshot.rows().get(1)).group());
    }

    @Test
    void zeroQuantityNativeIconsRetainExpansionAcrossEquivalentGroups() throws ReflectiveOperationException {
        final var icon = new BedrockItem(50, Short.MAX_VALUE, (byte) 0);
        final var catalog = new CreativeCatalog(List.of(
                new CreativeCatalog.Group(1, "first", icon, javaItem(1)),
                new CreativeCatalog.Group(2, "second", icon, javaItem(1))), List.of(
                creativeEntry(1, 0, 100, 0), creativeEntry(2, 0, 101, 0),
                creativeEntry(3, 1, 102, 0), creativeEntry(4, 1, 103, 0)), registry(50, 100, 101, 102, 103));
        icon.setIdentifier(999);
        final var population = collectionSource(catalog);
        final var source = catalog.entries().stream().map(entry -> population.populate(entry.bedrockItem())).toList();
        final var collection = new RecipeCollection<>(population);
        assertEquals(2, collection.refresh(source, true, false, true).rows().size());
        assertEquals(2, collection.toggleHeader(catalog.groups().getFirst()).memberCount());
        assertEquals(6, collection.refresh(source, true, false, false).rows().size());
        assertEquals(50, catalog.groups().getFirst().bedrockIcon().identifier());
        assertEquals(0, catalog.groups().getFirst().bedrockIcon().amount());
    }

    @Test
    void expansionUsesNativeIconAndQuantityRatherThanJavaFallbackIdentity() throws ReflectiveOperationException {
        final var catalog = new CreativeCatalog(List.of(
                new CreativeCatalog.Group(1, "first", new BedrockItem(50), javaItem(1)),
                new CreativeCatalog.Group(2, "other item", new BedrockItem(51), javaItem(1)),
                new CreativeCatalog.Group(3, "other count", new BedrockItem(50, (short) 0, (byte) 2), javaItem(1))), List.of(
                creativeEntry(1, 0, 100, 0), creativeEntry(2, 0, 101, 0),
                creativeEntry(3, 1, 102, 0), creativeEntry(4, 1, 103, 0),
                creativeEntry(5, 2, 104, 0), creativeEntry(6, 2, 105, 0)), registry(50, 51, 100, 101, 102, 103, 104, 105));
        final var population = collectionSource(catalog);
        final var source = catalog.entries().stream().map(entry -> population.populate(entry.bedrockItem())).toList();
        final var collection = new RecipeCollection<>(population);
        collection.refresh(source, true, false, true);
        collection.toggleHeader(catalog.groups().getFirst());
        final var snapshot = collection.refresh(source, true, false, false);
        assertEquals(5, snapshot.rows().size());
        final var headers = snapshot.rows().stream().filter(row -> row instanceof RecipeCollection.Header<?, ?>)
                .map(row -> ((RecipeCollection.Header<CreativeCatalog.CollectionEntry, CreativeCatalog.Group>) row).expanded()).toList();
        assertEquals(List.of(true, false, false), headers);
    }

    @Test
    void populationCopiesTheStackAndKeepsItsFirstCatalogReferenceThroughRefresh() throws ReflectiveOperationException {
        final var catalog = new CreativeCatalog(List.of(), List.of(creativeEntry(1, -1, 100, 7)), registry(100));
        final var population = collectionSource(catalog);
        final var item = new BedrockItem(100, (short) 7, (byte) 2);
        final var row = population.populate(item);
        item.setData(8);
        item.setAmount(64);
        assertEquals(7, row.item().data());
        assertEquals(2, row.item().amount());
        assertSame(catalog.entries().getFirst(), row.catalogEntry());
        final var collection = new RecipeCollection<>(population);
        assertSame(row, collection.refresh(List.of(row), false, true, true).ordered().getFirst());
        assertSame(row, collection.refresh(List.of(row), true, false, false).ordered().getFirst());
    }

    @Test
    void playerModelPopulatesSearchFirstAndRefreshesAfterTheCompletionPulse() throws ReflectiveOperationException {
        final var model = playerModel(playerCatalog(16));
        assertTrue(model.tick(1, true, false));
        assertEquals(4, model.entries(CreativeInventoryModel.View.SEARCH).stream().filter(row -> !row.item().isEmpty()).count());
        assertTrue(model.collection(CreativeInventoryModel.View.CONSTRUCTION).snapshot().rows().isEmpty());
        for (int frame = 2; frame <= 8; frame++) {
            assertFalse(model.tick(1, true, false));
            assertFalse(model.ready());
        }
        assertTrue(model.collection(CreativeInventoryModel.View.CONSTRUCTION).snapshot().rows().isEmpty());
        assertTrue(model.tick(1, true, false));
        assertTrue(model.ready());
        assertEquals(1, model.collection(CreativeInventoryModel.View.CONSTRUCTION).snapshot().rows().size());
        assertFalse(model.tick(1, true, false));
    }

    @Test
    void playerModelSettlesEveryPopulationBudgetInOneCallWithTheSameRowsAsSteppedPopulation() throws ReflectiveOperationException {
        final var stepped = playerModel(playerCatalog(16));
        while (!stepped.ready()) {
            stepped.tick(1, true, false);
        }
        final var settled = playerModel(playerCatalog(16));
        assertTrue(settled.settle(1, true, false));
        assertTrue(settled.ready());
        for (final CreativeInventoryModel.View view : CreativeInventoryModel.View.values()) {
            assertEquals(stepped.entries(view).stream().map(row -> row.item().identifier()).toList(),
                    settled.entries(view).stream().map(row -> row.item().identifier()).toList(), view.name());
        }
        assertEquals(1, settled.collection(CreativeInventoryModel.View.CONSTRUCTION).snapshot().rows().size());
        assertFalse(settled.settle(1, true, false));
    }

    @Test
    void playerModelKeepsSmallNativeSourcesPendingAndSharesBudgetsAcrossCollections() throws ReflectiveOperationException {
        final var small = playerModel(playerCatalog(3));
        for (int frame = 0; frame < 20; frame++) {
            assertEquals(frame == 0, small.tick(5, true, false));
        }
        assertFalse(small.ready());
        // Lifeboat sends such a catalog; the player screen still opens over the pending rows.
        assertTrue(small.settled());
        assertEquals(3, small.entries(CreativeInventoryModel.View.SEARCH).size());
        assertTrue(small.entries(CreativeInventoryModel.View.SEARCH).stream().allMatch(row -> row.item().isEmpty()));
        final var model = playerModel(playerCatalog(11));
        for (int frame = 0; frame < 6; frame++) {
            model.tick(6, true, false);
        }
        assertFalse(model.settled());
        assertEquals(11, model.entries(CreativeInventoryModel.View.SEARCH).stream().filter(row -> !row.item().isEmpty()).count());
        assertEquals(1, model.entries(CreativeInventoryModel.View.CONSTRUCTION).stream().filter(row -> !row.item().isEmpty()).count());
        assertTrue(model.entries(CreativeInventoryModel.View.NATURE).stream().allMatch(row -> row.item().isEmpty()));
        assertThrows(UnsupportedOperationException.class, () -> model.entries(CreativeInventoryModel.View.SEARCH).clear());
    }

    @Test
    void playerModelRetainsInactiveDirtyTabsAndExpandedHeaders() throws ReflectiveOperationException {
        final var catalog = playerCatalog(16);
        final var model = playerModel(catalog);
        for (int frame = 0; frame < 9; frame++) {
            model.tick(6, true, false);
        }
        assertTrue(model.ready());
        assertTrue(model.collection(CreativeInventoryModel.View.CONSTRUCTION).snapshot().rows().isEmpty());
        assertTrue(model.tick(1, true, false));
        final var collection = model.collection(CreativeInventoryModel.View.CONSTRUCTION);
        assertEquals(4, collection.toggleHeader(catalog.groups().getFirst()).memberCount());
        model.invalidate(CreativeInventoryModel.View.CONSTRUCTION);
        assertTrue(model.tick(5, true, false));
        assertTrue(model.tick(1, true, false));
        assertEquals(5, collection.snapshot().rows().size());
        assertFalse(model.tick(1, true, false));
        model.invalidateAll();
        assertTrue(model.tick(1, true, false));
        assertEquals(5, collection.snapshot().rows().size());
    }

    private static CreativeInventoryModel playerModel(final CreativeCatalog catalog) {
        return new CreativeInventoryModel(catalog, (view, item) -> 1,
                (first, second) -> NativeItemStackMatcher.matchesIdentity(first, second, ignored -> null, ignored -> Set.of()));
    }

    private static CreativeCatalog playerCatalog(final int count) throws ReflectiveOperationException {
        final var groups = new ArrayList<CreativeCatalog.Group>();
        for (int category = 1; category <= 4; category++) {
            groups.add(new CreativeCatalog.Group(category, "g" + category, new BedrockItem(50), javaItem(1)));
        }
        final var entries = new ArrayList<CreativeCatalog.Entry>();
        final int[] identifiers = new int[count + 1];
        identifiers[0] = 50;
        for (int index = 0; index < count; index++) {
            identifiers[index + 1] = 100 + index;
            entries.add(creativeEntry(index + 1, index % 4, 100 + index, index));
        }
        return new CreativeCatalog(groups, entries, registry(identifiers));
    }

    private static CreativeCatalog.CollectionSource collectionSource(final CreativeCatalog catalog) {
        return catalog.collectionSource(ignored -> 1,
                (first, second) -> NativeItemStackMatcher.matchesIdentity(first, second, ignored -> null, ignored -> Set.of()));
    }

    private static CreativeCatalog.Entry creativeEntry(final int netId, final int group, final int identifier,
                                                        final int metadata) throws ReflectiveOperationException {
        return new CreativeCatalog.Entry(netId, group, new BedrockItem(identifier, (short) metadata, (byte) 1), javaItem(1), false, false);
    }

    private static ItemRegistry registry(final int... identifiers) {
        final var entries = new ArrayList<ItemEntry>();
        for (final int identifier : identifiers) {
            entries.add(new ItemEntry("test:item" + identifier, identifier, false, ItemVersion.Legacy, null));
        }
        return new ItemRegistry(entries.toArray(ItemEntry[]::new));
    }

    private static Item javaItem(final int identifier) throws ReflectiveOperationException {
        final var data = ComponentFixtures.components();
        return new StructuredItem(identifier, 1, data);
    }

}
