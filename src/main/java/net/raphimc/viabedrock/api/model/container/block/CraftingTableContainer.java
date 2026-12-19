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
package net.raphimc.viabedrock.api.model.container.block;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.libs.mcstructs.text.TextComponent;

import net.raphimc.viabedrock.api.model.container.CraftingPlacement;
import net.raphimc.viabedrock.api.model.container.InputContainer;
import net.raphimc.viabedrock.api.model.container.NativeCraftingOutput;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.TextProcessingEventOrigin;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.data.generated.bedrock.CustomBlockTags;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.model.recipe.ShapedRecipe;
import net.raphimc.viabedrock.protocol.model.recipe.ShapelessRecipe;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.CraftingDataStorage;
import net.raphimc.viabedrock.protocol.storage.CraftingDataTracker;
import net.raphimc.viabedrock.protocol.storage.CraftingDataTracker.RecipeMatch;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;

import java.util.List;

/**
 * The crafting grid is a temporary input: like the native client, closing the table returns each grid stack to the
 * player inventory through a request before the close, as the server keeps unreturned grid items out of reach.
 */
public final class CraftingTableContainer extends InputContainer {

    private static final int[] GRID = {32, 33, 34, 35, 36, 37, 38, 39, 40};

    public CraftingTableContainer(
            final UserConnection user,
            final byte containerId,
            final TextComponent title,
            final BlockPosition position) {
        super(
                user,
                containerId,
                ContainerType.WORKBENCH,
                title,
                position,
                10,
                CustomBlockTags.WORKBENCH);
    }

    @Override
    public FullContainerName getFullContainerName(final int slot) {
        if (slot >= 32 && slot <= 40) {
            return new FullContainerName(ContainerEnumName.CraftingInputContainer, null);
        }
        if (slot == 50) {
            return new FullContainerName(ContainerEnumName.CraftingOutputPreviewContainer, null);
        }
        throw new IllegalArgumentException("Invalid crafting table slot: " + slot);
    }

    @Override
    protected int[] inputSlots() {
        return GRID;
    }

    @Override
    public int javaSlot(final int slot) {
        return slot == 50 ? 0 : slot >= 32 && slot <= 40 ? slot - 31 : super.javaSlot(slot);
    }

    @Override
    public int bedrockSlot(final int slot) {
        return slot == 0 ? 50 : slot >= 1 && slot <= 9 ? slot + 31 : super.bedrockSlot(slot);
    }

    @Override
    protected int itemIndex(final int slot) {
        return this.javaSlot(slot);
    }

    @Override
    public boolean handleClick(
            final int revision,
            final short javaSlot,
            final byte button,
            final ContainerInput action) {
        if (javaSlot != 0) {
            final boolean handled = super.handleClick(revision, javaSlot, button, action);
            if (handled && javaSlot >= 1 && javaSlot <= 9) {
                this.refreshOutput();
            }
            return handled;
        }
        if (action != ContainerInput.PICKUP && action != ContainerInput.QUICK_MOVE) {
            return false;
        }
        if (action == ContainerInput.PICKUP && (button < 0 || button > 1)) {
            return false;
        }

        final RecipeMatch match =
                this.user.get(CraftingDataTracker.class).getRecipeMatch(this);
        if (match == null) {
            return false;
        }
        return NativeCraftingOutput.handle(this.user, this, this, 32, match,
                revision, action == ContainerInput.QUICK_MOVE, this::updateOutput, this::refreshOutput);
    }

    public boolean handleRecipePlacement(final CraftingDataStorage recipe,
            final boolean maxItems) {
        final InventoryTracker inventory = this.user.get(InventoryTracker.class);
        final InventoryRequestTracker requests = this.user.get(InventoryRequestTracker.class);
        if (!requests.canStartRecipePlacement()) {
            return false;
        }
        final InventoryContainer player = inventory.getInventoryContainer();
        final CraftingPlacement.Placement placement = CraftingPlacement.plan(recipe, 3, 32,
                this, player, maxItems, this.user.get(ItemRewriter.class)::maxStackSize,
                (descriptor, item) -> descriptor.matchesItem(this.user, item));
        if (placement == null) {
            return false;
        }

        final ItemStackRequestInfo request = new ItemStackRequestInfo(
                requests.nextRequestId(), CraftingPlacement.actions(placement, this, player),
                List.of(), TextProcessingEventOrigin.unknown);
        requests.addRequest(new InventoryRequestStorage(request, 0,
                inventory.getHudContainer().copy(), List.of(this.copy(), player.copy())));
        CraftingPlacement.apply(placement, this, player);
        this.refreshOutput();
        PacketFactory.sendJavaContainerSetContent(this.user, player);
        PacketFactory.sendBedrockInventoryRequest(this.user, new ItemStackRequestInfo[] {request});
        return true;
    }

    public void refreshOutput() {
        this.updateOutput();
        PacketFactory.sendJavaContainerSetContent(this.user, this);
    }

    /**
     * Any grid change recomputes the output preview, as the native client derives CraftingOutputPreviewContainer from
     * its grid. A completed transfer batch restores its snapshots and replays the accepted requests, which would
     * otherwise leave the restored empty preview after placing an ingredient.
     */
    @Override
    protected void onSlotChanged(final int slot, final BedrockItem oldItem, final BedrockItem newItem) {
        if (slot >= 1 && slot <= 9 && !oldItem.equals(newItem)) {
            this.updateOutput();
        }
    }

    private void updateOutput() {
        final CraftingDataStorage recipe =
                this.user.get(CraftingDataTracker.class).getRecipeData(this, "crafting_table");
        this.setItem(50, recipe == null ? BedrockItem.empty() : result(recipe).copy());
    }

    private static BedrockItem result(final CraftingDataStorage data) {
        if (data.recipe() instanceof ShapedRecipe recipe) {
            return recipe.getResults().get(0);
        }
        if (data.recipe() instanceof ShapelessRecipe recipe) {
            return recipe.getResults().get(0);
        }
        return BedrockItem.empty();
    }

}
