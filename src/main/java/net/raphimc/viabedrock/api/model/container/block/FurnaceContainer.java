/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2025 RK_01/RaphiMC and contributors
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

import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.model.container.FurnaceRecipePlacement;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.model.recipe.ShapelessRecipe;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.CraftingDataStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.TextProcessingEventOrigin;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.data.generated.bedrock.CustomBlockTags;
import net.raphimc.viabedrock.protocol.model.FullContainerName;

import java.util.List;

public class FurnaceContainer extends Container {

    public FurnaceContainer(
            final UserConnection user, final byte containerId, final TextComponent title, final BlockPosition position) {
        super(
                user,
                containerId,
                ContainerType.FURNACE,
                title,
                position,
                3,
                CustomBlockTags.FURNACE);
    }

    public FurnaceContainer(
            final UserConnection user,
            final byte containerId,
            final ContainerType type,
            final TextComponent title,
            final BlockPosition position,
            final String... validBlockTags) {
        super(user, containerId, type, title, position, 3, validBlockTags);
    }

    public boolean acceptsRecipe(final CraftingDataStorage data) {
        if (data == null || !(data.recipe() instanceof ShapelessRecipe recipe)
                || recipe.getIngredients().size() != 1 || recipe.getResults().isEmpty()) {
            return false;
        }
        final String tag = switch (this.type()) {
            case FURNACE -> "furnace";
            case BLAST_FURNACE -> "blast_furnace";
            case SMOKER -> "smoker";
            default -> throw new IllegalStateException("Not a cooking container");
        };
        return tag.equals(recipe.getRecipeTag());
    }

    public boolean handleRecipePlacement(final CraftingDataStorage data, final boolean maxItems) {
        final InventoryTracker inventory = this.user.get(InventoryTracker.class);
        final InventoryRequestTracker requests = this.user.get(InventoryRequestTracker.class);
        if (inventory.getCurrentContainer() != this || inventory.getPendingCloseContainer() != null
                || !requests.canStartRecipePlacement()
                || !inventory.getHudContainer().getItem(0).isEmpty()) {
            return false;
        }
        final InventoryContainer player = inventory.getInventoryContainer();
        final var items = this.user.get(ItemRewriter.class);
        final var plan = FurnaceRecipePlacement.plan(data, this, player, maxItems,
                items::maxStackSize, (descriptor, item) -> descriptor.matchesItem(this.user, item));
        if (plan == null) {
            return false;
        }
        if (!plan.hasTransfers()) {
            return true;
        }
        final int requestId = requests.nextRequestId();
        final ItemStackRequestInfo request = new ItemStackRequestInfo(requestId,
                plan.actions(requestId), List.of(), TextProcessingEventOrigin.unknown);
        requests.addRequest(new InventoryRequestStorage(request, 0,
                inventory.getHudContainer().copy(), List.of(this.copy(), player.copy())));
        plan.apply(this, player);
        PacketFactory.sendJavaContainerSetContent(this.user, this);
        PacketFactory.sendJavaContainerSetContent(this.user, player);
        PacketFactory.sendBedrockInventoryRequest(this.user, new ItemStackRequestInfo[]{request});
        return true;
    }

    @Override
    public FullContainerName getFullContainerName(final int slot) {
        return switch (slot) {
            case 0 -> new FullContainerName(ContainerEnumName.FurnaceIngredientContainer, null);
            case 1 -> new FullContainerName(ContainerEnumName.FurnaceFuelContainer, null);
            case 2 -> new FullContainerName(ContainerEnumName.FurnaceResultContainer, null);
            default ->
                    throw new IllegalArgumentException(
                            "Invalid slot for Furnace Container: " + slot);
        };
    }

    @Override
    public short translateContainerData(final int containerData) {
        return switch (containerData) {
            case 0 -> 2; // Progress arrow
            case 1 -> 0; // Fuel progress
            case 2 -> 1; // Max fuel progress
            case 3 -> 3; // Max progress arrow
            default -> -1; // Unknown
        };
    }

}
