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
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.libs.mcstructs.text.TextComponent;

import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.model.container.InputContainer;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.api.util.RegistryUtil;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.*;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.GameMode;
import net.raphimc.viabedrock.protocol.data.generated.bedrock.CustomBlockTags;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestSlotInfo;
import net.raphimc.viabedrock.protocol.model.recipe.EnchantData;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;

public class EnchantmentContainer extends InputContainer {

    // The native client returns these inputs to the player inventory before it closes the screen.
    private static final int[] INPUTS = {14, 15};

    private List<EnchantData> data = List.of();

    public EnchantmentContainer(
            final UserConnection user, final byte containerId, final TextComponent title, final BlockPosition position) {
        super(
                user,
                containerId,
                ContainerType.ENCHANTMENT,
                title,
                position,
                2,
                CustomBlockTags.ENCHANTING_TABLE);
    }

    @Override
    protected int[] inputSlots() {
        return INPUTS;
    }

    @Override
    public FullContainerName getFullContainerName(final int slot) {
        return switch (slot) {
            case 14 -> new FullContainerName(ContainerEnumName.EnchantingInputContainer, null);
            case 15 -> new FullContainerName(ContainerEnumName.EnchantingMaterialContainer, null);
            default ->
                    throw new IllegalArgumentException(
                            "Invalid slot for Enchantment Container: " + slot);
        };
    }

    @Override
    public int javaSlot(final int slot) {
        return switch (slot) {
            case 14 -> 0;
            case 15 -> 1;
            default -> super.javaSlot(slot);
        };
    }

    @Override
    public int bedrockSlot(final int slot) {
        return switch (slot) {
            case 0 -> 14;
            case 1 -> 15;
            default -> super.bedrockSlot(slot);
        };
    }

    @Override
    protected int itemIndex(final int slot) {
        return slot - 14;
    }

    @Override
    protected int maxStackSize(final int slot, final BedrockItem item) {
        return slot == 14 ? 1 : super.maxStackSize(slot, item);
    }

    @Override
    public boolean canPlaceItem(final int slot, final BedrockItem item, final int amount) {
        if (!super.canPlaceItem(slot, item, amount)) {
            return false;
        }
        return item.isEmpty() || (slot == 14 ? amount == 1
                : "minecraft:lapis_lazuli".equals(this.user.get(ItemRewriter.class).itemIdentifier(item)));
    }

    @Override
    public boolean handleButtonClick(final int button) {
        if (button < 0 || button > 2 || button >= this.data.size()) {
            ViaBedrock.getPlatform()
                    .getLogger()
                    .log(
                            Level.WARNING,
                            "Received invalid enchantment option button click: " + button);
            return false;
        }

        final InventoryTracker inventoryTracker = user.get(InventoryTracker.class);
        final InventoryRequestTracker inventoryRequestTracker = user.get(InventoryRequestTracker.class);
        final EntityTracker entityTracker = user.get(EntityTracker.class);
        final GameMode gameMode = entityTracker.getClientPlayer().javaGameMode();
        final boolean consumesLapis = gameMode == GameMode.SURVIVAL || gameMode == GameMode.ADVENTURE;
        final EnchantData option = this.data.get(button);
        final BedrockItem input = this.getItem(14);
        final BedrockItem material = this.getItem(15);
        final int lapisCost = button + 1;
        if (inventoryRequestTracker.hasPending() || !canEnchant(option, input, material, lapisCost, consumesLapis)
                || consumesLapis && !this.canPlaceItem(15, material, lapisCost)) {
            return false;
        }

        final BedrockItem result;
        final ItemRewriter items = this.user.get(ItemRewriter.class);
        if ("minecraft:book".equals(items.itemIdentifier(input))) {
            final Integer enchantedBook = items.getItems().get("minecraft:enchanted_book");
            if (enchantedBook == null) {
                return false;
            }
            // The table creates a new enchanted book. A tool keeps the original stack's name and wear.
            result = resultItem(new BedrockItem(enchantedBook), option);
        } else {
            result = resultItem(input, option);
        }

        final int reqId = inventoryRequestTracker.nextRequestId();
        final List<ItemStackRequestAction> actions = this.requestActions(option, result, lapisCost, consumesLapis, reqId);
        final ItemStackRequestInfo request =
                new ItemStackRequestInfo(
                        reqId, actions, List.of(), TextProcessingEventOrigin.unknown);

        final Container previous = this.copy();
        inventoryRequestTracker.addRequest(new InventoryRequestStorage(
                request, 0, inventoryTracker.getHudContainer().copy(), List.of(previous)));

        // A successful response supplies the new network ID and counts, but no enchantment tags.
        this.setItem(14, result);
        if (consumesLapis) {
            this.setItem(15, this.itemAfterRemovingAmount(material, lapisCost));
        }
        PacketFactory.sendBedrockInventoryRequest(user, new ItemStackRequestInfo[] {request});

        return true;
    }

    public void setEnchantData(final List<EnchantData> data) {
        this.data = List.copyOf(data);

        // Send to java client
        for (int i = 0; i < 3; i++) {
            final EnchantData d = i < this.data.size() ? this.data.get(i) : null;
            final EnchantData.Enchantment display = d == null ? null : d.enchantments().stream()
                    .filter(enchantment -> Enchant_Type.getByValue(enchantment.typeId()) != null)
                    .findFirst().orElse(null);
            final Enchant_Type displayType = display == null ? null : Enchant_Type.getByValue(display.typeId());
            PacketFactory.sendJavaContainerProperties(
                    this.user, this, (short) i, (short) (d == null ? 0 : d.cost()));

            final String javaEnchant = displayType == null ? null
                    : BedrockProtocol.MAPPINGS.getBedrockToJavaEnchantments().get(displayType);
            int javaId = -1;
            // Update the java item with the enchantment
            if (javaEnchant != null) {
                final CompoundTag enchantmentsRegistry =
                        (CompoundTag)
                                BedrockProtocol.MAPPINGS
                                        .getJavaRegistries()
                                        .get("minecraft:enchantment");
                final CompoundTag enchantmentEntry = (CompoundTag) enchantmentsRegistry.get(javaEnchant);
                if (enchantmentEntry == null) {
                    ViaBedrock.getPlatform()
                            .getLogger()
                            .log(
                                    Level.WARNING,
                                    "Enchantment entry is null for enchantment " + javaEnchant);
                } else {
                    javaId = RegistryUtil.getRegistryIndex(enchantmentsRegistry, enchantmentEntry);
                }
            } else if (displayType != null) {
                ViaBedrock.getPlatform()
                        .getLogger()
                        .log(
                                Level.WARNING,
                                "Unknown enchantment with id "
                                        + displayType
                                        + " and level "
                                        + display.level());
            }
            PacketFactory.sendJavaContainerProperties(
                    this.user, this, (short) (i + 4), (short) javaId);
            PacketFactory.sendJavaContainerProperties(
                    this.user, this, (short) (i + 7), (short) (display == null ? 0 : display.level()));
        }
    }

    static BedrockItem resultItem(final BedrockItem input, final EnchantData option) {
        final BedrockItem result = input.copy();
        result.setNetId(null);
        final CompoundTag tag = result.tag() == null ? new CompoundTag() : result.tag();
        ListTag<CompoundTag> enchantments = tag.getListTag("ench", CompoundTag.class);
        if (enchantments == null) {
            enchantments = new ListTag<>(CompoundTag.class);
            tag.put("ench", enchantments);
        }
        for (EnchantData.Enchantment enchantment : option.enchantments()) {
            final CompoundTag entry = new CompoundTag();
            entry.putShort("id", (short) enchantment.typeId());
            entry.putShort("lvl", (short) enchantment.level());
            enchantments.add(entry);
        }
        result.setTag(tag);
        return result;
    }

    List<ItemStackRequestAction> requestActions(final EnchantData option, final BedrockItem result,
            final int lapisCost, final boolean consumesLapis, final int requestId) {
        final List<ItemStackRequestAction> actions = new ArrayList<>();
        actions.add(new ItemStackRequestAction.CraftRecipeAction(option.netId(), 1));
        actions.add(new ItemStackRequestAction.CraftResultsDeprecatedAction(
                List.of(result), 1));
        actions.add(new ItemStackRequestAction.ConsumeAction(1,
                new ItemStackRequestSlotInfo(this.getFullContainerName(14), (byte) 14,
                        this.getItem(14).netId())));
        actions.add(new ItemStackRequestAction.PlaceAction(1,
                new ItemStackRequestSlotInfo(
                        new FullContainerName(ContainerEnumName.CreatedOutputContainer, null),
                        (byte) 50, requestId),
                new ItemStackRequestSlotInfo(this.getFullContainerName(14), (byte) 14, requestId)));
        if (consumesLapis) {
            actions.add(new ItemStackRequestAction.ConsumeAction(lapisCost,
                    new ItemStackRequestSlotInfo(this.getFullContainerName(15), (byte) 15,
                            this.getItem(15).netId())));
        }
        return actions;
    }

    static boolean canEnchant(final EnchantData option, final BedrockItem input,
            final BedrockItem material, final int requiredLapis, final boolean consumesLapis) {
        return option.netId() > 0
                && input.amount() == 1 && canSpend(input)
                && (!consumesLapis || material.amount() >= requiredLapis && canSpend(material));
    }

    private static boolean canSpend(final BedrockItem item) {
        return !item.isEmpty() && item.netId() != null && item.netId() != 0 && item.itemLockMode() == 0;
    }

}
