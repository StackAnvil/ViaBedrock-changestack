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
package com.viaversion.viafabricplus.bedrock.screen.container;

import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import java.util.Map;
import java.util.Set;
import java.util.List;
import java.util.ArrayList;
import java.util.stream.IntStream;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.libs.gson.JsonObject;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.IntArrayTag;
import net.raphimc.viabedrock.api.model.NativeBundleTooltipData;
import net.raphimc.viabedrock.api.model.NativeBundleTooltipItems;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import com.viaversion.viafabricplus.bedrock.creative.BedrockCreativeCatalog;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.BundleContents;
import net.raphimc.viabedrock.protocol.rewriter.ItemDataRewriter;
import net.raphimc.viabedrock.api.model.NativeItemStackData;
import net.raphimc.viabedrock.api.model.NativeItemHoverText;
import net.raphimc.viabedrock.api.model.NativeItemStorageData;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class NativeInventoryItemPresentationTest {

    @BeforeAll
    static void bootstrap() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        Class.forName(StructuredDataKey.class.getName());
        if (!Items.IRON_INGOT.builtInRegistryHolder().areComponentsBound()) {
            Items.IRON_INGOT.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        }
        if (!Items.BUNDLE.builtInRegistryHolder().areComponentsBound()) {
            Items.BUNDLE.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        }
    }

    @Test
    void usesTheCoreDescriptionWithoutReplacingItsNativeStylesWithJavaLore() {
        final var item = mock(ItemStack.class);
        when(item.isEmpty()).thenReturn(false);
        final var custom = new CompoundTag();
        final String text = "§o§bTitle§r\n§r§9Protection IV§r§r\n§9+3 Armor§r\n\nDyed\n§5§oDetails";
        custom.putString(NativeItemHoverText.RETAINED_TEXT_TAG, text);
        assertEquals(text, NativeInventoryItemPresentation.hover(item, custom));
        custom.putString(NativeItemHoverText.RETAINED_TEXT_TAG, "x".repeat(32769));
        assertNull(NativeInventoryItemPresentation.hover(item, custom));
        when(item.isEmpty()).thenReturn(true);
        assertEquals("", NativeInventoryItemPresentation.hover(item, custom));
    }

    @Test
    void physicalPreviewsDecodeIndependentlyOfJavaBundleContentsAndFeedAuthoredScenes() {
        final var source = bundle(List.of(0, 255, 0, 2), Map.of(
                1, new NativeBundleTooltipItems.Preview("§dFirst physical item", new StructuredItem(BuiltInRegistries.ITEM.getId(Items.IRON_INGOT), 255, new StructuredDataContainer())),
                3, new NativeBundleTooltipItems.Preview("Last physical item", new StructuredItem(BuiltInRegistries.ITEM.getId(Items.IRON_INGOT), 2, new StructuredDataContainer()))));
        final List<ItemStack> converted = new ArrayList<>();
        final var decoded = NativeInventoryItemPresentation.bundleTooltip(source, item -> {
            final var preview = BedrockCreativeCatalog.toNative(item, RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
            converted.add(preview);
            return preview;
        });
        assertNotNull(decoded);
        assertEquals(0, source.get(DataComponents.BUNDLE_CONTENTS).size());
        assertEquals(4, decoded.items().size());
        assertTrue(decoded.item(0).isEmpty());
        assertTrue(decoded.item(2).isEmpty());
        converted.forEach(item -> item.setCount(1));
        decoded.items().get(1).setCount(1);
        assertSame(Items.IRON_INGOT, decoded.item(1).getItem());
        assertEquals(255, decoded.item(1).getCount());
        assertEquals(2, decoded.item(3).getCount());
        final var view = decoded.view(2, 1, false, 2, false);
        assertEquals(List.of(0, 255, 0, 2), view.contents().amounts());
        assertEquals("Last physical item", view.items().get(3).primaryName());
        assertEquals(255, view.items().get(1).presentation().get("#inventory_stack_count").getAsInt());
        final var kind = ContainerUi.Kind.CHEST_3_ROWS;
        final var ui = ContainerUi.forContext(new ResourcePackStorage(List.of()).getJsonUiProgram(), new ContainerUi.Title("Chest", false), false);
        final var presentation = new NativeContainerPresentation(ui, kind, List.of());
        final var empty = NativeInventoryItemPresentation.values(ItemStack.EMPTY, false, false);
        final var slots = IntStream.range(0, 63).mapToObj(slot -> new ContainerUi.Slot(slot, empty)).toList();
        final var frame = presentation.resolve(7, "Chest", slots, Map.of(), false, view);
        final var controls = nodes(frame.scene().getAsJsonObject("root"));
        assertTrue(controls.stream().anyMatch(node -> node.has("text") && node.get("text").isJsonPrimitive()
                && node.get("text").getAsString().equals("§dOriginal bundle")));
        final var physical = controls.stream().filter(node -> node.has("bundle_slot")).toList();
        assertFalse(physical.isEmpty());
        assertTrue(physical.stream().noneMatch(node -> node.has("inventory_slot") || node.has("inventory_actions")));
        assertTrue(physical.stream().anyMatch(node -> node.get("bundle_slot").getAsInt() == 3));
        final var icons = physical.stream().filter(node -> node.has("renderer")
                && node.get("renderer").getAsString().equals("inventory_item_renderer")).toList();
        assertFalse(icons.isEmpty());
        for (final var icon : icons) {
            final var stack = decoded.item(renderedNode(icon));
            final int slot = icon.get("bundle_slot").getAsInt();
            assertEquals(slot == 1 ? 255 : 2, stack.getCount());
            assertSame(Items.IRON_INGOT, stack.getItem());
            assertEquals(slot == 1 ? "99+" : "2", NativeInventoryItemPresentation.countText(stack.getCount(), null));
            stack.setCount(1);
            assertEquals(slot == 1 ? 255 : 2, decoded.item(renderedNode(icon)).getCount());
        }
        // Rendering and input admission remain explicit until the native screen can consume these views.
        assertThrows(IllegalArgumentException.class, () -> NativeInventoryItemPresentation.requireTooltip(source));
    }

    @Test
    void renderedBundleReferencesRejectStaleIdentitiesHolesAndTruncatedIndices() {
        final var source = bundle(List.of(0, 255, 0, 2), Map.of(
                1, new NativeBundleTooltipItems.Preview("First", new StructuredItem(7, 255, new StructuredDataContainer())),
                3, new NativeBundleTooltipItems.Preview("Last", new StructuredItem(7, 2, new StructuredDataContainer()))));
        final var decoded = NativeInventoryItemPresentation.bundleTooltip(source, item -> new ItemStack(Items.IRON_INGOT, item.amount()));
        final var reference = new JsonObject();
        reference.addProperty("bundle_identity", 7);
        reference.addProperty("bundle_slot", 3);
        assertEquals(2, decoded.item(renderedNode(reference)).getCount());
        for (final int slot : List.of(-1, 0, 2, 4, Integer.MAX_VALUE)) {
            reference.addProperty("bundle_slot", slot);
            assertThrows(IllegalArgumentException.class, () -> decoded.item(renderedNode(reference)));
        }
        reference.addProperty("bundle_slot", 1.5);
        assertThrows(IllegalArgumentException.class, () -> decoded.item(renderedNode(reference)));
        reference.addProperty("bundle_slot", "1");
        assertThrows(IllegalArgumentException.class, () -> decoded.item(renderedNode(reference)));
        reference.addProperty("bundle_slot", 1);
        reference.addProperty("bundle_identity", 8);
        assertThrows(IllegalArgumentException.class, () -> decoded.item(renderedNode(reference)));
        reference.addProperty("bundle_identity", 7);
        reference.addProperty("inventory_slot", 1);
        assertThrows(IllegalArgumentException.class, () -> decoded.item(renderedNode(reference)));
    }

    private static NativeUiScene.Node renderedNode(final JsonObject reference) {
        return NativeUiScene.parse("{\"format\":1,\"root\":" + reference + "}", Set.of("inventory_item_renderer")).root();
    }

    @Test
    void missingMalformedAndMismatchedTablesNeverBecomeEmptyOrCompactedNativeViews() {
        final var empty = bundle(List.of(0, 0), Map.of());
        assertNotNull(NativeInventoryItemPresentation.bundleTooltip(empty, _ -> {
            throw new AssertionError("Empty table decoded an item");
        }));
        final var source = bundle(List.of(0, 2), Map.of(1,
                new NativeBundleTooltipItems.Preview("Native", new StructuredItem(7, 2, new StructuredDataContainer()))));
        assertThrows(IllegalArgumentException.class, () -> NativeInventoryItemPresentation.bundleTooltip(source, _ -> new ItemStack(Items.IRON_INGOT, 1)));
        final var custom = source.get(DataComponents.CUSTOM_DATA).copyTag();
        final var tooltip = (CompoundTag) custom.get(NativeBundleTooltipData.TAG);
        tooltip.putIntArray("amounts", new int[]{0, 1});
        source.set(DataComponents.CUSTOM_DATA, CustomData.of(custom));
        assertThrows(IllegalArgumentException.class, () -> NativeInventoryItemPresentation.bundleTooltip(source, item -> new ItemStack(Items.IRON_INGOT, item.amount())));
        tooltip.putIntArray("amounts", new int[]{0, 2});
        tooltip.put(NativeBundleTooltipItems.TAG, new ByteArrayTag(new byte[0]));
        source.set(DataComponents.CUSTOM_DATA, CustomData.of(custom));
        assertThrows(IllegalArgumentException.class, () -> NativeInventoryItemPresentation.bundleTooltip(source, item -> new ItemStack(Items.IRON_INGOT, item.amount())));
        tooltip.remove(NativeBundleTooltipItems.TAG);
        source.set(DataComponents.CUSTOM_DATA, CustomData.of(custom));
        assertThrows(IllegalArgumentException.class, () -> NativeInventoryItemPresentation.bundleTooltip(source, item -> new ItemStack(Items.IRON_INGOT, item.amount())));
    }

    private static ItemStack bundle(final List<Integer> counts, final Map<Integer, NativeBundleTooltipItems.Preview> items) {
        final var stack = new ItemStack(Items.BUNDLE);
        stack.set(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY);
        final var custom = new CompoundTag();
        final var data = new CompoundTag();
        data.putInt("version", NativeBundleTooltipData.VERSION);
        data.putInt("identity", 7);
        data.putInt("viewable_slots", 12);
        data.put("amounts", new IntArrayTag(counts.stream().mapToInt(Integer::intValue).toArray()));
        data.putString("primary_name", "§dOriginal bundle");
        data.putString("empty_description", "Native description");
        data.put(NativeBundleTooltipItems.TAG, new ByteArrayTag(new NativeBundleTooltipItems(7, counts.size(), items).encode()));
        custom.put(NativeBundleTooltipData.TAG, data);
        final var storage = new CompoundTag();
        storage.putInt("version", NativeItemStorageData.VERSION);
        storage.putInt("modifier", 4);
        storage.putInt("capacity", 64);
        storage.putInt("weight", counts.stream().mapToInt(Integer::intValue).sum());
        custom.put(NativeItemStorageData.TAG, storage);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(custom));
        return stack;
    }

    private static List<JsonObject> nodes(final JsonObject root) {
        final List<JsonObject> result = new ArrayList<>();
        result.add(root);
        if (root.has("children")) {
            root.getAsJsonArray("children").forEach(child -> result.addAll(nodes(child.getAsJsonObject())));
        }
        return result;
    }

    @Test
    void authoredLabelsCapNativeCountsWithoutChangingNumericBindingsOrQuickcraftText() {
        final Map<Integer, String> reference = Map.of(
                -1, "", 0, "", 1, "", 2, "2", 9, "9", 10, "10", 99, "99", 100, "99+", 255, "99+", Integer.MAX_VALUE, "99+");
        reference.forEach((count, text) -> assertEquals(text, NativeInventoryItemPresentation.countText(count, null)));
        final var stack = mock(ItemStack.class);
        when(stack.getCount()).thenReturn(100);
        assertEquals(100, NativeInventoryItemPresentation.values(stack, false, false).get("#inventory_stack_count").getAsInt());
        assertEquals("§e64", NativeInventoryItemPresentation.countText(100, "§e64"));
        assertEquals("", NativeInventoryItemPresentation.countText(100, ""));
    }

    @Test
    void retainedTypedLockModesKeepSlotAndCursorScopesWithoutNumericCoercion() {
        final var stack = mock(ItemStack.class);
        when(stack.getCount()).thenReturn(8);
        when(stack.getMaxDamage()).thenReturn(100);
        when(stack.getDamageValue()).thenReturn(35);
        when(stack.isDamageableItem()).thenReturn(true);
        when(stack.isDamaged()).thenReturn(true);
        final var data = new CompoundTag();
        final var snapshot = new CompoundTag();
        snapshot.putInt("version", NativeItemStackData.VERSION);
        data.put(ItemDataRewriter.BEDROCK_STACK_TAG, snapshot);
        assertEquals(0, NativeInventoryItemPresentation.lock(data));
        final var userData = new CompoundTag();
        snapshot.put("user_data", userData);
        for (final int mode : new int[] {0, 1, 2, 3, 255}) {
            userData.putByte("minecraft:item_lock", (byte) mode);
            when(stack.get(DataComponents.CUSTOM_DATA)).thenReturn(CustomData.of(data));
            assertEquals(mode, NativeInventoryItemPresentation.lock(data));
            if (mode != 0) {
                assertThrows(IllegalArgumentException.class, () -> NativeInventoryItemPresentation.values(stack, false, null));
                final var shown = NativeInventoryItemPresentation.values(stack, false, true);
                assertEquals(mode == 1, shown.get("#item_lock_in_slot").getAsBoolean());
                assertEquals(mode == 2, shown.get("#item_lock_in_inventory").getAsBoolean());
                assertTrue(shown.get("#item_lock").getAsBoolean());
                assertFalse(NativeInventoryItemPresentation.values(stack, true, false)
                    .get("#inventory_selected_item_lock_in_inventory").getAsBoolean());
                continue;
            }
            final var slot = NativeInventoryItemPresentation.values(stack, false, null);
            final var cursor = NativeInventoryItemPresentation.values(stack, true, null);
            assertFalse(slot.get("#item_lock_in_slot").getAsBoolean());
            assertFalse(cursor.get("#inventory_selected_item_lock_in_inventory").getAsBoolean());
            assertFalse(slot.get("#item_lock").getAsBoolean());
            assertEquals(8, slot.get("#inventory_stack_count").getAsInt());
            assertEquals(65, slot.get("#item_durability_current_amount").getAsInt());
            assertFalse(slot.containsKey("#inventory_selected_item_lock_in_inventory"));
            assertFalse(slot.containsKey("#item_storage_visible"));
        }
        userData.putInt("minecraft:item_lock", 1);
        assertEquals(0, NativeInventoryItemPresentation.lock(data));
        userData.putString("minecraft:item_lock", "2");
        assertEquals(0, NativeInventoryItemPresentation.lock(data));
        snapshot.putInt("version", NativeItemStackData.VERSION + 1);
        assertThrows(IllegalArgumentException.class, () -> NativeInventoryItemPresentation.lock(data));
        when(stack.has(DataComponents.BUNDLE_CONTENTS)).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> NativeInventoryItemPresentation.values(stack, false, null));
    }

    @Test
    void nativeStorageBindingsKeepTheirSnapshotInsteadOfReadingJavaBundleWeight() {
        final var stack = new ItemStack(Items.BUNDLE);
        stack.set(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY);
        final var data = new CompoundTag();
        final var storage = new CompoundTag();
        storage.putInt("version", NativeItemStorageData.VERSION);
        storage.putInt("modifier", 4);
        storage.putInt("weight", 22);
        storage.putInt("capacity", 64);
        data.put(NativeItemStorageData.TAG, storage);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        final var slot = NativeInventoryItemPresentation.values(stack, false, false);
        assertTrue(slot.get("#item_storage_visible").getAsBoolean());
        assertEquals(22F, slot.get("#item_storage_current_amount").getAsFloat());
        assertEquals(64F, slot.get("#item_storage_total_amount").getAsFloat());
        assertFalse(slot.containsKey("#selected_item_storage_current_amount"));
        assertEquals(22F, NativeInventoryItemPresentation.values(stack, true, false)
                .get("#selected_item_storage_current_amount").getAsFloat());
        assertThrows(IllegalArgumentException.class, () -> NativeInventoryItemPresentation.requireTooltip(stack));
        storage.putInt("weight", 0);
        data.put(NativeItemStorageData.TAG, storage);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        assertFalse(NativeInventoryItemPresentation.values(stack, false, false).get("#item_storage_visible").getAsBoolean());
        storage.putInt("version", NativeItemStorageData.VERSION + 1);
        data.put(NativeItemStorageData.TAG, storage);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        assertThrows(IllegalArgumentException.class, () -> NativeInventoryItemPresentation.values(stack, false, false));
        stack.remove(DataComponents.CUSTOM_DATA);
        assertThrows(IllegalArgumentException.class, () -> NativeInventoryItemPresentation.values(stack, false, false));
    }

}
