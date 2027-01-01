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

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.libs.mcstructs.text.TextComponent;

import net.raphimc.viabedrock.api.model.container.InputContainer;
import net.raphimc.viabedrock.api.model.container.ResultDestination;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.TextProcessingEventOrigin;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.data.generated.bedrock.CustomBlockTags;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.model.recipe.RecipeType;
import net.raphimc.viabedrock.protocol.model.recipe.SmithingRecipe;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.CraftingDataStorage;
import net.raphimc.viabedrock.protocol.storage.CraftingDataTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.storage.TrimDataStorage;

import java.util.List;

public class SmithingContainer extends InputContainer {

    public static final int RESULT_SLOT = 50;
    public static final int INPUT_SLOT = 51;
    public static final int MATERIAL_SLOT = 52;
    public static final int TEMPLATE_SLOT = 53;

    // Native close requests use Bedrock slot order, not the template-first presentation order.
    private static final int[] INPUTS = {INPUT_SLOT, MATERIAL_SLOT, TEMPLATE_SLOT};

    public SmithingContainer(
            final UserConnection user, final byte containerId, final TextComponent title, final BlockPosition position) {
        super(
                user,
                containerId,
                ContainerType.SMITHING_TABLE,
                title,
                position,
                4,
                CustomBlockTags.SMITHING_TABLE);
    }

    @Override
    protected int[] inputSlots() {
        return INPUTS;
    }

    @Override
    public FullContainerName getFullContainerName(final int slot) {
        return switch (slot) {
            case TEMPLATE_SLOT ->
                new FullContainerName(ContainerEnumName.SmithingTableTemplateContainer, null);
            case INPUT_SLOT ->
                new FullContainerName(ContainerEnumName.SmithingTableInputContainer, null);
            case MATERIAL_SLOT ->
                new FullContainerName(ContainerEnumName.SmithingTableMaterialContainer, null);
            case RESULT_SLOT ->
                new FullContainerName(
                            ContainerEnumName.SmithingTableResultPreviewContainer, null);
            default ->
                    throw new IllegalArgumentException(
                            "Invalid slot for Smithing Container: " + slot);
        };
    }

    @Override
    public int javaSlot(final int slot) {
        return switch (slot) {
            case TEMPLATE_SLOT -> 0;
            case INPUT_SLOT -> 1;
            case MATERIAL_SLOT -> 2;
            case RESULT_SLOT -> 3;
            default -> super.javaSlot(slot);
        };
    }

    @Override
    public int bedrockSlot(final int slot) {
        return switch (slot) {
            case 0 -> TEMPLATE_SLOT;
            case 1 -> INPUT_SLOT;
            case 2 -> MATERIAL_SLOT;
            case 3 -> RESULT_SLOT;
            default -> super.bedrockSlot(slot);
        };
    }

    @Override
    protected int itemIndex(final int slot) {
        return switch (slot) {
            case TEMPLATE_SLOT -> 0;
            case INPUT_SLOT -> 1;
            case MATERIAL_SLOT -> 2;
            case RESULT_SLOT -> 3;
            default -> -1;
        };
    }

    @Override
    public boolean canTakeItem(final int slot, final int amount) {
        return slot != RESULT_SLOT && super.canTakeItem(slot, amount);
    }

    @Override
    public boolean canPlaceItem(final int slot, final BedrockItem item, final int amount) {
        if (slot == RESULT_SLOT || !super.canPlaceItem(slot, item, amount)) {
            return false;
        }
        if (item.isEmpty()) {
            return true;
        }
        // Each slot can be filled first. The complete recipe only controls the result.
        for (final var data : this.user.get(CraftingDataTracker.class).getCraftingDataList()) {
            if (data.recipe() instanceof SmithingRecipe recipe && "smithing_table".equals(recipe.getRecipeTag())) {
                final boolean matches = switch (slot) {
                    case TEMPLATE_SLOT -> recipe.getTemplate().matchesItem(this.user, item);
                    case INPUT_SLOT -> recipe.getBaseIngredient().matchesItem(this.user, item);
                    case MATERIAL_SLOT -> recipe.getAdditionIngredient().matchesItem(this.user, item);
                    default -> false;
                };
                if (matches) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean handleClick(final int revision, final short javaSlot, final byte button, final ContainerInput action) {
        if (javaSlot != 3) {
            return super.handleClick(revision, javaSlot, button, action);
        }

        final BedrockItem output = this.getItem(RESULT_SLOT);
        if (output.isEmpty() || !this.canConsume(TEMPLATE_SLOT) || !this.canConsume(INPUT_SLOT) || !this.canConsume(MATERIAL_SLOT)) {
            return false;
        }
        final CraftingDataStorage recipe = this.user.get(CraftingDataTracker.class).getRecipeData(this, "smithing_table");
        if (recipe == null) {
            return false;
        }
        final var inventory = this.user.get(InventoryTracker.class);
        final var destination = ResultDestination.find(inventory, output, this.user.get(ItemRewriter.class).maxStackSize(output), button, action);
        if (destination == null) {
            return false;
        }

        final var requests = this.user.get(InventoryRequestTracker.class);
        final int requestId = requests.nextRequestId();
        final List<ItemStackRequestAction> actions = List.of(
                new ItemStackRequestAction.CraftRecipeAction(recipe.networkId(), 1),
                new ItemStackRequestAction.CraftResultsDeprecatedAction(List.of(output.copy()), 1),
                this.consume(TEMPLATE_SLOT), this.consume(INPUT_SLOT), this.consume(MATERIAL_SLOT),
                destination.transfer(requestId, output.amount()));
        final var request = new ItemStackRequestInfo(requestId, actions, List.of(), TextProcessingEventOrigin.unknown);
        requests.addRequest(new InventoryRequestStorage(request, revision, inventory.getHudContainer().copy(), destination.snapshots(this)));
        this.setItems(new BedrockItem[]{
                this.itemAfterRemovingAmount(this.getItem(TEMPLATE_SLOT), 1),
                this.itemAfterRemovingAmount(this.getItem(INPUT_SLOT), 1),
                this.itemAfterRemovingAmount(this.getItem(MATERIAL_SLOT), 1),
                BedrockItem.empty()
        });
        destination.predict(output, requests);
        PacketFactory.sendBedrockInventoryRequest(this.user, new ItemStackRequestInfo[]{request});
        return true;
    }

    private boolean canConsume(final int slot) {
        final Integer id = this.getItem(slot).netId();
        return id != null && id != 0 && this.canDiscardItem(slot, 1);
    }

    private ItemStackRequestAction.ConsumeAction consume(final int slot) {
        return new ItemStackRequestAction.ConsumeAction(1, this.requestSlotInfo(slot, this.getItem(slot).netId()));
    }

    /** Bedrock's client fills the result preview itself; the server sends only the inputs. */
    @Override
    protected void onSlotChanged(final int index, final BedrockItem previous, final BedrockItem item) {
        if (index < 3) {
            this.refreshOutput();
        }
    }

    public void refreshOutput() {
        final BedrockItem preview = this.preview();
        if (!preview.isDifferent(this.items[3]) && preview.amount() == this.items[3].amount()) {
            return;
        }
        this.items[3] = preview;
        PacketFactory.sendJavaContainerSetContent(this.user, this);
    }

    /**
     * A transform makes its recipe result and keeps the base item's data, such as enchantments and damage. A trim keeps
     * the base item and writes the Trim compound whose Pattern and Material the server's TrimData names for the
     * template and the addition.
     */
    BedrockItem preview() {
        final BedrockItem template = this.items[0];
        final BedrockItem base = this.items[1];
        final BedrockItem addition = this.items[2];
        if (template.isEmpty() || base.isEmpty() || addition.isEmpty()) {
            return BedrockItem.empty();
        }
        final CraftingDataStorage data = this.user.get(CraftingDataTracker.class).getRecipeData(this, "smithing_table");
        if (data == null || !(data.recipe() instanceof SmithingRecipe recipe)) {
            return BedrockItem.empty();
        }
        if (data.type() == RecipeType.SMITHING_TRANSFORM) {
            final BedrockItem result = recipe.getResult();
            if (result.isEmpty()) {
                return BedrockItem.empty();
            }
            result.setAmount(1);
            result.setNetId(null);
            if (base.tag() != null) {
                result.setTag(base.tag().copy());
            }
            return result;
        }
        final TrimDataStorage trims = this.user.get(TrimDataStorage.class);
        final ItemRewriter items = this.user.get(ItemRewriter.class);
        final String templateName = items.itemIdentifier(template);
        final String additionName = items.itemIdentifier(addition);
        if (trims == null || templateName == null || additionName == null) {
            return BedrockItem.empty();
        }
        final String pattern = trims.patterns().stream().filter(entry -> entry.itemName().equals(templateName))
                .map(TrimDataStorage.Pattern::patternId).findFirst().orElse(null);
        final String material = trims.materials().stream().filter(entry -> entry.itemName().equals(additionName))
                .map(TrimDataStorage.Material::materialId).findFirst().orElse(null);
        if (pattern == null || material == null) {
            return BedrockItem.empty();
        }
        if (base.tag() != null && base.tag().get("Trim") instanceof CompoundTag existing
                && material.equals(existing.getString("Material")) && pattern.equals(existing.getString("Pattern"))) {
            return BedrockItem.empty();
        }
        final BedrockItem result = base.copy();
        result.setAmount(1);
        result.setNetId(null);
        final CompoundTag tag = result.tag() == null ? new CompoundTag() : result.tag().copy();
        final CompoundTag trim = new CompoundTag();
        trim.putString("Material", material);
        trim.putString("Pattern", pattern);
        tag.put("Trim", trim);
        result.setTag(tag);
        return result;
    }

}
