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
package com.viaversion.viafabricplus.bedrock.creative;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.data.FullMappings;
import com.viaversion.viaversion.api.minecraft.data.StructuredData;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.minecraft.item.data.PotionContents;
import com.viaversion.viaversion.api.minecraft.item.data.PotionEffect;
import com.viaversion.viaversion.api.type.types.item.ItemType1_20_5;
import com.viaversion.viaversion.api.type.types.item.StructuredDataType;
import io.netty.buffer.Unpooled;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.raphimc.viabedrock.api.model.NativeItemStackData;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.CreativeCatalog;
import net.raphimc.viabedrock.protocol.model.ItemEntry;
import net.raphimc.viabedrock.protocol.model.ItemRegistry;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemVersion;
import net.raphimc.viabedrock.protocol.rewriter.ItemDataRewriter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BedrockCreativeCatalogTest {

    @BeforeAll
    static void bootstrap() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        bindTestItemDefaults(Items.LINGERING_POTION);
        bindTestItemDefaults(Items.PAPER);
        Class.forName(StructuredDataKey.class.getName());
    }

    private static void bindTestItemDefaults(final Item item) {
        // The client normally receives these holder defaults from the server's component registry.
        if (!item.builtInRegistryHolder().areComponentsBound()) {
            item.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        }
    }

    @Test
    void preservesPreviewCountAndCompleteComponentsUsingMinecraftWireCodec() throws Exception {
        final var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        final var custom = new CompoundTag();
        custom.putInt("viabedrock:creative_entry", 72);
        final var data = new StructuredDataContainer(new StructuredData<?>[]{
                StructuredData.of(StructuredDataKey.CUSTOM_DATA, custom,
                        BuiltInRegistries.DATA_COMPONENT_TYPE.getId(DataComponents.CUSTOM_DATA)),
                StructuredData.of(StructuredDataKey.POTION_CONTENTS1_21_2,
                        new PotionContents(null, 0x23AABC, new PotionEffect[0], "test"),
                        BuiltInRegistries.DATA_COMPONENT_TYPE.getId(DataComponents.POTION_CONTENTS)),
                StructuredData.of(StructuredDataKey.MAX_STACK_SIZE, 1,
                        BuiltInRegistries.DATA_COMPONENT_TYPE.getId(DataComponents.MAX_STACK_SIZE))});
        final var input = new StructuredItem(BuiltInRegistries.ITEM.getId(Items.LINGERING_POTION), 64, data);
        final var result = BedrockCreativeCatalog.toNative(input,
                registries);
        assertSame(Items.LINGERING_POTION, result.getItem());
        assertEquals(64, result.getCount());
        assertEquals(1, result.getMaxStackSize());
        assertEquals(0x23AABC, result.get(DataComponents.POTION_CONTENTS).customColor().orElseThrow());
        assertEquals("test", result.get(DataComponents.POTION_CONTENTS).customName().orElseThrow());
        assertEquals(72, result.get(DataComponents.CUSTOM_DATA).copyTag().getIntOr("viabedrock:creative_entry", 0));
        assertEquals(64, input.amount());
    }

    @Test
    void preservesCustomItemSnapshotThroughNativeCodecAndCreativeSelection() throws Exception {
        final var nativeData = new CompoundTag();
        nativeData.putString("custom_id", "geysermc:furnace_minecart");
        final var nativeItem = new BedrockItem(5001, (short) 0, (byte) 1, nativeData);
        final var context = new CompoundTag();
        context.put(ItemDataRewriter.BEDROCK_STACK_TAG,
            NativeItemStackData.fromItem(nativeItem).toTag());
        final var data = new StructuredDataContainer(new StructuredData<?>[]{
            StructuredData.of(StructuredDataKey.CUSTOM_DATA, context,
                BuiltInRegistries.DATA_COMPONENT_TYPE.getId(DataComponents.CUSTOM_DATA)),
            StructuredData.of(StructuredDataKey.MAX_STACK_SIZE, 1,
                BuiltInRegistries.DATA_COMPONENT_TYPE.getId(DataComponents.MAX_STACK_SIZE))});
        bindMappings(data);
        final var item = new StructuredItem(BuiltInRegistries.ITEM.getId(Items.PAPER), 1, data);
        final var catalog = new CreativeCatalog(List.of(), List.of(
            new CreativeCatalog.Entry(42, 0, nativeItem, item, true, false)), registry(5001));
        final var result = BedrockCreativeCatalog.toNative(catalog.entries().getFirst().javaItem(),
            RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        assertEquals(1, result.getMaxStackSize());
        final var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(),
            RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        try {
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, result);
            final var componentTypes = new StructuredDataKey<?>[BuiltInRegistries.DATA_COMPONENT_TYPE.size()];
            componentTypes[BuiltInRegistries.DATA_COMPONENT_TYPE.getId(DataComponents.CUSTOM_DATA)] = StructuredDataKey.CUSTOM_DATA;
            componentTypes[BuiltInRegistries.DATA_COMPONENT_TYPE.getId(DataComponents.MAX_STACK_SIZE)] = StructuredDataKey.MAX_STACK_SIZE;
            final var componentCodec = new StructuredDataType();
            final var types = StructuredDataType.class.getDeclaredField("types");
            types.setAccessible(true);
            types.set(componentCodec, componentTypes);
            final var roundTrip = new ItemType1_20_5(componentCodec).read(buffer);
            assertFalse(buffer.isReadable());
            assertEquals(42, catalog.creativeEntry(roundTrip).netId());
            assertEquals(nativeData, catalog.creativeEntry(roundTrip).bedrockItem().tag());
            assertEquals(5001, catalog.creativeEntry(roundTrip).bedrockItem().identifier());
        } finally {
            buffer.release();
        }
    }

    @Test
    void anchorsNativeGroupsToTheirIconsAndKeepsUnknownGroupsInTheirJavaLocation() throws Exception {
        final var icon = mappedItem(3);
        final var catalog = new CreativeCatalog(List.of(
            new CreativeCatalog.Group(2, "flower", new BedrockItem(41), icon)), List.of(
            entry(41, 0, 3), entry(42, 0, 7), entry(43, 5, 9)), registry(41, 42, 43));
        final var entries = BedrockCreativeCatalog.entriesForDisplay(catalog);
        assertEquals(List.of(41, 42), entries.get(3).stream()
            .map(CreativeCatalog.Entry::netId).toList());
        assertFalse(entries.containsKey(7));
        assertEquals(43, entries.get(9).getFirst().netId());
    }

    private static ItemRegistry registry(final int... identifiers) {
        final var entries = new ArrayList<ItemEntry>();
        for (final int identifier : identifiers) {
            entries.add(new ItemEntry("test:item" + identifier, identifier, false, ItemVersion.Legacy, null));
        }
        return new ItemRegistry(entries.toArray(ItemEntry[]::new));
    }

    private static CreativeCatalog.Entry entry(final int netId, final int group,
                                                final int javaId) throws Exception {
        return new CreativeCatalog.Entry(netId, group,
            new BedrockItem(netId), mappedItem(javaId), false, true);
    }

    private static StructuredItem mappedItem(final int javaId) throws Exception {
        final var data = new StructuredDataContainer();
        bindMappings(data);
        return new StructuredItem(javaId, 1, data);
    }

    private static void bindMappings(final StructuredDataContainer data) throws Exception {
        final var mappings = (FullMappings) Proxy.newProxyInstance(
            FullMappings.class.getClassLoader(),
            new Class<?>[]{FullMappings.class}, (_, method, args) -> {
                if (method.getName().equals("id")) {
                    final var type = BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(Identifier.parse((String) args[0]));
                    return type != null ? BuiltInRegistries.DATA_COMPONENT_TYPE.getId(type) : 0;
                }
                return 0;
            });
        final var lookup = StructuredDataContainer.class.getDeclaredField("lookup");
        lookup.setAccessible(true);
        lookup.set(data, mappings);
    }

}
