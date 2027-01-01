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
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.libs.mcstructs.dialog.AfterAction;
import com.viaversion.viaversion.libs.mcstructs.dialog.action.CustomAllAction;
import com.viaversion.viaversion.libs.mcstructs.dialog.Input;
import com.viaversion.viaversion.libs.mcstructs.dialog.input.TextInput;
import com.viaversion.viaversion.libs.mcstructs.dialog.impl.MultiActionDialog;
import com.viaversion.viaversion.libs.mcstructs.dialog.ActionButton;
import com.viaversion.viaversion.libs.mcstructs.dialog.serializer.DialogSerializer;
import com.viaversion.viaversion.libs.mcstructs.converter.impl.v1_21_5.NbtConverter_v1_21_5;
import com.viaversion.viaversion.libs.mcstructs.text.TextComponent;
import com.viaversion.viaversion.libs.mcstructs.core.Identifier;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.api.model.CartographyState;
import net.raphimc.viabedrock.api.model.NativeContainerData;
import net.raphimc.viabedrock.api.model.NativeContainerMessage;
import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.model.container.InputContainer;
import net.raphimc.viabedrock.api.model.container.ResultDestination;
import net.raphimc.viabedrock.api.resourcepack.ui.CartographyUi;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.api.util.TextUtil;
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
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.CraftingDataTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.storage.MapTracker;
import net.raphimc.viabedrock.protocol.storage.NativeContainerUiState;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class CartographyContainer extends InputContainer {

    public static final String NAME_RESPONSE_PREFIX = "viabedrock:cartography_name/";
    private CartographyState sentState;
    private int editAcknowledgements;
    private boolean updatingContent;
    private String renameText = "";
    private BedrockItem nameSource = BedrockItem.empty();
    private String nameResponseId;
    private Long lockedSourceId;
    private Long lockedPreviewId;
    private Integer pendingResult;
    private CartographyRecipes.Selection selection;

    public CartographyContainer(final UserConnection user, final byte containerId, final TextComponent title,
                                final BlockPosition position) {
        super(user, containerId, ContainerType.CARTOGRAPHY, title, position, 3, CustomBlockTags.CARTOGRAPHY_TABLE);
    }

    @Override
    protected int[] inputSlots() {
        return new int[]{12, 13};
    }

    @Override
    public FullContainerName getFullContainerName(final int slot) {
        final ContainerEnumName name = switch (slot) {
            case 12 -> ContainerEnumName.CartographyInputContainer;
            case 13 -> ContainerEnumName.CartographyAdditionalContainer;
            case 50 -> ContainerEnumName.CartographyResultPreviewContainer;
            default -> throw new IllegalArgumentException("Invalid cartography slot: " + slot);
        };
        return new FullContainerName(name, null);
    }

    @Override
    public int javaSlot(final int slot) {
        return slot == 12 ? 0 : slot == 13 ? 1 : slot == 50 ? 2 : -1;
    }

    @Override
    public int bedrockSlot(final int slot) {
        return slot == 0 ? 12 : slot == 1 ? 13 : slot == 2 ? 50 : -1;
    }

    @Override
    protected int itemIndex(final int slot) {
        return this.javaSlot(slot);
    }

    private String identifier(final BedrockItem item) {
        return this.user.get(ItemRewriter.class).itemIdentifier(item);
    }

    @Override
    public boolean setItems(final BedrockItem[] items) {
        this.updatingContent = true;
        final boolean updated;
        try {
            updated = super.setItems(items);
        } finally {
            this.updatingContent = false;
        }
        if (updated) {
            this.refreshOutput();
        }
        return updated;
    }

    @Override
    protected void onSlotChanged(final int slot, final BedrockItem previous, final BedrockItem item) {
        if (slot < 2 && !this.updatingContent) {
            this.refreshOutput();
        }
    }

    private void refreshOutput() {
        final String upper = this.identifier(this.items[0]);
        final String lower = this.identifier(this.items[1]);
        final boolean reversed = CartographyRecipes.priority(lower) > CartographyRecipes.priority(upper);
        final BedrockItem primary = this.items[reversed ? 1 : 0];
        if (this.nameSource.isDifferent(primary)) {
            this.nameSource = primary.copy();
            final String identifier = reversed ? lower : upper;
            final CompoundTag display = primary.tag() != null && ("minecraft:filled_map".equals(identifier) || "minecraft:empty_map".equals(identifier))
                    ? primary.tag().getCompoundTag("display") : null;
            this.renameText = display == null ? "" : display.getString("Name", "");
        }
        final MapTracker maps = this.user.get(MapTracker.class);
        final Long id = CartographyRecipes.mapId(primary);
        this.selection = CartographyRecipes.select(this.user.get(CraftingDataTracker.class).getCraftingDataList(),
                this.items[0], upper, this.items[1], lower,
                id == null ? null : maps.mapData(id), id == null ? List.of() : maps.creationMapIds(id),
                this.renameText, (ingredient, item) -> ingredient.matchesItem(this.user, item));
        this.items[2] = this.selection == null ? BedrockItem.empty() : this.selection.result();
        if (this.selection != null && this.selection.operation() == CartographyRecipes.Operation.LOCK) {
            if (!id.equals(this.lockedSourceId)) {
                this.lockedSourceId = id;
                this.lockedPreviewId = ThreadLocalRandom.current().nextLong(1, 1L << 32);
                final PacketWrapper preview = PacketWrapper.create(ServerboundBedrockPackets.MAP_CREATE_LOCKED_COPY, this.user);
                preview.write(BedrockTypes.VAR_LONG, id);
                preview.write(BedrockTypes.VAR_LONG, this.lockedPreviewId);
                preview.sendToServer(BedrockProtocol.class);
            }
            this.items[2].tag().putLong("map_uuid", this.lockedPreviewId);
        }
        this.sendState();
    }

    public void sendState() {
        final String operation = this.selection == null ? "empty" : this.selection.operation().name().toLowerCase(Locale.ROOT);
        final CartographyState state = new CartographyState(this.javaContainerId(), this.editAcknowledgements, operation, this.renameText);
        if (!state.equals(this.sentState)) {
            final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, this.user);
            packet.write(Types.STRING, CartographyState.CHANNEL);
            packet.write(CartographyState.TYPE, state);
            packet.send(BedrockProtocol.class);
            this.sentState = state;
        }
        this.sendNativeMode();
    }

    /** The native screen's mode, which picks its map image and description (see {@link CartographyUi}). */
    public int nativeMode() {
        if (this.selection == null) {
            return CartographyUi.NONE;
        }
        return switch (this.selection.operation()) {
            case CREATE -> CartographyUi.BASIC_MAP;
            case CREATE_LOCATOR, LOCATOR -> CartographyUi.LOCATOR_MAP;
            case RENAME -> CartographyUi.RENAME;
            case CLONE -> CartographyUi.CLONE;
            case EXTEND -> CartographyUi.EXTEND;
            case LOCK -> CartographyUi.LOCKED;
        };
    }

    private void sendNativeMode() {
        final var channels = this.user.get(ChannelStorage.class);
        if (this.user.get(InventoryTracker.class).getCurrentContainer() != this
                || !channels.hasChannel(NativeContainerMessage.WORKSTATIONS_CHANNEL) || !channels.hasChannel(NativeContainerData.CHANNEL)) {
            return;
        }
        final var update = this.user.get(NativeContainerUiState.class).updateData(
                Byte.toUnsignedInt(this.javaContainerId()), ContainerUi.Kind.CARTOGRAPHY, List.of(this.nativeMode()));
        if (update != null) {
            final PacketWrapper data = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, this.user);
            data.write(Types.STRING, NativeContainerData.CHANNEL);
            data.write(NativeContainerData.TYPE, update);
            data.send(BedrockProtocol.class);
        }
    }

    public void refresh() {
        final BedrockItem previous = this.items[2].copy();
        this.refreshOutput();
        if (previous.isDifferent(this.items[2]) || previous.amount() != this.items[2].amount()) {
            PacketFactory.sendJavaContainerSetContent(this.user, this);
        }
    }

    public void setRenameText(final String text) {
        if (this.isClosing() || text.length() > 30) {
            return;
        }
        this.renameText = text;
        this.editAcknowledgements++;
        this.refreshOutput();
        PacketFactory.sendJavaContainerSetContent(this.user, this);
    }

    @Override
    public boolean canTakeItem(final int slot, final int amount) {
        return slot != 50 && super.canTakeItem(slot, amount);
    }

    @Override
    public boolean canPlaceItem(final int slot, final BedrockItem item, final int amount) {
        return slot != 50 && super.canPlaceItem(slot, item, amount)
                && (item.isEmpty() || CartographyRecipes.priority(this.identifier(item)) > 0);
    }

    @Override
    protected List<QuickMoveRange> quickMoveRanges(final short javaSlot, final SlotRef source) {
        final Container inventory = this.user.get(InventoryTracker.class).getInventoryContainer();
        if (source.container() != inventory) {
            return super.quickMoveRanges(javaSlot, source);
        }
        final BedrockItem item = inventory.getItem(source.bedrockSlot());
        if (CartographyRecipes.priority(this.identifier(item)) > 0) {
            for (final int slot : this.inputSlots()) {
                final BedrockItem current = this.getItem(slot);
                if (current.isEmpty() || current.amount() < this.maxStackSize(slot, item) && this.user.get(ItemRewriter.class).canMerge(item, current)) {
                    return super.quickMoveRanges(javaSlot, source);
                }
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
        if (slot != 2) {
            return super.handleClick(revision, slot, button, action);
        }
        if (action == ContainerInput.QUICK_MOVE && button == 1) {
            this.openNameDialog();
            return true;
        }
        if (this.pendingResult != null) {
            return false;
        }
        this.refreshOutput();
        final CartographyRecipes.Selection selected = this.selection;
        if (selected == null || action == ContainerInput.PICKUP && button == 1 && selected.result().amount() != 1
                || !this.canConsume(12, selected.inputCount()) || !this.canConsume(13, selected.additionalCount())) {
            return false;
        }
        final InventoryTracker inventory = this.user.get(InventoryTracker.class);
        final BedrockItem result = selected.result();
        final int maximum = this.user.get(ItemRewriter.class).maxStackSize(result);
        final var destination = ResultDestination.find(inventory, result, maximum, button, action);
        if (destination == null) {
            return false;
        }
        final InventoryRequestTracker requests = this.user.get(InventoryRequestTracker.class);
        final int requestId = requests.nextRequestId();
        final List<ItemStackRequestAction> actions = new ArrayList<>();
        actions.add(new ItemStackRequestAction.CraftRecipeOptionalAction(selected.networkId(), 0));
        if (selected.inputCount() > 0) {
            actions.add(new ItemStackRequestAction.ConsumeAction(selected.inputCount(), this.requestSlotInfo(12, this.items[0].netId())));
        }
        if (selected.additionalCount() > 0) {
            actions.add(new ItemStackRequestAction.ConsumeAction(selected.additionalCount(), this.requestSlotInfo(13, this.items[1].netId())));
        }
        actions.add(destination.transfer(requestId, result.amount()));
        final ItemStackRequestInfo request = new ItemStackRequestInfo(requestId, actions, List.of(this.renameText), TextProcessingEventOrigin.CartographyText);
        requests.addRequest(new InventoryRequestStorage(request, revision, inventory.getHudContainer().copy(), destination.snapshots(this)));
        this.pendingResult = requestId;
        if (selected.inputCount() > 0) {
            this.setItem(12, this.itemAfterRemovingAmount(this.items[0], selected.inputCount()));
        }
        if (selected.additionalCount() > 0) {
            this.setItem(13, this.itemAfterRemovingAmount(this.items[1], selected.additionalCount()));
        }
        destination.predict(result, requests);
        PacketFactory.sendBedrockInventoryRequest(this.user, new ItemStackRequestInfo[]{request});
        return true;
    }

    private boolean canConsume(final int slot, final int amount) {
        if (amount == 0) {
            return true;
        }
        final Integer id = this.getItem(slot).netId();
        return id != null && id != 0 && this.canDiscardItem(slot, amount);
    }

    @Override
    public boolean handleResponse(final int requestId, final boolean success) {
        super.handleResponse(requestId, success);
        if (this.pendingResult != null && this.pendingResult == requestId) {
            this.pendingResult = null;
            this.refreshOutput();
        }
        return false;
    }

    @Override
    public void beginClose() {
        this.closeNameDialog();
        super.beginClose();
    }

    public void closeNameDialog() {
        if (this.nameResponseId != null) {
            this.nameResponseId = null;
            PacketWrapper.create(ClientboundPackets26_4.CLEAR_DIALOG, this.user).send(BedrockProtocol.class);
        }
    }

    private void openNameDialog() {
        PacketFactory.sendJavaContainerSetContent(this.user, this);
        this.nameResponseId = NAME_RESPONSE_PREFIX + UUID.randomUUID();
        final var id = Identifier.of(this.nameResponseId);
        final var dialog = new MultiActionDialog(TextUtil.stringToTextComponent("Map name"), true, false, AfterAction.CLOSE,
                new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
                new ActionButton(TextUtil.stringToTextComponent("Cancel"), 150, new CustomAllAction(id, new CompoundTag())), 1);
        final TextInput input = new TextInput(TextUtil.stringToTextComponent("Map name"));
        input.setMaxLength(30);
        input.setInitial(this.renameText);
        dialog.getInputs().add(new Input("name", input));
        final CompoundTag payload = new CompoundTag();
        payload.putBoolean("save", true);
        dialog.getActions().add(new ActionButton(TextUtil.stringToTextComponent("Save name"), 150, new CustomAllAction(id, payload)));
        final PacketWrapper show = PacketWrapper.create(ClientboundPackets26_4.SHOW_DIALOG, this.user);
        show.write(Types.TRUSTED_COMPOUND_TAG_HOLDER, Holder.of((CompoundTag) DialogSerializer.V1_21_6.getDirectCodec().serialize(NbtConverter_v1_21_5.INSTANCE, dialog).get()));
        show.send(BedrockProtocol.class);
    }

    public void handleNameResponse(final String id, final CompoundTag payload) {
        if (!id.equals(this.nameResponseId)) {
            return;
        }
        this.nameResponseId = null;
        if (!this.isClosing() && payload != null && payload.getBoolean("save") && payload.getString("name") != null) {
            this.setRenameText(payload.getString("name"));
        } else if (!this.isClosing()) {
            PacketFactory.sendJavaContainerSetContent(this.user, this);
        }
    }

}
