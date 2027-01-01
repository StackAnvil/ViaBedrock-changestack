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

import com.viaversion.nbt.tag.IntArrayTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.libs.mcstructs.text.TextComponent;
import net.raphimc.viabedrock.api.model.container.InputContainer;
import net.raphimc.viabedrock.api.model.container.NativeCraftingOutput;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.TextProcessingEventOrigin;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.data.generated.bedrock.CustomBlockTags;
import net.raphimc.viabedrock.protocol.data.generated.java.RegistryKeys;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;

import java.util.Arrays;
import java.util.List;

public final class LoomContainer extends InputContainer {

    private String selectedPattern;

    public LoomContainer(final UserConnection user, final byte containerId, final TextComponent title,
                         final BlockPosition position) {
        super(user, containerId, ContainerType.LOOM, title, position, 4, CustomBlockTags.LOOM);
    }

    @Override
    protected int[] inputSlots() {
        return new int[]{9, 10, 11};
    }

    @Override
    public FullContainerName getFullContainerName(final int slot) {
        final ContainerEnumName name = switch (slot) {
            case 9 -> ContainerEnumName.LoomInputContainer;
            case 10 -> ContainerEnumName.LoomDyeContainer;
            case 11 -> ContainerEnumName.LoomMaterialContainer;
            case 50 -> ContainerEnumName.LoomResultPreviewContainer;
            default -> throw new IllegalArgumentException("Invalid loom slot: " + slot);
        };
        return new FullContainerName(name, null);
    }

    @Override
    public int javaSlot(final int slot) {
        return slot >= 9 && slot <= 11 ? slot - 9 : slot == 50 ? 3 : -1;
    }

    @Override
    public int bedrockSlot(final int slot) {
        return slot >= 0 && slot <= 2 ? slot + 9 : slot == 3 ? 50 : -1;
    }

    @Override
    protected int itemIndex(final int slot) {
        return this.javaSlot(slot);
    }

    private String identifier(final BedrockItem item) {
        return this.user.get(ItemRewriter.class).itemIdentifier(item);
    }

    @Override
    protected void onSlotChanged(final int slot, final BedrockItem previous, final BedrockItem item) {
        if (slot < 3) {
            if (slot == 2 && previous.isDifferent(item)) {
                this.selectedPattern = item.isEmpty() ? null : LoomPatterns.material(this.identifier(item));
            }
            this.refreshOutput();
        }
    }

    private void refreshOutput() {
        this.items[3] = "minecraft:banner".equals(this.identifier(this.items[0])) && !this.items[1].isEmpty()
                ? BannerRecipes.addLayer(this.items[0], CraftingGridRecipes.dye(this.identifier(this.items[1]), this.items[1].data()), this.selectedPattern)
                : BedrockItem.empty();
    }

    @Override
    public boolean handleButtonClick(final int button) {
        if (this.isClosing()) {
            return false;
        }
        // The native grid reserves buttons after the Java options for replacing an occupied material slot.
        if (button >= ContainerUi.Kind.MAX_OPTIONS) {
            return this.replaceTemplate(button - ContainerUi.Kind.MAX_OPTIONS);
        }
        final var registry = BedrockProtocol.MAPPINGS.getJavaRegistries().getCompoundTag(RegistryKeys.BANNER_PATTERN);
        final var tags = BedrockProtocol.MAPPINGS.getJavaTags().getCompoundTag(RegistryKeys.BANNER_PATTERN);
        final String requested = LoomPatterns.button(button, registry,
                tags.get("minecraft:no_item_required") instanceof IntArrayTag choices ? choices : null,
                BedrockProtocol.MAPPINGS.getBedrockToJavaBannerPatterns().inverse());
        if (requested == null || !this.items[2].isEmpty()) {
            return false;
        }
        this.selectedPattern = requested;
        this.refreshOutput();
        PacketFactory.sendJavaContainerSetContent(this.user, this);
        return true;
    }

    private boolean replaceTemplate(final int javaSlot) {
        final InventoryTracker inventory = this.user.get(InventoryTracker.class);
        final var requests = this.user.get(InventoryRequestTracker.class);
        final var player = inventory.getInventoryContainer();
        if (javaSlot < this.javaSize() || javaSlot >= this.javaSize() + player.size()
                || inventory.getCurrentContainer() != this || inventory.getPendingCloseContainer() != null
                || !inventory.getHudContainer().getItem(0).isEmpty() || !requests.canStartRecipePlacement()
                || requests.isPredictingClick()) {
            return false;
        }
        final int source = player.bedrockSlot(javaSlot - this.javaSize() + 9);
        final BedrockItem next = player.getItem(source);
        final BedrockItem current = this.getItem(11);
        if (current.amount() != 1 || next.amount() != 1 || current.netId() == null || current.netId() <= 0
                || next.netId() == null || next.netId() <= 0 || !player.canTakeItem(source, 1)
                || this.inputSlot(current) != 11 || this.inputSlot(next) != 11 || current.identifier() == next.identifier()
                || Arrays.stream(player.getItems()).noneMatch(BedrockItem::isEmpty)) {
            return false;
        }

        requests.setPredictingClick(true);
        try {
            final var batch = this.prepareGridReturns(this, 11);
            if (batch == null) {
                return false;
            }
            // The second placement targets the empty slot created by the first request in the same batch.
            final int clearedBy = batch.getFirst().requestInfo().requestId();
            final int id = requests.nextRequestId();
            final var action = new ItemStackRequestAction.PlaceAction(1, player.requestSlotInfo(source, next.netId()),
                    this.requestSlotInfo(11, clearedBy));
            final var placement = new InventoryRequestStorage(new ItemStackRequestInfo(id, List.of(action),
                    List.of(), TextProcessingEventOrigin.unknown), 0, inventory.getHudContainer().copy(),
                    List.of(this.copy(), player.copy()));
            player.setItem(source, BedrockItem.empty());
            this.setItem(11, next);
            placement.capturePrediction(inventory);
            batch.add(placement);
            requests.sendTransferBatch(batch);
        } finally {
            requests.setPredictingClick(false);
        }
        PacketFactory.sendJavaContainerSetContent(this.user, this);
        PacketFactory.sendJavaContainerSetContent(this.user, player);
        return true;
    }

    @Override
    public boolean canTakeItem(final int slot, final int amount) {
        return slot != 50 && super.canTakeItem(slot, amount);
    }

    @Override
    public boolean canPlaceItem(final int slot, final BedrockItem item, final int amount) {
        return slot != 50 && super.canPlaceItem(slot, item, amount) && (item.isEmpty() || slot == this.inputSlot(item));
    }

    private int inputSlot(final BedrockItem item) {
        final String identifier = this.identifier(item);
        if ("minecraft:banner".equals(identifier)) {
            return 9;
        }
        if (CraftingGridRecipes.dye(identifier, item.data()) != null) {
            return 10;
        }
        return LoomPatterns.material(identifier) != null ? 11 : -1;
    }

    @Override
    protected List<QuickMoveRange> quickMoveRanges(final short javaSlot, final SlotRef source) {
        final var inventory = this.user.get(InventoryTracker.class).getInventoryContainer();
        if (source.container() != inventory) {
            return super.quickMoveRanges(javaSlot, source);
        }
        final BedrockItem item = inventory.getItem(source.bedrockSlot());
        final int slot = this.inputSlot(item);
        if (slot >= 0) {
            final BedrockItem current = this.getItem(slot);
            if (current.isEmpty() || current.amount() < this.maxStackSize(slot, item) && this.user.get(ItemRewriter.class).canMerge(item, current)) {
                final int input = this.javaSlot(slot);
                return List.of(new QuickMoveRange(this, input, input + 1));
            }
        }
        return source.bedrockSlot() < 9 ? List.of(new QuickMoveRange(inventory, 9, inventory.size()))
                : List.of(new QuickMoveRange(inventory, 0, 9));
    }

    @Override
    public boolean handleClick(final int revision, final short slot, final byte button, final ContainerInput action) {
        if (this.isClosing()) {
            return false;
        }
        if (slot != 3) {
            return super.handleClick(revision, slot, button, action);
        }
        this.refreshOutput();
        return !this.items[3].isEmpty() && NativeCraftingOutput.handleLoom(this.user, this, this.selectedPattern,
                this.items[3], revision, action, button, this::refreshOutput);
    }

}
