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
package net.raphimc.viabedrock.api.model.container.block;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.libs.mcstructs.text.TextComponent;

import net.raphimc.viabedrock.api.model.container.InputContainer;
import net.raphimc.viabedrock.api.model.container.NativeCraftingOutput;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestSlotInfo;
import net.raphimc.viabedrock.protocol.model.recipe.ShapelessRecipe;
import net.raphimc.viabedrock.protocol.storage.CraftingDataStorage;
import net.raphimc.viabedrock.protocol.storage.CraftingDataTracker;

import java.util.ArrayList;
import java.util.List;

/**
 * The stonecutter input is temporary: like the native client, closing the screen returns it to the player inventory
 * through a request, as the server keeps an unreturned input out of reach. The native client also reports the first
 * recipe twice when the screen opens and before each request that moves an item into or out of the input, including
 * that return, so the server resets its selection at the same points. A craft only consumes the input and sends no
 * report here; no native capture shows a report before a craft.
 */
public final class StonecutterContainer extends InputContainer {

    private static final int[] INPUT = {3};

    private List<CraftingDataStorage> availableRecipes = List.of();
    private int selectedRecipe;

    public StonecutterContainer(
            final UserConnection user,
            final byte containerId,
            final TextComponent title,
            final BlockPosition position) {
        super(
                user,
                containerId,
                ContainerType.STONECUTTER,
                title,
                position,
                2,
                "stonecutter_block",
                "stonecutter");
    }

    @Override
    protected int[] inputSlots() {
        return INPUT;
    }

    /** Report the first recipe as the native client does when the screen opens. */
    public void reportOpened() {
        this.reportFirstRecipe();
    }

    @Override
    public FullContainerName getFullContainerName(final int slot) {
        return switch (slot) {
            case 3 -> new FullContainerName(ContainerEnumName.StonecutterInputContainer, null);
            case 50 ->
                new FullContainerName(
                            ContainerEnumName.StonecutterResultPreviewContainer, null);
            default -> throw new IllegalArgumentException("Invalid stonecutter slot: " + slot);
        };
    }

    @Override
    public int javaSlot(final int slot) {
        return slot == 3 ? 0 : slot == 50 ? 1 : super.javaSlot(slot);
    }

    @Override
    public int bedrockSlot(final int slot) {
        return slot == 0 ? 3 : slot == 1 ? 50 : super.bedrockSlot(slot);
    }

    @Override
    protected int itemIndex(final int slot) {
        return this.javaSlot(slot);
    }

    @Override
    public boolean canTakeItem(final int slot, final int amount) {
        return slot != 50 && super.canTakeItem(slot, amount);
    }

    @Override
    public boolean canPlaceItem(final int slot, final BedrockItem item, final int amount) {
        return slot != 50 && super.canPlaceItem(slot, item, amount);
    }

    @Override
    public boolean handleClick(
            final int revision,
            final short javaSlot,
            final byte button,
            final ContainerInput action) {
        if (javaSlot != 1) {
            final boolean handled = super.handleClick(revision, javaSlot, button, action);
            if (handled && javaSlot == 0) {
                this.refreshInput();
            }
            return handled;
        }
        this.updateRecipes();
        if (this.selectedRecipe < 0 || this.selectedRecipe >= this.availableRecipes.size()) {
            return false;
        }
        final CraftingDataStorage recipe = this.availableRecipes.get(this.selectedRecipe);
        final ShapelessRecipe shapeless = (ShapelessRecipe) recipe.recipe();
        final int amount = shapeless.getIngredients().getFirst().amount();
        if (amount <= 0 || shapeless.getResults().size() != 1) {
            return false;
        }
        final var match = new CraftingDataTracker.RecipeMatch(recipe, new int[]{amount});
        return NativeCraftingOutput.handle(this.user, this, this, 3, match,
                revision, action, button, this::updateOutput, this::refreshInput);
    }

    @Override
    public boolean handleButtonClick(final int button) {
        this.updateRecipes();
        if (button < 0 || button >= this.availableRecipes.size()) {
            return false;
        }
        this.selectedRecipe = button;
        this.refreshOutput();
        // A second click on the selected cell is a new intent. Server selections never enter this path.
        PacketFactory.sendBedrockStonecutterSelection(this.user, this.containerId(), button);
        return true;
    }

    /** Report the first recipe before requests that move an item into or out of the input, as the native client does. */
    public void beforeRequests(final ItemStackRequestInfo[] requests) {
        for (final ItemStackRequestInfo request : requests) {
            for (final ItemStackRequestAction action : request.actions()) {
                if (touchesInput(action)) {
                    this.reportFirstRecipe();
                    return;
                }
            }
        }
    }

    private static boolean touchesInput(final ItemStackRequestAction action) {
        if (action instanceof ItemStackRequestAction.TakeAction take) {
            return isInput(take.source()) || isInput(take.destination());
        } else if (action instanceof ItemStackRequestAction.PlaceAction place) {
            return isInput(place.source()) || isInput(place.destination());
        } else if (action instanceof ItemStackRequestAction.SwapAction swap) {
            return isInput(swap.source()) || isInput(swap.destination());
        } else if (action instanceof ItemStackRequestAction.DropAction drop) {
            return isInput(drop.item());
        }
        return false;
    }

    private static boolean isInput(final ItemStackRequestSlotInfo slot) {
        return slot.container().name() == ContainerEnumName.StonecutterInputContainer;
    }

    private void reportFirstRecipe() {
        this.selectedRecipe = 0;
        PacketFactory.sendBedrockStonecutterSelection(this.user, this.containerId(), 0);
        PacketFactory.sendBedrockStonecutterSelection(this.user, this.containerId(), 0);
    }

    public boolean applyServerSelection(final int recipeIndex) {
        this.updateRecipes();
        if (recipeIndex < -1 || recipeIndex >= this.availableRecipes.size()) {
            return false;
        }
        this.selectedRecipe = recipeIndex;
        this.refreshOutput();
        return true;
    }

    public void refreshInput() {
        this.updateRecipes();
        this.refreshOutput();
    }

    private void updateRecipes() {
        final BedrockItem input = this.getItem(3);
        final List<CraftingDataStorage> matches = new ArrayList<>();
        for (final CraftingDataStorage data : this.user.get(CraftingDataTracker.class).getCraftingDataList()) {
            if (!(data.recipe() instanceof ShapelessRecipe recipe)
                    || !"stonecutter".equals(recipe.getRecipeTag())
                    || recipe.getIngredients().size() != 1
                    || recipe.getResults().isEmpty()) {
                continue;
            }
            if (recipe.getIngredients().get(0).matchesItem(this.user, input)) {
                matches.add(data);
            }
        }
        this.availableRecipes = List.copyOf(matches);
        if (this.selectedRecipe >= this.availableRecipes.size()) {
            this.selectedRecipe = 0;
        }
    }

    private void refreshOutput() {
        this.updateOutput();
        PacketFactory.sendJavaContainerSetContent(this.user, this);
    }

    private void updateOutput() {
        final BedrockItem input = this.getItem(3);
        final ShapelessRecipe recipe = this.selectedRecipe < 0 || this.selectedRecipe >= this.availableRecipes.size() ? null
                : (ShapelessRecipe) this.availableRecipes.get(this.selectedRecipe).recipe();
        final BedrockItem result = recipe == null || input.amount() < recipe.getIngredients().get(0).amount()
                ? BedrockItem.empty() : recipe.getResults().get(0).copy();
        this.setItem(50, result);
    }

}
