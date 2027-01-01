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

import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.world.item.ItemStack;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.api.resourcepack.ui.BundleTooltipUi;
import java.util.Set;
import java.util.HashMap;

/** Different native menu controllers share one renderer and the genuine Java inventory event path. */
sealed interface NativeInventoryPresentation permits NativeContainerPresentation, NativeCookingPresentation, NativePlayerPresentation {

    default Frame resolve(final int menuId, final String title, final List<ContainerUi.Slot> slots,
                          final Map<String, JsonElement> cursor, final Boolean showTags) {
        return this.resolve(menuId, title, slots, cursor, showTags, BundleTooltipUi.View.inactive());
    }

    Frame resolve(int menuId, String title, List<ContainerUi.Slot> slots, Map<String, JsonElement> cursor,
                  Boolean showTags, BundleTooltipUi.View tooltip);

    static List<ContainerUi.Slot> previewSlots(final List<ContainerUi.Slot> slots, final Map<Integer, ItemStack> previews,
                                               final Boolean showTags, final Map<Integer, ItemStack> ghosts) {
        if (previews.isEmpty()) {
            return slots;
        }
        return slots.stream().map(slot -> {
            final var ghost = previews.get(slot.javaSlot());
            if (ghost == null || slot.presentation().get("#inventory_stack_count").getAsInt() != 0) {
                return slot;
            }
            final Map<String, JsonElement> values = new HashMap<>(slot.presentation());
            values.putAll(NativeInventoryItemPresentation.values(ghost, false, showTags));
            values.put("#container_item_background", new JsonPrimitive(3));
            ghosts.put(slot.javaSlot(), ghost);
            return new ContainerUi.Slot(slot.javaSlot(), values);
        }).toList();
    }

    long revision();

    record Frame(JsonObject scene, int containerSlots, Map<Integer, ItemStack> recipes, Map<Integer, Set<String>> recipeActions,
                 Map<Integer, ItemStack> craftingPreview, NativeOpeningLayout prepared) {
        Frame(final JsonObject scene, final int containerSlots, final Map<Integer, ItemStack> recipes,
                     final Map<Integer, Set<String>> recipeActions) {
            this(scene, containerSlots, recipes, recipeActions, Map.of(), null);
        }

        public Frame {
            if (scene == null || containerSlots < 0) {
                throw new IllegalArgumentException("Invalid native inventory frame");
            }
            final Map<Integer, ItemStack> stacks = new HashMap<>();
            recipes.forEach((id, item) -> stacks.put(id, item.copy()));
            recipes = Map.copyOf(stacks);
            Objects.requireNonNull(recipeActions);
            final Map<Integer, Set<String>> actions = new HashMap<>();
            recipeActions.forEach((id, values) -> actions.put(id, Set.copyOf(values)));
            recipeActions = Map.copyOf(actions);
            final Map<Integer, ItemStack> ghosts = new HashMap<>();
            craftingPreview.forEach((slot, item) -> ghosts.put(slot, item.copy()));
            craftingPreview = Map.copyOf(ghosts);
        }
    }

}
