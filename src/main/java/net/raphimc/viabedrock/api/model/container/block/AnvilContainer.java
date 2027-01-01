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
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.libs.mcstructs.text.TextComponent;

import net.raphimc.viabedrock.api.model.container.InputContainer;
import net.raphimc.viabedrock.api.model.container.ResultDestination;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.TextProcessingEventOrigin;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.data.generated.bedrock.CustomBlockTags;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.util.ArrayList;
import java.util.List;

public class AnvilContainer extends InputContainer {

    // The native client returns these inputs to the player inventory before it closes the screen.
    private static final int[] INPUTS = {1, 2};

    // Null leaves the name untouched. An empty edit clears an existing name.
    private String renameText;
    /** Repair material units the current preview uses; other crafts consume one material item. */
    private int consumedMaterial = 1;

    public AnvilContainer(
            final UserConnection user, final byte containerId, final TextComponent title, final BlockPosition position) {
        super(user, containerId, ContainerType.ANVIL, title, position, 3, CustomBlockTags.ANVIL);
    }

    @Override
    protected int[] inputSlots() {
        return INPUTS;
    }

    @Override
    public FullContainerName getFullContainerName(final int slot) {
        return switch (slot) {
            case 1 -> new FullContainerName(ContainerEnumName.AnvilInputContainer, null);
            case 2 -> new FullContainerName(ContainerEnumName.AnvilMaterialContainer, null);
            case 50 -> new FullContainerName(ContainerEnumName.AnvilResultPreviewContainer, null);
            default ->
                    throw new IllegalArgumentException("Invalid slot for Anvil Container: " + slot);
        };
    }

    @Override
    public int javaSlot(final int slot) {
        return switch (slot) {
            case 1 -> 0;
            case 2 -> 1;
            case 50 -> 2;
            default -> super.javaSlot(slot);
        };
    }

    @Override
    public int bedrockSlot(final int slot) {
        return switch (slot) {
            case 0 -> 1;
            case 1 -> 2;
            case 2 -> 50;
            default -> super.bedrockSlot(slot);
        };
    }

    @Override
    protected int itemIndex(final int slot) {
        return switch (slot) {
            case 1 -> 0;
            case 2 -> 1;
            case 50 -> 2;
            default -> -1;
        };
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
        if (javaSlot != 2) {
            return super.handleClick(revision, javaSlot, button, action);
        }
        final InventoryTracker inventory = this.user.get(InventoryTracker.class);
        final BedrockItem input = this.getItem(1);
        final BedrockItem material = this.getItem(2);
        final BedrockItem result = this.getItem(50);
        final int materialCount = this.consumedMaterial;
        if (input.isEmpty() || result.isEmpty() || !this.canConsume(1, input.amount())
                || !material.isEmpty() && !this.canConsume(2, materialCount)) {
            return false;
        }
        final var destination = ResultDestination.find(inventory, result, this.user.get(ItemRewriter.class).maxStackSize(result), button, action);
        if (destination == null) {
            return false;
        }

        final InventoryRequestTracker requests = this.user.get(InventoryRequestTracker.class);
        final int requestId = requests.nextRequestId();
        final List<ItemStackRequestAction> actions = new ArrayList<>();
        actions.add(new ItemStackRequestAction.CraftRecipeOptionalAction(0, 0));
        if (!material.isEmpty()) {
            actions.add(new ItemStackRequestAction.ConsumeAction(materialCount, this.requestSlotInfo(2, material.netId())));
        }
        actions.add(new ItemStackRequestAction.ConsumeAction(input.amount(), this.requestSlotInfo(1, input.netId())));
        actions.add(destination.transfer(requestId, result.amount()));

        // With no filter string Bedrock clears an existing name and charges for a rename, even during a repair.
        final String name = this.renameText != null ? this.renameText : AnvilRules.customName(input);
        final boolean filter = this.renameText != null || !name.isEmpty();
        final var request = new ItemStackRequestInfo(requestId, actions, filter ? List.of(name) : List.of(),
                filter ? TextProcessingEventOrigin.AnvilText : TextProcessingEventOrigin.unknown);
        requests.addRequest(new InventoryRequestStorage(request, revision, inventory.getHudContainer().copy(), destination.snapshots(this)));
        this.setItem(1, BedrockItem.empty());
        if (!material.isEmpty()) {
            this.setItem(2, this.itemAfterRemovingAmount(material, materialCount));
        }
        destination.predict(result, requests);
        PacketFactory.sendBedrockInventoryRequest(this.user, new ItemStackRequestInfo[] {request});
        final GameSessionStorage game = this.user.get(GameSessionStorage.class);
        if (this.position != null && game != null && !game.isInventoryServerAuthoritative()) {
            final PacketWrapper damage = PacketWrapper.create(ServerboundBedrockPackets.ANVIL_DAMAGE, this.user);
            damage.write(BedrockTypes.BLOCK_POSITION, this.position);
            damage.sendToServer(BedrockProtocol.class);
        }
        return true;
    }

    private boolean canConsume(final int slot, final int amount) {
        final Integer id = this.getItem(slot).netId();
        return id != null && id != 0 && amount > 0 && this.canDiscardItem(slot, amount);
    }

    public String getRenameText() {
        return this.renameText == null ? "" : this.renameText;
    }

    public void setRenameText(final String renameText) {
        this.renameText = AnvilRules.changesName(this.getItem(1), renameText) ? renameText : null;
        this.refreshPreview();
    }

    /** Bedrock's client fills AnvilResultPreviewContainer itself; the server sends only the inputs. */
    @Override
    protected void onSlotChanged(final int index, final BedrockItem previous, final BedrockItem item) {
        if (index == 0 && item.isDifferent(previous)) {
            this.renameText = null;
        }
        if (index < 2) {
            this.refreshPreview();
        }
    }

    private void refreshPreview() {
        final AnvilRules.Preview preview = AnvilRules.vanilla().preview(this.items[0], this.items[1], this.renameText, this.ruleItems());
        this.items[2] = preview.result();
        this.consumedMaterial = preview.consumed();
        PacketFactory.sendJavaContainerSetContent(this.user, this);
        PacketFactory.sendJavaContainerProperties(this.user, this, (short) 0, (short) preview.cost());
    }

    private AnvilRules.Items ruleItems() {
        final ItemRewriter rewriter = this.user.get(ItemRewriter.class);
        return new AnvilRules.Items() {
            @Override
            public String id(final BedrockItem item) {
                return rewriter.itemIdentifier(item);
            }

            @Override
            public List<String> tags(final BedrockItem item) {
                return rewriter.getItemRegistry().tags(item);
            }
        };
    }

}
