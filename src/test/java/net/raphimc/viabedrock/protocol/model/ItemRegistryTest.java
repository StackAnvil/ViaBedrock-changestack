/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.model;

import com.viaversion.nbt.tag.ByteTag;
import net.raphimc.viabedrock.api.chunk.blockstate.BlockItemDescriptor;
import net.raphimc.viabedrock.protocol.model.recipe.ItemRecipeKey;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.LongTag;
import com.viaversion.viaversion.libs.gson.JsonParser;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemVersion;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import net.raphimc.viabedrock.protocol.types.item.BedrockItemType;
import net.raphimc.viabedrock.protocol.types.item.NetworkItemStackDescriptorType;
import net.raphimc.viabedrock.protocol.types.item.NetworkItemStackContext;
import net.raphimc.viabedrock.protocol.types.item.NetworkItemStackFixtures;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.file.Files;
import java.nio.file.Path;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ItemRegistryTest {

    @Test
    void customNamesFollowTheConstructedBookClassAcrossOrderedUpdates() {
        final String book = "minecraft:written_book";
        final List<ItemEntry[]> updates = List.of(
                new ItemEntry[]{entry(book, 20, false, ItemVersion.Legacy)},
                new ItemEntry[]{entry(book, 20, true, ItemVersion.None)},
                new ItemEntry[]{entry(book, 20, false, ItemVersion.Legacy), entry(book, 21, true, ItemVersion.DataDriven)},
                new ItemEntry[]{entry(book, 20, true, ItemVersion.DataDriven), entry(book, 21, false, ItemVersion.Legacy)},
                new ItemEntry[]{entry(book, 20, true, ItemVersion.DataDriven), entry(book, 21, false, ItemVersion.None)});
        for (int index = 0; index < updates.size(); index++) {
            final var registry = new ItemRegistry(updates.get(index));
            final boolean nativeBook = index < 3;
            final var data = new CompoundTag();
            data.putString("title", "Title");
            data.putString("filteredTitle", "Filtered");
            assertEquals(nativeBook ? "Title" : null, registry.customName(book, data));
            final var display = new CompoundTag();
            display.putInt("Name", 7);
            data.put("display", display);
            assertEquals(nativeBook ? "Title" : "", registry.customName(book, data));
            display.putString("Name", "Named");
            assertEquals("Named", registry.customName(book, data));
        }
        final var removed = new ItemRegistry(new ItemEntry[]{entry(book, 20, false, ItemVersion.Legacy),
                entry("test:replacement", 20, false, ItemVersion.Legacy)});
        final var data = new CompoundTag();
        data.putString("title", "Title");
        assertNull(removed.customName(book, data));
        assertNull(removed.customName("test:replacement", data));
        data.putInt("title", 7);
        assertEquals("", new ItemRegistry(updates.getFirst()).customName(book, data));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_NAMED_MATCHING", matches = ".+")
    void namedRecipeMatchingAgreesWithNativeResolutionAndBlockComparison() throws Exception {
        final var registry = new ItemRegistry(new ItemEntry[]{
                entry("test:block", 1, false, ItemVersion.Legacy),
                entry("test:other", 2, false, ItemVersion.Legacy),
                entry("test:ordinary", 321, false, ItemVersion.Legacy)});
        final Object defaultBlock = new Object();
        final Object variantBlock = new Object();
        final var reference = JsonParser.parseString(Files.readString(Path.of(
                System.getenv("STACKANVIL_NATIVE_NAMED_MATCHING")))).getAsJsonObject();
        final var rows = reference.getAsJsonArray("rows");
        assertFalse(rows.isEmpty());
        for (final var entry : rows) {
            final var row = entry.getAsJsonObject();
            final String identifier = registry.ids().inverse().get(row.get("identifier").getAsInt());
            final var query = registry.namedRecipeKey(identifier, row.get("queryAux").getAsInt());
            final var candidate = registry.recipeKey(new BedrockItem(row.get("candidateId").getAsInt(),
                    (short) row.get("candidateAux").getAsInt(), (byte) 1), null);
            assertEquals(row.get("matches").getAsBoolean(), query.matches(candidate,
                    metadata -> row.get("associated").getAsBoolean() ? metadata == 3 ? variantBlock : defaultBlock : null), row::toString);
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_NETWORK_STACKS", matches = ".+")
    void recipeKeysMatchExecutedNetworkConstructionAndDescriptorConversion() throws Exception {
        final var registry = new ItemRegistry(new ItemEntry[]{
                entry("test:first", 1, false, ItemVersion.Legacy),
                entry("test:second", 2, false, ItemVersion.Legacy),
                entry("test:block", -303, false, ItemVersion.Legacy),
                entry("test:other", 100, false, ItemVersion.Legacy),
                entry("test:ordinary", 321, false, ItemVersion.Legacy)});
        final var runtimeBlocks = Map.of(
                1, new ItemStackHeader.Block(1, 1),
                2, new ItemStackHeader.Block(2, 1),
                3, new ItemStackHeader.Block(3, 2),
                4, new ItemStackHeader.Block(4, 65233));
        final var descriptors = Map.of(
                1, new BlockItemDescriptor(1, (short) 0),
                2, new BlockItemDescriptor(1, (short) 7),
                3, new BlockItemDescriptor(2, (short) 4),
                4, new BlockItemDescriptor(558, Short.MIN_VALUE));
        final var reference = JsonParser.parseString(Files.readString(Path.of(
                System.getenv("STACKANVIL_NATIVE_NETWORK_STACKS")))).getAsJsonObject();
        final var rows = reference.getAsJsonArray("rows");
        assertFalse(rows.isEmpty());
        for (final var entry : rows) {
            final var row = entry.getAsJsonObject();
            final int id = row.get("inputId").getAsInt();
            final int association = row.get("association").getAsInt();
            final int associatedId = association == 1 ? id : 2;
            final var associated = association == 0 ? null : new ItemStackHeader.Block(100, associatedId & 0xFFFF);
            final var associatedDescriptor = new BlockItemDescriptor(
                    associatedId >= 0 && associatedId <= 255 ? associatedId : (255 - associatedId) & 0xFFFF, (short) 11);
            final NetworkItemStackContext constructor = new NetworkItemStackContext() {
                @Override
                public BedrockItem createNetworkItem(final int identifier, final short metadata, final byte amount, final int runtime) {
                    return registry.createNetworkItem(identifier, metadata, amount, runtimeBlocks.get(runtime), () -> associated);
                }

                @Override
                public ItemRecipeKey recipeKey(final BedrockItem item) {
                    return registry.recipeKey(item, item.hasBlockState()
                            ? item.blockRuntimeId() == 100 ? associatedDescriptor : descriptors.get(item.blockRuntimeId()) : null);
                }
            };
            for (final var codec : List.of(new BedrockItemType(0, false, constructor),
                    new NetworkItemStackDescriptorType(0, true, constructor))) {
                final var item = NetworkItemStackFixtures.decode(codec, id, row.get("count").getAsInt(),
                        row.get("inputAux").getAsInt(), row.get("runtimeId").getAsInt());
                assertEquals(row.get("stackCount").getAsInt(), item.amount(), row::toString);
                assertEquals(row.get("stackAux").getAsInt(), item.data(), row::toString);
                assertEquals(!row.get("blockRuntimeId").isJsonNull(), item.hasBlockState(), row::toString);
                if (row.get("resolvedId").isJsonNull()) {
                    assertTrue(item.isEmpty(), row::toString);
                } else {
                    assertEquals(row.get("resolvedId").getAsInt(), item.identifier(), row::toString);
                }
                final var runtime = row.get("blockRuntimeId");
                final BlockItemDescriptor block;
                if (runtime.isJsonNull()) {
                    block = null;
                } else if (runtime.getAsString().equals("associated")) {
                    assertEquals(100, item.blockRuntimeId(), row::toString);
                    block = associatedDescriptor;
                } else {
                    assertEquals(runtime.getAsInt(), item.blockRuntimeId(), row::toString);
                    block = descriptors.get(runtime.getAsInt());
                }
                final var actual = registry.recipeKey(item, block);
                final var expected = row.get("recipeKey");
                if (expected.isJsonNull()) {
                    assertNull(actual, row::toString);
                } else {
                    final var key = expected.getAsJsonArray();
                    assertEquals(new ItemRecipeKey(key.get(0).getAsInt(), key.get(1).getAsShort()), actual, row::toString);
                }
                assertEquals(row.get("recipeHash").getAsInt(), actual != null ? actual.descriptorHash() : 0, row::toString);
            }
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_NETWORK_PRODUCER", matches = ".+")
    void encodedHeadersMatchCompleteNativeDescriptorProduction() throws Exception {
        final var registry = new ItemRegistry(new ItemEntry[]{
                entry("test:block", 1, false, ItemVersion.Legacy),
                entry("test:ordinary", 321, false, ItemVersion.Legacy)});
        final var rows = JsonParser.parseString(Files.readString(Path.of(
                System.getenv("STACKANVIL_NATIVE_NETWORK_PRODUCER")))).getAsJsonObject().getAsJsonArray("rows");
        assertFalse(rows.isEmpty());
        for (final var entry : rows) {
            final var row = entry.getAsJsonObject();
            final var source = new BedrockItem(row.get("item").getAsInt(), row.get("stackAux").getAsShort(), row.get("count").getAsByte());
            final var block = new BlockItemDescriptor(1, row.get("blockAux").getAsShort());
            if (row.get("hasBlock").getAsBoolean()) {
                source.setBlockRuntimeId(row.get("runtimeId").getAsInt());
            }
            final NetworkItemStackContext context = new NetworkItemStackContext() {
                @Override
                public BedrockItem createNetworkItem(final int identifier, final short metadata, final byte amount, final int runtime) {
                    throw new AssertionError("A descriptor producer does not construct an incoming stack");
                }

                @Override
                public ItemRecipeKey recipeKey(final BedrockItem item) {
                    return registry.recipeKey(item, item.hasBlockState() ? block : null);
                }
            };
            for (final var codec : List.of(new BedrockItemType(0, false, context),
                    new NetworkItemStackDescriptorType(0, false, context))) {
                final var buffer = Unpooled.buffer();
                try {
                    codec.write(buffer, source);
                    final int id = codec instanceof BedrockItemType ? BedrockTypes.VAR_INT.read(buffer) : buffer.readShortLE();
                    assertEquals(row.getAsJsonArray("descriptor").get(0).getAsInt(), id & 0xFFFF, row::toString);
                    assertEquals(row.get("outputCount").getAsInt(), buffer.readUnsignedShortLE(), row::toString);
                    assertEquals(row.getAsJsonArray("descriptor").get(1).getAsInt(), BedrockTypes.UNSIGNED_VAR_INT.read(buffer), row::toString);
                    assertFalse(buffer.readBoolean());
                    final int runtime = codec instanceof BedrockItemType
                            ? BedrockTypes.VAR_INT.read(buffer) : BedrockTypes.UNSIGNED_VAR_INT.read(buffer);
                    assertEquals(row.get("outputRuntimeId").getAsInt(), runtime, row::toString);
                    buffer.skipBytes(BedrockTypes.UNSIGNED_VAR_INT.read(buffer));
                    assertFalse(buffer.isReadable());
                } finally {
                    buffer.release();
                }
            }
        }
    }

    @Test
    void recipeDescriptorsUseRegisteredUnsignedOwnershipAndSeparateNetworkConstruction() {
        final var registry = new ItemRegistry(new ItemEntry[]{
                entry("test:first", 1, false, ItemVersion.Legacy),
                entry("test:second", 2, false, ItemVersion.Legacy),
                entry("test:block", -303, false, ItemVersion.Legacy),
                entry("test:ordinary", 321, true, ItemVersion.DataDriven)});
        final var block = new ItemStackHeader.Block(43, 65233);
        final var constructed = registry.createNetworkItem(1, (short) 3, (byte) 1,
                new ItemStackHeader.Block(2, 2), () -> block);
        assertEquals(-303, constructed.identifier());
        assertEquals(0, constructed.data());
        assertEquals(43, constructed.blockRuntimeId());
        final var runtime = registry.createNetworkItem(1, Short.MAX_VALUE, (byte) 1,
                new ItemStackHeader.Block(4, 1), () -> block);
        assertEquals(0, runtime.data());
        assertEquals(4, runtime.blockRuntimeId());
        final var ordinary = registry.createNetworkItem(321, Short.MAX_VALUE, (byte) 1, null, () -> block);
        assertEquals(321, ordinary.identifier());
        assertEquals(0, ordinary.data());
        assertTrue(ordinary.hasBlockState());
        assertEquals(new ItemRecipeKey(321, (short) 0), registry.recipeKey(ordinary, new BlockItemDescriptor(558, (short) 7)));
        final var wildcard = new BedrockItem(321, Short.MAX_VALUE, (byte) 1);
        assertEquals(new ItemRecipeKey(65233, Short.MAX_VALUE), registry.recipeKey(wildcard, new BlockItemDescriptor(558, (short) 7)));
    }

    @Test
    void missingAndRemovedItemsCannotAcquireRecipeDescriptorOwnership() {
        final var registry = new ItemRegistry(new ItemEntry[]{
                entry("test:owner", 1, false, ItemVersion.Legacy),
                entry("test:owner", 2, false, ItemVersion.Legacy),
                entry("test:invalid", -1, false, ItemVersion.Legacy)});
        final var block = new BlockItemDescriptor(1, (short) 7);
        assertNull(registry.recipeKey(new BedrockItem(1, (short) 3, (byte) 1), block));
        assertTrue(registry.createNetworkItem(1, (short) 3, (byte) 1, new ItemStackHeader.Block(4, 1), () -> null).isEmpty());
        assertNull(registry.recipeKey(new BedrockItem(-1, (short) 3, (byte) 1), null));
        assertNull(registry.recipeKey(BedrockItem.empty(), null));
        assertEquals(new ItemRecipeKey(2, (short) 3), registry.recipeKey(new BedrockItem(2, (short) 3, (byte) 1), block));
    }

    @Test
    void stackSizeConstructionFinishesBeforeOrderedUpdatesIncludingInvalidIds() {
        final String identifier = "test:component";
        final var compiled = new CompoundTag();
        compiled.putInt("max_stack_size", 16);
        final var first = new CompoundTag();
        first.put("item_properties", compiled);
        final var named = new CompoundTag();
        named.putByte("value", (byte) 32);
        final var second = new CompoundTag();
        second.put("minecraft:max_stack_size", named);
        final var last = new CompoundTag();
        last.put("item_properties", new CompoundTag());
        final var registry = new ItemRegistry(new ItemEntry[]{
                componentEntry(identifier, 20, ItemVersion.None, first),
                entry(identifier, 21, false, ItemVersion.DataDriven),
                componentEntry(identifier, -1, ItemVersion.None, second),
                componentEntry(identifier, 22, ItemVersion.DataDriven, last),
                entry(identifier, 23, false, ItemVersion.None)});
        final var sizes = registry.stackingProperties();
        assertEquals(Map.of(identifier, new ComponentItemStackingProperties(0, 32, false, false)), sizes);
        assertEquals(23, registry.ids().get(identifier));
        assertThrows(UnsupportedOperationException.class, sizes::clear);
    }

    @Test
    void runtimeFallbackDoesNotReceiveEarlierUpdatesAndConstructedFactoriesKeepTheSize() {
        final var properties = new CompoundTag();
        properties.putInt("max_stack_size", 1);
        final var components = new CompoundTag();
        components.put("item_properties", properties);
        final var registry = new ItemRegistry(new ItemEntry[]{
                componentEntry("test:fallback", 20, ItemVersion.None, components),
                entry("test:fallback", 21, false, ItemVersion.None),
                componentEntry("test:legacy", 22, ItemVersion.DataDriven, components),
                entry("test:legacy", 23, true, ItemVersion.Legacy),
                componentEntry("test:removed", 24, ItemVersion.DataDriven, components),
                entry("test:owner", 24, false, ItemVersion.DataDriven),
                entry("test:invalid", -1, true, ItemVersion.DataDriven)});
        assertEquals(Map.of("test:fallback", ComponentItemStackingProperties.DEFAULT, "test:owner", ComponentItemStackingProperties.DEFAULT, "test:legacy", new ComponentItemStackingProperties(1, null, false, false)), registry.stackingProperties());
    }

    @Test
    void firstComponentFactoryReceivesLaterLegacyUpdatesUsingItsOwnLayout() {
        final var compiled = new CompoundTag();
        compiled.putInt("max_stack_size", 1);
        final var componentUpdate = new CompoundTag();
        componentUpdate.put("item_properties", compiled);
        componentUpdate.put("minecraft:durability", new CompoundTag());
        final var legacyUpdate = new CompoundTag();
        legacyUpdate.putInt("minecraft:max_stack_size", 16);
        legacyUpdate.putByte("minecraft:stacked_by_data", (byte) 1);
        legacyUpdate.putInt("minecraft:max_damage", 65537);
        final var registry = new ItemRegistry(new ItemEntry[]{
                componentEntry("test:item", 20, ItemVersion.DataDriven, componentUpdate),
                componentEntry("test:item", -1, ItemVersion.None, legacyUpdate),
                entry("test:item", 21, true, ItemVersion.Legacy),
                entry("test:item", 22, false, ItemVersion.None)});
        assertEquals(Map.of("test:item", new ComponentItemStackingProperties(1, null, false, true)), registry.stackingProperties());
        assertEquals(Set.of("test:item"), registry.componentItems());
        assertEquals(22, registry.ids().get("test:item"));
    }

    @Test
    void firstLegacyFactorySurvivesLaterComponentRegistrationAndKeepsItsLayout() {
        final var legacy = new CompoundTag();
        legacy.putInt("minecraft:max_stack_size", 32);
        legacy.putByte("minecraft:stacked_by_data", (byte) 1);
        legacy.putInt("minecraft:max_damage", 20);
        final var compiled = new CompoundTag();
        compiled.putInt("max_stack_size", 16);
        final var component = new CompoundTag();
        component.put("item_properties", compiled);
        component.put("minecraft:durability", new CompoundTag());
        final var registry = new ItemRegistry(new ItemEntry[]{
                componentEntry("test:item", 20, ItemVersion.Legacy, legacy),
                componentEntry("test:item", 21, ItemVersion.DataDriven, component)});
        assertEquals(Map.of("test:item", new LegacyItemStackingProperties(32, true, (short) 20)),
                registry.stackingProperties());
        assertTrue(registry.componentItems().isEmpty());
        assertEquals(21, registry.ids().get("test:item"));
    }

    @Test
    void legacyRegistrationRetainsTheBuiltinBlockAndComponentConstructionReplacesIt() {
        final var registry = new ItemRegistry(new ItemEntry[]{
                entry("minecraft:stone", 20, false, ItemVersion.Legacy),
                entry("minecraft:stone", 21, true, ItemVersion.DataDriven),
                entry("minecraft:andesite", 22, false, ItemVersion.DataDriven),
                entry("minecraft:item.camera", 23, false, ItemVersion.Legacy)});
        final var cooking = registry.cookingProperties(ignored -> null);
        assertEquals(new ItemCookingProperties(false, "minecraft:stone", false), cooking.get("minecraft:stone"));
        assertEquals(ItemCookingProperties.NONE, cooking.get("minecraft:andesite"));
        assertEquals(new ItemCookingProperties(false, "minecraft:camera", false), cooking.get("minecraft:item.camera"));
    }

    @Test
    void lateOrdinaryFallbackConstructionDoesNotConsumeEarlierLegacyUpdates() {
        final var update = new CompoundTag();
        update.putInt("minecraft:max_stack_size", 16);
        update.putInt("minecraft:max_damage", 64);
        final var data = new CompoundTag();
        data.put("components", update);
        final var registry = new ItemRegistry(new ItemEntry[]{new ItemEntry("test:item", 20, false, ItemVersion.None, data)});
        assertEquals(Map.of("test:item", LegacyItemStackingProperties.DEFAULT), registry.stackingProperties());
    }

    @Test
    void networkConstructionReplacesBuiltinStackSizeState() {
        final var registry = new ItemRegistry(new ItemEntry[]{
                entry("minecraft:apple", 20, true, ItemVersion.None),
                entry("minecraft:stone", 21, true, ItemVersion.None),
                entry("minecraft:diamond_sword", 22, false, ItemVersion.DataDriven)});
        assertEquals(Map.of("minecraft:apple", LegacyItemStackingProperties.DEFAULT,
                "minecraft:stone", LegacyItemStackingProperties.DEFAULT,
                "minecraft:diamond_sword", ComponentItemStackingProperties.DEFAULT), registry.stackingProperties());
    }

    @Test
    void legacyRegistrationKeepsBuiltinDurabilityAndSubtypeDefaults() {
        final var registry = new ItemRegistry(new ItemEntry[]{
                entry("minecraft:netherite_sword", 20, false, ItemVersion.Legacy),
                entry("minecraft:fishing_rod", 21, false, ItemVersion.Legacy),
                entry("minecraft:arrow", 22, false, ItemVersion.Legacy)});
        final var properties = registry.stackingProperties();
        assertEquals(new LegacyItemStackingProperties(1, false, (short) 2031), properties.get("minecraft:netherite_sword"));
        assertEquals(new ComponentItemStackingProperties(1, null, false, true), properties.get("minecraft:fishing_rod"));
        assertEquals(new ComponentItemStackingProperties(64, null, true, false), properties.get("minecraft:arrow"));
        assertEquals(Set.of("minecraft:fishing_rod", "minecraft:arrow"), registry.componentItems());
    }

    @Test
    void builtinOverridesSurviveNoneUpdatesButExplicitComponentConstructionReplacesThem() {
        final var update = new CompoundTag();
        update.putInt("minecraft:max_stack_size", 32);
        update.putByte("minecraft:stacked_by_data", (byte) 0);
        final var registry = new ItemRegistry(new ItemEntry[]{
                componentEntry("minecraft:birch_boat", 20, ItemVersion.None, update),
                componentEntry("minecraft:bucket", 21, ItemVersion.Legacy, update),
                componentEntry("minecraft:milk_bucket", 22, ItemVersion.None, update),
                entry("minecraft:spruce_boat", 23, false, ItemVersion.DataDriven),
                entry("minecraft:lava_bucket", 24, false, ItemVersion.DataDriven)});
        final var properties = registry.stackingProperties();
        assertEquals(32, properties.get("minecraft:birch_boat").maximum());
        assertTrue(properties.get("minecraft:birch_boat").stackedByData());
        assertEquals(16, properties.get("minecraft:bucket").maximum());
        assertFalse(properties.get("minecraft:bucket").stackedByData());
        assertEquals(1, properties.get("minecraft:milk_bucket").maximum());
        assertFalse(properties.get("minecraft:milk_bucket").stackedByData());
        assertEquals(ComponentItemStackingProperties.DEFAULT, properties.get("minecraft:spruce_boat"));
        assertEquals(ComponentItemStackingProperties.DEFAULT, properties.get("minecraft:lava_bucket"));
    }

    private static ItemEntry componentEntry(final String identifier, final int id, final ItemVersion version, final CompoundTag components) {
        final var data = new CompoundTag();
        data.put("components", components);
        return new ItemEntry(identifier, id, true, version, data);
    }

    @Test
    void idReplacementRemovesThePreviousDefinitionsAndComponentMembership() {
        final var first = entry("test:first", -7, true, ItemVersion.DataDriven);
        final var moved = entry(first.identifier(), 20, false, ItemVersion.None);
        final var replacement = entry("test:replacement", 20, false, ItemVersion.Legacy);
        final var reused = entry("test:reused", -7, true, ItemVersion.None);
        final var registry = new ItemRegistry(new ItemEntry[]{first, moved, replacement, reused});

        assertNull(registry.definition(first.identifier()));
        assertSame(replacement, registry.definition(20));
        assertSame(reused, registry.definition(-7));
        assertEquals(List.of(replacement, reused), registry.entries());
        assertEquals(List.of(first, moved, replacement, reused), registry.registrations());
        assertEquals(Map.of(replacement.identifier(), 20, reused.identifier(), -7), registry.ids());
        assertEquals(Set.of(reused.identifier()), registry.componentItems());
        assertThrows(UnsupportedOperationException.class, () -> registry.ids().inverse().remove(20));
        assertThrows(UnsupportedOperationException.class, () -> registry.entries().clear());
        assertThrows(UnsupportedOperationException.class, () -> registry.componentItems().clear());
    }

    @Test
    void repeatedNamesKeepOnlyTheLastOwnerAndItsActualVersion() {
        final var component = entry("test:item", 50, false, ItemVersion.DataDriven);
        final var legacy = entry(component.identifier(), 51, true, ItemVersion.Legacy);
        final ItemEntry[] input = {component, legacy};
        final var registry = new ItemRegistry(input);
        input[1] = component;

        assertNull(registry.definition(50));
        assertSame(legacy, registry.definition(51));
        assertSame(legacy, registry.definition(legacy.identifier()));
        assertEquals(List.of(legacy), registry.entries());
        assertEquals(List.of(component, legacy), registry.registrations());
        assertThrows(UnsupportedOperationException.class, () -> registry.registrations().clear());
        assertEquals(Set.of("test:item"), registry.componentItems());
    }

    @Test
    void runtimeIdFallbackConstructsUnknownReferences() {
        final var builtin = entry("minecraft:hopper", 50, true, ItemVersion.None);
        final var reference = entry("test:unknown", 51, true, ItemVersion.None);
        final var legacy = entry("test:legacy", 52, true, ItemVersion.Legacy);
        final var component = entry("test:component", 53, false, ItemVersion.DataDriven);
        final var registry = new ItemRegistry(new ItemEntry[]{builtin, reference, legacy, component});

        assertSame(builtin, registry.definition(50));
        assertSame(reference, registry.definition(51));
        assertSame(legacy, registry.definition(52));
        assertSame(component, registry.definition(53));
        assertNull(registry.definition(54));

        final var laterReference = entry(legacy.identifier(), 54, false, ItemVersion.None);
        final var replacedRegistry = new ItemRegistry(new ItemEntry[]{legacy, laterReference});
        assertNull(replacedRegistry.definition(52));
        assertSame(laterReference, replacedRegistry.definition(54));
    }

    @Test
    void completeNetworkDefinitionsRemainStableAcrossInputAndConsumerMutation() {
        final var flags = new CompoundTag();
        flags.put("replaceBlockItem", new ByteTag((byte) 255));
        final var opaqueValues = new ListTag<>(LongTag.class);
        opaqueValues.add(new LongTag(Long.MIN_VALUE));
        flags.put("opaque", opaqueValues);
        final var components = new CompoundTag();
        components.put("minecraft:block_placer", flags);
        final var data = new CompoundTag();
        data.put("components", components);
        final var definition = new ItemEntry("test:item", 19, true, ItemVersion.DataDriven, data);
        final var registry = new ItemRegistry(new ItemEntry[]{definition});
        final var expected = data.copy();

        flags.remove("replaceBlockItem");
        opaqueValues.getValue().clear();
        data.getValue().clear();
        definition.componentData().getValue().clear();
        registry.definition(19).componentData().getCompoundTag("components").getValue().clear();

        assertEquals(expected, registry.definition(19).componentData());
        final var buffer = Unpooled.buffer();
        try {
            BedrockTypes.ITEM_ENTRY.write(buffer, registry.definition(19));
            final var decoded = BedrockTypes.ITEM_ENTRY.read(buffer);
            assertEquals(definition, decoded);
            assertEquals(0, buffer.readableBytes());
            decoded.componentData().getValue().clear();
            assertEquals(expected, decoded.componentData());
        } finally {
            buffer.release();
        }
    }

    @Test
    void missingDataAndUnknownIdsDoNotAcquireDefinitions() {
        final var definition = entry("test:item", 32767, false, ItemVersion.None);
        final var registry = new ItemRegistry(new ItemEntry[]{definition});
        assertNull(registry.definition(32767).componentData());
        assertNull(registry.definition(0));
        assertNull(registry.definition("test:missing"));
        assertTrue(new ItemRegistry(new ItemEntry[0]).entries().isEmpty());
    }

    @Test
    void cookingTraitsReplayBothFactorySchemasAcrossIdChanges() {
        final String componentItem = "minecraft:hopper";
        final String legacyItem = "minecraft:stone";
        final String removedItem = "minecraft:apple";
        final String referencedBlock = "test:block";
        final var firstComponents = new CompoundTag();
        firstComponents.put("minecraft:food", new CompoundTag());
        final var properties = new CompoundTag();
        properties.putString("block", referencedBlock);
        firstComponents.put("item_properties", properties);
        final var placer = new CompoundTag();
        placer.putByte("replaceBlockItem", (byte) 1);
        firstComponents.put("minecraft:block_placer", placer);
        final var firstData = new CompoundTag();
        firstData.put("components", firstComponents);
        final var lastComponents = new CompoundTag();
        lastComponents.put("minecraft:block_placer", new CompoundTag());
        final var lastData = new CompoundTag();
        lastData.put("components", lastComponents);
        final var registry = new ItemRegistry(new ItemEntry[]{
            new ItemEntry(componentItem, 50, false, ItemVersion.None, firstData),
            new ItemEntry(legacyItem, 52, true, ItemVersion.None, firstData),
            new ItemEntry(removedItem, 51, true, ItemVersion.None, firstData),
            new ItemEntry(componentItem, 51, false, ItemVersion.None, lastData)});
        final var traits = registry.cookingProperties(block -> referencedBlock.equals(block) ? block : null);

        assertEquals(new ItemCookingProperties(true, referencedBlock, false), traits.get(componentItem));
        assertEquals(new ItemCookingProperties(true, legacyItem, false), traits.get(legacyItem));
        assertFalse(traits.containsKey(removedItem));
        assertNull(registry.definition(50));
        assertThrows(UnsupportedOperationException.class, traits::clear);
        firstComponents.getValue().clear();
        lastData.getValue().clear();
        assertEquals(traits, registry.cookingProperties(block -> referencedBlock.equals(block) ? block : null));
    }

    @Test
    void constructionFinishesBeforeUpdatesAndNoneFlagsDoNotChangeAnExistingFactory() {
        final String identifier = "test:custom";
        final var components = new CompoundTag();
        final var properties = new CompoundTag();
        properties.putString("block", "test:block");
        components.put("item_properties", properties);
        components.put("minecraft:food", new CompoundTag());
        final var data = new CompoundTag();
        data.put("components", components);
        final var early = new ItemEntry(identifier, 20, false, ItemVersion.None, data);
        final var constructed = entry(identifier, 21, false, ItemVersion.DataDriven);
        final var late = entry(identifier, 22, false, ItemVersion.None);
        final var registry = new ItemRegistry(new ItemEntry[]{early, constructed, late});
        assertEquals(Set.of(identifier), registry.componentItems());
        assertEquals(new ItemCookingProperties(true, "test:block", false),
                registry.cookingProperties(block -> "test:block".equals(block) ? block : null).get(identifier));

        final var legacy = entry(identifier, 23, true, ItemVersion.Legacy);
        final var replaced = new ItemRegistry(new ItemEntry[]{early, constructed, late, legacy});
        assertEquals(Set.of(identifier), replaced.componentItems());
        assertEquals(new ItemCookingProperties(true, "test:block", false),
                replaced.cookingProperties(block -> "test:block".equals(block) ? block : null).get(identifier));
    }

    @Test
    void unknownNoneFactoryUsesTheFirstRuntimeIdFlagAndDoesNotReceiveEarlierComponentData() {
        final String identifier = "test:late";
        final var components = new CompoundTag();
        components.put("minecraft:food", new CompoundTag());
        final var data = new CompoundTag();
        data.put("components", components);
        for (final boolean firstFlag : new boolean[]{false, true}) {
            final var registry = new ItemRegistry(new ItemEntry[]{
                new ItemEntry(identifier, 20, firstFlag, ItemVersion.None, data),
                    entry(identifier, 21, !firstFlag, ItemVersion.None)});
            assertEquals(firstFlag ? Set.of(identifier) : Set.of(), registry.componentItems());
            assertEquals(ItemCookingProperties.NONE,
                    registry.cookingProperties(ignored -> null).get(identifier));
        }
    }

    @Test
    void legacyReferencesPreserveExistingBuiltinFactoriesAndTheirComponentLayout() {
        final String identifier = "minecraft:hopper";
        final var flat = new CompoundTag();
        flat.putInt("minecraft:max_stack_size", 32);
        final var registry = new ItemRegistry(new ItemEntry[]{componentEntry(identifier, 20, ItemVersion.Legacy, flat)});
        assertEquals(Set.of(identifier), registry.componentItems());
        assertEquals(Map.of(identifier, ComponentItemStackingProperties.DEFAULT), registry.stackingProperties());
    }

    @Test
    void advertisedItemsDoNotBecomeBuiltinFactoriesBeforeNetworkConstruction() {
        for (final boolean flag : new boolean[]{false, true}) {
            final var properties = new CompoundTag();
            properties.putInt("max_stack_size", 1);
            final var components = new CompoundTag();
            components.put("item_properties", properties);
            final var data = new CompoundTag();
            data.put("components", components);
            final var registry = new ItemRegistry(new ItemEntry[]{new ItemEntry("minecraft:bundle", 20, flag, ItemVersion.None, data)});
            assertEquals(flag ? Set.of("minecraft:bundle") : Set.of(), registry.componentItems());
            assertEquals(flag ? ComponentItemStackingProperties.DEFAULT : LegacyItemStackingProperties.DEFAULT,
                    registry.stackingProperties().get("minecraft:bundle"));
        }
        final var apple = new ItemRegistry(new ItemEntry[]{entry("minecraft:apple", 20, true, ItemVersion.None)});
        assertTrue(apple.componentItems().isEmpty());
    }

    @Test
    void creativeCategoriesFollowConstructionBeforeOrderedComponentUpdates() {
        final String identifier = "test:category";
        final var first = categoryEntry(identifier, 20, ItemVersion.None, 2);
        final var constructed = categoryEntry(identifier, 21, ItemVersion.DataDriven, 259);
        final var ignoredVersion = categoryEntry(identifier, 22, ItemVersion.Legacy, 260);
        final var registry = new ItemRegistry(new ItemEntry[]{first, constructed, ignoredVersion});
        assertEquals(0, registry.creativeCategory(20));
        assertEquals(0, registry.creativeCategory(21));
        assertEquals(4, registry.creativeCategory(22));
        assertEquals(4, new ItemRegistry(new ItemEntry[]{first}).creativeCategory(20));
        assertEquals(4, new ItemRegistry(new ItemEntry[]{categoryEntry(identifier, 20, ItemVersion.Legacy, 1)}).creativeCategory(20));
        assertEquals(3, new ItemRegistry(new ItemEntry[]{first, constructed}).creativeCategory(21));
    }

    @Test
    void categoryUpdatesRequireIntegerPropertiesAndRetainOmittedProperties() {
        final String identifier = "test:category";
        final var first = categoryEntry(identifier, 20, ItemVersion.DataDriven, -253);
        for (final int type : new int[]{0, 1, 3, 4, 8, 10}) {
            final var properties = new CompoundTag();
            switch (type) {
                case 1 -> properties.putByte("creative_category", (byte) 2);
                case 3 -> properties.putInt("creative_category", 258);
                case 4 -> properties.putLong("creative_category", 2);
                case 8 -> properties.putString("creative_category", "2");
                case 10 -> properties.put("creative_category", new CompoundTag());
                default -> { }
            }
            final var components = new CompoundTag();
            components.put("item_properties", properties);
            final var data = new CompoundTag();
            data.put("components", components);
            final var update = new ItemEntry(identifier, 21, true, ItemVersion.None, data);
            assertEquals(type == 3 ? 2 : 0, new ItemRegistry(new ItemEntry[]{first, update}).creativeCategory(21));
        }
        final var components = new CompoundTag();
        components.putInt("item_properties", 4);
        final var data = new CompoundTag();
        data.put("components", components);
        final var malformed = new ItemEntry(identifier, 21, true, ItemVersion.None, data);
        assertEquals(3, new ItemRegistry(new ItemEntry[]{first, malformed}).creativeCategory(21));
        assertEquals(3, new ItemRegistry(new ItemEntry[]{first, entry(identifier, 21, false, ItemVersion.None)}).creativeCategory(21));
    }

    @Test
    void categoryLookupUsesTheFinalDefinitionAndNativeShortIdentifier() {
        final var first = categoryEntry("test:first", -302, ItemVersion.DataDriven, 1);
        final var replacement = categoryEntry("test:replacement", -302, ItemVersion.DataDriven, 3);
        final var invalid = categoryEntry("test:replacement", -1, ItemVersion.None, 4);
        final var registry = new ItemRegistry(new ItemEntry[]{first, replacement, invalid});
        assertEquals(4, registry.creativeCategory(-302));
        assertEquals(4, registry.creativeCategory(65536 - 302));
        assertEquals(0, registry.creativeCategory(-1));
        assertEquals(0, registry.creativeCategory(0));
        assertEquals(0, registry.creativeCategory(123));
        final var recreated = new ItemRegistry(new ItemEntry[]{first, replacement});
        assertEquals(3, recreated.creativeCategory(-302));
    }

    private static ItemEntry categoryEntry(final String identifier, final int id, final ItemVersion version, final int category) {
        final var properties = new CompoundTag();
        properties.putInt("creative_category", category);
        final var components = new CompoundTag();
        components.put("item_properties", properties);
        final var data = new CompoundTag();
        data.put("components", components);
        return new ItemEntry(identifier, id, true, version, data);
    }

    @Test
    void invalidIdEntriesCanUpdateAnExistingItemWithoutReplacingItsRuntimeId() {
        final String identifier = "test:registered";
        final var components = new CompoundTag();
        components.put("minecraft:food", new CompoundTag());
        final var data = new CompoundTag();
        data.put("components", components);
        final var valid = entry(identifier, 20, false, ItemVersion.Legacy);
        final var registry = new ItemRegistry(new ItemEntry[]{valid,
            new ItemEntry(identifier, -1, true, ItemVersion.None, data),
                entry("test:invalid", -1, true, ItemVersion.None)});
        assertSame(valid, registry.definition(20));
        assertNull(registry.definition(-1));
        assertNull(registry.definition("test:invalid"));
        assertEquals(new ItemCookingProperties(true, null, false),
                registry.cookingProperties(ignored -> null).get(identifier));
    }

    private static ItemEntry entry(final String identifier, final int id, final boolean componentBased, final ItemVersion version) {
        return new ItemEntry(identifier, id, componentBased, version, null);
    }

}
