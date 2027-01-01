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
package net.raphimc.viabedrock.api.model.container.entity;

import net.pistonmaster.stackanvil.containers.TradeSession;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.libs.mcstructs.text.TextComponent;
import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.model.container.InputContainer;
import net.pistonmaster.stackanvil.inventory.InventoryPlacement;
import net.raphimc.viabedrock.api.model.container.ResultDestination;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.TextProcessingEventOrigin;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.model.TradeOffer;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.packet.TradePackets;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;

import java.util.ArrayList;
import java.util.List;

public final class MerchantContainer extends InputContainer {

    private final long traderId;
    private final boolean newTradeUi;
    private final boolean economy;
    private List<TradeOffer> offers;
    private int tier;
    private int experience;
    private int selected;
    private final TradeSession trades = new TradeSession();
    private TradeOffer quickMoveOffer;

    public MerchantContainer(final UserConnection user, final byte containerId, final TextComponent title,
                             final long traderId, final boolean newTradeUi, final boolean economy,
                             final int tier, final List<TradeOffer> offers) {
        super(user, containerId, ContainerType.TRADE, title, null, 3);
        this.traderId = traderId;
        this.newTradeUi = newTradeUi;
        this.economy = economy;
        this.replaceOffers(tier, offers);
    }

    @Override
    protected int[] inputSlots() {
        return new int[]{4, 5};
    }

    @Override
    public FullContainerName getFullContainerName(final int slot) {
        final ContainerEnumName name = switch (slot) {
            case 4 -> this.newTradeUi ? ContainerEnumName.Trade2Ingredient1Container : ContainerEnumName.TradeIngredient1Container;
            case 5 -> this.newTradeUi ? ContainerEnumName.Trade2Ingredient2Container : ContainerEnumName.TradeIngredient2Container;
            case 50 -> this.newTradeUi ? ContainerEnumName.Trade2ResultPreviewContainer : ContainerEnumName.TradeResultPreviewContainer;
            default -> throw new IllegalArgumentException("Invalid trade slot: " + slot);
        };
        return new FullContainerName(name, null);
    }

    @Override
    public int javaSlot(final int slot) {
        return switch (slot) {
            case 4 -> 0;
            case 5 -> 1;
            case 50 -> 2;
            default -> -1;
        };
    }

    @Override
    public int bedrockSlot(final int slot) {
        return switch (slot) {
            case 0 -> 4;
            case 1 -> 5;
            case 2 -> 50;
            default -> -1;
        };
    }

    @Override
    protected int itemIndex(final int slot) {
        return this.javaSlot(slot);
    }

    @Override
    protected void onSlotChanged(final int slot, final BedrockItem oldItem, final BedrockItem newItem) {
        if (slot < 2) {
            this.refreshOutput();
        }
    }

    private void refreshOutput() {
        final TradeOffer offer = this.selectedOffer();
        this.items[2] = offer != null && offer.crafts(this.items[0], this.items[1], this.tier) > 0
                ? offer.result().copy() : BedrockItem.empty();
    }

    public void replaceOffers(final int tier, final List<TradeOffer> offers) {
        this.tier = Math.max(0, tier);
        this.offers = List.copyOf(offers);
        this.trades.offersReplaced();
        if (this.selected >= this.offers.size()) {
            this.selected = 0;
        }
        this.refreshOutput();
    }

    public boolean notifyTrade(final long actorId, final int recipeIndex) {
        if (this.isClosing() || actorId != this.traderId || recipeIndex < 0) {
            return false;
        }
        for (int slot = 0; slot < this.offers.size(); slot++) {
            final TradeOffer offer = this.offers.get(slot);
            if (offer.recipeIndex() != recipeIndex) {
                continue;
            }
            if (offer.uses() >= offer.maxUses()) {
                return false;
            }
            final List<TradeOffer> updated = new ArrayList<>(this.offers);
            updated.set(slot, offer.used(1));
            this.replaceOffers(this.tier, updated);
            return true;
        }
        return false;
    }

    public void applyTradeUpdate(final Entity actor) {
        if (!this.economy) {
            return;
        }
        // UpdateTrade writes the economy tier to the actor before the screen reads it.
        final EntityData tierData = actor.entityData().get(ActorDataIds.TRADE_TIER);
        if (tierData != null && tierData.dataType() == EntityDataTypesBedrock.INT && tierData.value() instanceof Integer value && value != this.tier) {
            actor.updateEntityData(new EntityData[]{new EntityData(tierData.id(), EntityDataTypesBedrock.INT, this.tier)});
        }
        this.readExperience(actor);
    }

    private void readExperience(final Entity actor) {
        final EntityData data = actor.entityData().get(ActorDataIds.TRADE_EXPERIENCE);
        if (data != null && data.value() instanceof Number number) {
            this.experience = Math.max(0, number.intValue());
        }
    }

    public void updateActorState(final Entity actor) {
        if (!this.economy) {
            return;
        }
        final int previousTier = this.tier;
        final int previousExperience = this.experience;
        final EntityData tierData = actor.entityData().get(ActorDataIds.TRADE_TIER);
        if (tierData != null && tierData.value() instanceof Number number) {
            this.tier = Math.max(0, number.intValue());
        }
        this.readExperience(actor);
        if (previousTier != this.tier) {
            this.refreshOutput();
        }
        if (previousTier != this.tier || previousExperience != this.experience) {
            TradePackets.sendOffers(this.user, this);
        }
    }

    @Override
    public boolean handleClick(final int revision, final short slot, final byte button, final ContainerInput action) {
        if (this.isClosing()) {
            return false;
        }
        if (slot == 2) {
            return this.takeResult(revision, button, action);
        }
        final boolean handled = super.handleClick(revision, slot, button, action);
        if (handled) {
            this.refreshOutput();
            PacketFactory.sendJavaContainerSetContent(this.user, this);
        }
        return handled;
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
    protected List<QuickMoveRange> quickMoveRanges(final short javaSlot, final SlotRef source) {
        final InventoryTracker inventory = this.user.get(InventoryTracker.class);
        if (source.container() != inventory.getInventoryContainer()) {
            return super.quickMoveRanges(javaSlot, source);
        }
        final TradeOffer offer = this.selectedOffer();
        final Container player = source.container();
        if (offer != null && offer.available(this.tier)) {
            final BedrockItem item = player.getItem(source.bedrockSlot());
            final List<QuickMoveRange> ranges = new ArrayList<>(2);
            if (this.acceptsPayment(4, offer.first(), item)) {
                ranges.add(new QuickMoveRange(this, 0, 1));
            }
            if (this.acceptsPayment(5, offer.second(), item)) {
                ranges.add(new QuickMoveRange(this, 1, 2));
            }
            if (!ranges.isEmpty()) {
                return ranges;
            }
        }
        return source.bedrockSlot() < 9 ? List.of(new QuickMoveRange(player, 9, player.size()))
                : List.of(new QuickMoveRange(player, 0, 9));
    }

    private boolean acceptsPayment(final int slot, final TradeOffer.Ingredient cost, final BedrockItem item) {
        if (cost == null || !cost.matches(item)) {
            return false;
        }
        final BedrockItem current = this.getItem(slot);
        return current.isEmpty() || current.amount() < this.maxStackSize(slot, item) && this.user.get(ItemRewriter.class).canMerge(item, current);
    }

    @Override
    public boolean handleButtonClick(final int button) {
        if (this.isClosing() || button < 0 || button >= this.offers.size()) {
            return false;
        }
        this.selected = button;
        this.refreshOutput();
        final TradeOffer offer = this.selectedOffer();
        if (!offer.available(this.tier)) {
            PacketFactory.sendJavaContainerSetContent(this.user, this);
            return true;
        }
        final InventoryTracker inventory = this.user.get(InventoryTracker.class);
        final Container player = inventory.getInventoryContainer();
        final InventoryPlacement.Plan<BedrockItem> plan = InventoryPlacement.plan(offer,
                new BedrockItem[]{this.items[0], this.items[1]}, player.getItems(),
                this.user.get(ItemRewriter.class)::maxStackSize);
        if (plan == null) {
            PacketFactory.sendJavaContainerSetContent(this.user, this);
            return true;
        }
        if (!plan.transfers().isEmpty()) {
            final List<ItemStackRequestAction> actions = new ArrayList<>();
            for (final InventoryPlacement.Transfer transfer : plan.transfers()) {
                final Container from = transfer.fromInventory() ? player : this;
                final Container to = transfer.fromInventory() ? this : player;
                final int source = transfer.fromInventory() ? transfer.source() : this.bedrockSlot(transfer.source());
                final int destination = transfer.fromInventory() ? this.bedrockSlot(transfer.destination()) : transfer.destination();
                final BedrockItem target = to.getItem(destination);
                actions.add(new ItemStackRequestAction.PlaceAction(transfer.amount(),
                        from.requestSlotInfo(source, from.getItem(source).netId()),
                        to.requestSlotInfo(destination, target.isEmpty() ? 0 : target.netId())));
            }
            final InventoryRequestTracker requests = this.user.get(InventoryRequestTracker.class);
            final ItemStackRequestInfo request = new ItemStackRequestInfo(requests.nextRequestId(), actions,
                    List.of(), TextProcessingEventOrigin.unknown);
            requests.addRequest(new InventoryRequestStorage(request, 0, inventory.getHudContainer().copy(),
                    List.of(this.copy(), player.copy())));
            player.setItems(plan.inventory());
            this.setItem(4, plan.inputs()[0]);
            this.setItem(5, plan.inputs()[1]);
            PacketFactory.sendBedrockInventoryRequest(this.user, new ItemStackRequestInfo[]{request});
            if (plan.repeat()) {
                requests.queueButtonClick(this, button);
            }
        }
        PacketFactory.sendJavaContainerSetContent(this.user, this);
        return true;
    }

    private boolean takeResult(final int revision, final byte button, final ContainerInput action) {
        final TradeOffer offer = this.selectedOffer();
        if (offer == null || this.trades.busy() || action == ContainerInput.PICKUP && button != 0) {
            return false;
        }
        final int available = offer.crafts(this.items[0], this.items[1], this.tier);
        if (available == 0) {
            return false;
        }
        final InventoryTracker inventory = this.user.get(InventoryTracker.class);
        final BedrockItem result = offer.result().copy();
        final int maximum = this.user.get(ItemRewriter.class).maxStackSize(result);
        final var destination = ResultDestination.find(inventory, result, maximum, button, action);
        if (destination == null) {
            return false;
        }
        final boolean quickMove = action == ContainerInput.QUICK_MOVE;
        final int crafts = quickMove ? Math.min(available, destination.space(maximum) / result.amount()) : 1;
        final int first = offer.first().item().amount() * crafts;
        final int second = offer.second() == null ? 0 : offer.second().item().amount() * crafts;
        if (!this.canPay(4, first) || second > 0 && !this.canPay(5, second)) {
            return false;
        }
        result.setAmount(result.amount() * crafts);
        final InventoryRequestTracker requests = this.user.get(InventoryRequestTracker.class);
        final int requestId = requests.nextRequestId();
        final List<ItemStackRequestAction> actions = new ArrayList<>();
        actions.add(new ItemStackRequestAction.CraftRecipeAction(offer.networkId(), crafts));
        actions.add(new ItemStackRequestAction.CraftResultsDeprecatedAction(List.of(result.copy()), 1));
        actions.add(new ItemStackRequestAction.ConsumeAction(first, this.requestSlotInfo(4, this.items[0].netId())));
        if (second > 0) {
            actions.add(new ItemStackRequestAction.ConsumeAction(second, this.requestSlotInfo(5, this.items[1].netId())));
        }
        actions.add(destination.transfer(requestId, result.amount()));
        final ItemStackRequestInfo request = new ItemStackRequestInfo(requestId, List.copyOf(actions), List.of(), TextProcessingEventOrigin.unknown);
        requests.addRequest(new InventoryRequestStorage(request, revision, inventory.getHudContainer().copy(), destination.snapshots(this)));
        this.trackResultRequest(requestId, offer, crafts, revision, quickMove);
        this.setItem(4, this.itemAfterRemovingAmount(this.items[0], first));
        if (second > 0) {
            this.setItem(5, this.itemAfterRemovingAmount(this.items[1], second));
        }
        destination.predict(result, requests);
        PacketFactory.sendBedrockInventoryRequest(this.user, new ItemStackRequestInfo[]{request});
        return true;
    }

    private boolean canPay(final int slot, final int count) {
        final Integer id = this.getItem(slot).netId();
        return id != null && id != 0 && this.canDiscardItem(slot, count);
    }

    void trackResultRequest(final int requestId, final TradeOffer offer, final int crafts,
                            final int revision, final boolean quickMove) {
        this.trades.begin(requestId, offer.networkId(), crafts, revision, quickMove);
        this.quickMoveOffer = quickMove ? offer : null;
    }

    public boolean handleResponse(final int requestId, final boolean success) {
        super.handleResponse(requestId, success);
        final TradeSession.Result pending = this.trades.respond(requestId, success, this.isClosing());
        if (pending == null) {
            return false;
        }
        final TradeOffer original = this.quickMoveOffer;
        this.quickMoveOffer = null;
        final boolean changed = pending.changed();
        if (changed) {
            this.offers = this.offers.stream().map(offer -> offer.networkId() == pending.networkId()
                    ? offer.used(pending.crafts()) : offer).toList();
        }
        this.refreshOutput();
        if (pending.continueQuickMove()) {
            this.user.get(InventoryRequestTracker.class).queueMerchantResult(this, original, pending.javaRevision());
        }
        return changed;
    }

    public boolean continueQuickMove(final TradeOffer original, final int revision) {
        // The server can reuse a recipe ID for a different exchange while the continuation waits.
        if (original.sameExchange(this.selectedOffer())) {
            this.takeResult(revision, (byte) 0, ContainerInput.QUICK_MOVE);
        }
        // Exhausted stock, full inventory, or a changed selection ends the
        // continuation without discarding subsequent user interactions.
        return true;
    }

    public TradeOffer selectedOffer() {
        return this.offers.isEmpty() ? null : this.offers.get(this.selected);
    }

    public long traderId() {
        return this.traderId;
    }

    public List<TradeOffer> offers() {
        return this.offers;
    }

    public int tier() {
        return this.tier;
    }

    public int experience() {
        return this.experience;
    }

    public boolean economy() {
        return this.economy;
    }

}
