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
package com.viaversion.viafabricplus.bedrock.screen.ui;

import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;

import com.google.gson.JsonElement;
import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockGuiItemStyle;
import com.viaversion.viafabricplus.bedrock.screen.container.NativeInventoryItemStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.DyedItemColor;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.BedrockMappingData;
import net.raphimc.viabedrock.protocol.model.SavedItemStack;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;

/** Static item controls can appear anywhere. Live stacks still belong to their host. */
public final class NativeUiItem {

    public static final String RENDERER = "inventory_item_renderer";

    private NativeUiItem() {
    }

    static Integer packed(final JsonElement bound, final JsonElement bag) {
        final var value = bound != null ? bound : bag != null && bag.isJsonObject() ? bag.getAsJsonObject().get("#item_id_aux") : null;
        return integer(value);
    }

    private static Integer integer(final JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            return null;
        }
        try {
            return Integer.valueOf(value.getAsString());
        } catch (final NumberFormatException _) {
            return null;
        }
    }

    static BedrockMappingData.JavaItemMapping mapping(final BedrockMappingData mappings, final int packed) {
        final int id = packed >> 16;
        // The high bit of the low word marks an enchantment list.
        final int auxiliary = packed & 0x7FFF;
        if (id > 255) {
            final String name = SavedItemStack.legacyIdentifier((short) id);
            return variant(mappings, name, auxiliary);
        }

        // Block IDs above 255 use negative item IDs. Resolve state before choosing an item variant.
        final int block = id < 0 ? 255 - id : id;
        final var states = mappings.getBedrockLegacyBlockStates();
        final var state = states == null || auxiliary > 63 ? null : states.get(block << 6 | auxiliary);
        final String name = state == null ? mappings.getBedrockLegacyBlocks().inverse().get(block) : state.namespacedIdentifier();
        final var variants = name == null ? null : mappings.getBedrockToJavaBlockItems().get(name);
        if (variants == null) {
            return null;
        }
        if (state != null && variants.containsKey(state)) {
            return variants.get(state);
        }
        // Some modern blocks have no legacy state. Only use an unambiguous default.
        if (auxiliary != 0 || variants.isEmpty()) {
            return null;
        }
        final var first = variants.values().iterator().next();
        return variants.values().stream().allMatch(first::equals) ? first : null;
    }

    private static BedrockMappingData.JavaItemMapping variant(final BedrockMappingData mappings, final String name, final int auxiliary) {
        final var variants = name == null ? null : mappings.getBedrockToJavaMetaItems().get(name);
        if (variants == null) {
            return null;
        }
        final var exact = variants.get(auxiliary);
        return exact != null ? exact : variants.get(null);
    }

    private static String projectileName(final int id) {
        final var connection = ViaFabricPlus.api().userConnection();
        final var rewriter = connection == null ? null : connection.get(ItemRewriter.class);
        return rewriter == null ? null : rewriter.itemIdentifier(id);
    }

    private static ItemStack stack(final BedrockMappingData.JavaItemMapping mapping) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(mapping.identifier())));
    }

    static ItemStack preview(final BedrockMappingData mappings, final int packed, final JsonElement bag) {
        if (packed == -1 || packed == 0) {
            return ItemStack.EMPTY;
        }
        final var mapping = mapping(mappings, packed);
        if (mapping == null) {
            throw new IllegalArgumentException("Unknown inventory_item_renderer ID " + (packed >> 16) + " aux " + (packed & 0x7FFF));
        }
        final var preview = stack(mapping);
        if ((packed & 0x8000) != 0) {
            preview.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        }
        if (bag == null || !bag.isJsonObject()) {
            return preview;
        }
        final var properties = bag.getAsJsonObject();
        final Integer color = integer(properties.get("#item_custom_color"));
        if (color != null && color != -1) {
            preview.set(DataComponents.DYED_COLOR, new DyedItemColor(color & 0xFFFFFF));
        }
        final Integer charged = integer(properties.get("#charged_item"));
        if (charged != null && charged > 0 && preview.is(Items.CROSSBOW)) {
            // Bits 8..23 select the current registry entry. Bit 24 is independent of the item ID.
            final var projectile = variant(mappings, projectileName((short) (charged >> 8)), charged & 0xFF);
            if (projectile != null) {
                preview.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(ItemStackTemplate.fromNonEmptyStack(stack(projectile))));
            }
        }
        return preview;
    }

    public static boolean drawAuthored(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final float alpha) {
        final Integer packed = packed(box.node().get("item_id_aux"), box.node().get("property_bag"));
        if (packed == null) {
            return false;
        }
        final var preview = preview(BedrockProtocol.MAPPINGS, packed, box.node().get("property_bag"));
        if (!preview.isEmpty()) {
            draw(graphics, box, preview, alpha);
        }
        return true;
    }

    public static void draw(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final ItemStack stack, final float alpha) {
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(box.bounds().x(), box.bounds().y());
            graphics.pose().scale(box.bounds().width() / 16, box.bounds().height() / 16);
            NativeInventoryItemStyle.extract((IBedrockGuiItemStyle) graphics, NativeInventoryItemStyle.from(box.node(), alpha),
                    () -> graphics.item(stack, 0, 0));
        } finally {
            graphics.pose().popMatrix();
        }
    }

}
