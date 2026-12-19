/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.UserConnection;
import net.raphimc.viabedrock.api.model.container.block.CraftingTableContainer;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.recipe.RecipeType;
import net.raphimc.viabedrock.protocol.model.recipe.ShapelessRecipe;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CraftingTableOutputTest {

    @Test
    void replayedIngredientAfterRestoredSnapshotShowsTheResult() {
        final Map<Class<?>, Object> storage = new HashMap<>();
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
                new Class<?>[]{UserConnection.class}, (proxy, method, args) -> method.getName().equals("get") ? storage.get(args[0]) : null);
        storage.put(InventoryTracker.class, new InventoryTracker(user));
        storage.put(InventoryRequestTracker.class, new InventoryRequestTracker(user));
        storage.put(ItemRewriter.class, mock(ItemRewriter.class));
        final BedrockItem planks = new BedrockItem(5);
        planks.setAmount(4);
        final var recipe = new ShapelessRecipe("minecraft:oak_planks", UUID.randomUUID(), "crafting_table", 0, List.of(), List.of(planks));
        final var data = new CraftingDataStorage(RecipeType.SHAPELESS, 1, recipe, true);
        final CraftingDataTracker recipes = mock(CraftingDataTracker.class);
        storage.put(CraftingDataTracker.class, recipes);
        final var table = new CraftingTableContainer(user, (byte) 5, null, null);
        when(recipes.getRecipeData(any(), eq("crafting_table"))).thenAnswer(call -> table.getItem(32).isEmpty() ? null : data);

        // A completed transfer batch restores the snapshot taken before the log was placed, then replays the accepted place.
        table.setItems(BedrockItem.emptyArray(table.size()));
        assertTrue(table.getItem(50).isEmpty());
        final BedrockItem log = new BedrockItem(17);
        log.setAmount(1);
        table.setItem(32, log);
        assertEquals(planks, table.getItem(50));
        table.setItem(32, BedrockItem.empty());
        assertTrue(table.getItem(50).isEmpty());
    }

}
