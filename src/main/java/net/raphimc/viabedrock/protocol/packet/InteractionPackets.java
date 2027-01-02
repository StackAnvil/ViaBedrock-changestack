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
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.api.minecraft.BlockFace;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.api.model.BlockUsePrediction;
import net.raphimc.viabedrock.api.model.BoatPlacement;
import net.raphimc.viabedrock.api.model.ItemUsePrediction;
import net.raphimc.viabedrock.protocol.storage.PlayerInputStorage;
import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.api.model.entity.PlayerEntity;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.model.inventory.BedrockInventoryTransaction;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryActionData;
import net.raphimc.viabedrock.protocol.model.inventory.InventorySource;
import net.raphimc.viabedrock.protocol.model.inventory.LegacySetItemSlotData;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryTransactionData;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.rewriter.InventoryTransactionRewriter;
import net.raphimc.viabedrock.protocol.rewriter.ItemDataRewriter;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ActorSwingPacketFactory;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.PlayerActionPacketFactory;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.Direction;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ComplexInventoryTransaction_Type;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.*;
import net.raphimc.viabedrock.protocol.data.enums.java.EntityEvent;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.GameMode;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.InteractionHand;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.PlayerActionAction;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.ItemFoodProperties;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.Difficulty;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.model.EntityLink;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ActorLinkType;
import net.raphimc.viabedrock.protocol.storage.BlockUseStorage;
import net.raphimc.viabedrock.protocol.storage.BlockInteractionSoundTracker;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.logging.Level;

public final class InteractionPackets {

    // The block interaction range that ViaBedrock gives the Java player.
    private static final float BOAT_PLACEMENT_REACH = 5.7F;
    private static final String ITEM_USE_STOP_CHANNEL = "viabedrock:item_use_stop";

    private static final Set<String> CONSUMING_AIR_USE_ITEMS = Set.of(
            "minecraft:ender_pearl", "minecraft:wind_charge");

    private static final Set<String> CONTINUOUS_USE_ITEMS = Set.of(
            "minecraft:bow", "minecraft:crossbow", "minecraft:trident",
            "minecraft:potion", "minecraft:milk_bucket", "minecraft:ominous_bottle",
            "minecraft:spyglass", "minecraft:goat_horn", "minecraft:brush"
    );

    private InteractionPackets() {
    }

    public static boolean handlePlayerAction(final PacketWrapper wrapper, final PlayerActionAction action) {
        final InventoryTransactionRewriter transactionRewriter = wrapper.user().get(InventoryTransactionRewriter.class);
        final InventoryContainer inventory = wrapper.user().get(InventoryTracker.class).getInventoryContainer();

        if (action == PlayerActionAction.RELEASE_USE_ITEM) {
            final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
            final boolean release = clientPlayer.foodUseFeed().release();
            if (clientPlayer.isShieldBlocking()) {
                clientPlayer.setShieldBlockingHand(null);
                return true;
            }
            if (!release) {
                clientPlayer.setItemUseHand(InteractionHand.MAIN_HAND);
                return true;
            }
            final var tracker = wrapper.user().get(InventoryTracker.class);
            final ShooterRelease prediction = releaseItemUse(clientPlayer, tracker);
            if (prediction == null) {
                return true;
            }
            final PacketWrapper transactionPacket = PacketWrapper.create(ServerboundBedrockPackets.INVENTORY_TRANSACTION, wrapper.user());
            transactionPacket.write(transactionRewriter.getInventoryTransactionType(), prediction.transaction());
            transactionPacket.sendToServer(BedrockProtocol.class);
            prediction.commit(wrapper.user(), tracker);
            return true;
        }

        if (action == PlayerActionAction.CANCEL_USE_ITEM) {
            // Bedrock has no transaction for this, and a release would fire bows and tridents
            final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
            clientPlayer.foodUseFeed().stop();
            clientPlayer.setItemUseHand(InteractionHand.MAIN_HAND);
            return true;
        }

        if (action != PlayerActionAction.DROP_ITEM && action != PlayerActionAction.DROP_ALL_ITEMS) {
            return false;
        }

        final BedrockItem currentItem = inventory.getSelectedHotbarItem();
        if (currentItem.isEmpty()) {
            return true;
        }

        final BedrockInventoryTransaction transaction = dropTransaction(currentItem,
                inventory.getSelectedHotbarSlot(), action == PlayerActionAction.DROP_ALL_ITEMS);
        final PacketWrapper transactionPacket = PacketWrapper.create(ServerboundBedrockPackets.INVENTORY_TRANSACTION, wrapper.user());
        transactionPacket.write(transactionRewriter.getInventoryTransactionType(), transaction);
        transactionPacket.sendToServer(BedrockProtocol.class);
        // Successful drops can arrive without a slot echo. Debit locally before the next player action.
        final InventoryActionData debit = transaction.actions().getFirst();
        inventory.setItem(debit.slot(), debit.toItem());
        // A partial drop can replace the stack network ID without an inventory slot update.
        if (!debit.toItem().isEmpty() && wrapper.user().get(GameSessionStorage.class).isInventoryServerAuthoritative()) {
            wrapper.user().get(InventoryRequestTracker.class).markPartialDrop();
        }
        return true;
    }

    private static boolean chargesOnDraw(final ClientPlayerEntity player, final BedrockItem held) {
        final var shooter = player.user().get(ItemRewriter.class).getItemRegistry().airUseProperties(held).shooter();
        return shooter != null && shooter.chargeOnDraw();
    }

    static ShooterRelease releaseItemUse(final ClientPlayerEntity player, final InventoryTracker inventory) {
        // Java releases the current use without sending the hand again.
        final InteractionHand hand = player.itemUseHand();
        final int bowTicks = player.bowDrawTicks(inventory.getInventoryContainer().getSelectedHotbarSlot());
        final boolean fired = player.firedChargedItem();
        player.setItemUseHand(InteractionHand.MAIN_HAND);
        final var release = new InventoryTransactionData.ReleaseItemTransactionData(ItemReleaseActionType.Release,
                inventory.getInventoryContainer().getSelectedHotbarSlot(), itemInHand(inventory, hand), player.position(),
                hand == InteractionHand.OFF_HAND ? HandSlot.Offhand : HandSlot.Mainhand);
        if (!fired && hand == InteractionHand.MAIN_HAND) {
            final ItemRewriter items = player.user().get(ItemRewriter.class);
            if (items != null) {
                final var registry = items.getItemRegistry();
                if (registry != null && "minecraft:bow".equals(registry.identifier(release.itemInHand()))) {
                    // A second Java release can follow the server echo of an already finished short draw.
                    if (bowTicks < 0) {
                        return null;
                    }
                    if (bowTicks < 3) {
                        return ShooterRelease.plain(release);
                    }
                }
                final var predicted = ShooterRelease.predict(registry, inventory, release, player.javaGameMode());
                if (predicted != null) {
                    return predicted;
                }
            }
        }
        return ShooterRelease.plain(release);
    }

    static Integer tickFoodUse(final ClientPlayerEntity player) {
        final var feed = player.foodUseFeed();
        final Runnable restart = feed.takeQueuedRestart();
        if (restart != null) {
            restart.run();
        }
        if (feed.active() || feed.awaitingDrink()) {
            // Held input can start another drink before the server replaces it with an empty container.
            final BedrockItem held = itemInHand(player.user().get(InventoryTracker.class), player.itemUseHand());
            final int data = held.identifier() << 16 | held.data() & 0xFFFF;
            if (held.isEmpty()) {
                feed.stop();
            } else if (feed.awaitingDrink()) {
                feed.reconcileDrink(data, player.entityFlags().contains(ActorFlags.USINGITEM));
            } else if (!feed.matches(data)) {
                feed.stop();
            }
        }
        return feed.tick();
    }

    private static BedrockItem itemInHand(final InventoryTracker inventory, final InteractionHand hand) {
        return hand == InteractionHand.OFF_HAND ? inventory.getOffhandContainer().getItem(0)
                : inventory.getInventoryContainer().getSelectedHotbarItem();
    }

    static BedrockInventoryTransaction dropTransaction(
            final BedrockItem currentItem, final int hotbarSlot, final boolean dropAll) {
        final BedrockItem droppedItem = currentItem.copy();
        if (!dropAll) {
            droppedItem.setAmount(1);
        }
        final BedrockItem remainingItem;
        if (!dropAll && currentItem.amount() > 1) {
            remainingItem = currentItem.copy();
            remainingItem.setAmount(currentItem.amount() - 1);
        } else {
            remainingItem = BedrockItem.empty();
        }
        return new BedrockInventoryTransaction(
                0, null, List.of(
                        new InventoryActionData(
                                new InventorySource(InventorySourceType.Container_Inventory,
                                        ContainerID.CONTAINER_ID_INVENTORY.getValue(), InventorySourceFlags.No_Flag),
                                hotbarSlot, currentItem, remainingItem),
                        new InventoryActionData(
                                new InventorySource(InventorySourceType.World_Interaction,
                                        ContainerID.CONTAINER_ID_NONE.getValue(), InventorySourceFlags.No_Flag),
                                0, BedrockItem.empty(), droppedItem)),
                ComplexInventoryTransaction_Type.NormalTransaction,
                new InventoryTransactionData.NormalTransactionData());
    }

    public static void sendUseItemOnBlock(final UserConnection user, final BlockPosition position, final int faceInt,
                                          final Position3f clickPosition, final boolean insideBlock, final int sequence) {
        sendUseItemOnBlock(user, position, faceInt, clickPosition, insideBlock, sequence, HandSlot.Mainhand);
    }

    private static void sendUseItemOnBlock(final UserConnection user, final BlockPosition position, final int faceInt,
                                           final Position3f clickPosition, final boolean insideBlock, final int sequence,
                                           final HandSlot hand) {
        final Direction direction = Direction.getFromVerticalId(faceInt);
        if (direction == null) {
            ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown block face id: " + faceInt);
            return;
        }
        final BlockFace face = direction.blockFace();
        final ClientPlayerEntity clientPlayer = user.get(EntityTracker.class).getClientPlayer();
        final InventoryTracker inventoryTracker = user.get(InventoryTracker.class);
        final ChunkTracker chunkTracker = user.get(ChunkTracker.class);
        final InventoryTransactionRewriter inventoryTransactionRewriter = user.get(InventoryTransactionRewriter.class);
        final int slot = inventoryTracker.getInventoryContainer().getSelectedHotbarSlot();
        final boolean offhand = hand == HandSlot.Offhand;
        final var container = offhand ? inventoryTracker.getOffhandContainer() : inventoryTracker.getInventoryContainer();
        final BedrockItem selected = container.getItem(offhand ? 0 : slot);

        final BlockUseStorage blockUse = user.get(BlockUseStorage.class);
        final BlockUseStorage.Use use = blockUse.begin(sequence, insideBlock ? position : position.getRelative(face), clickPosition);
        final BedrockItem support = blockUse.takeSupport(use, position, hand, slot, selected);
        final BedrockItem usedItem = support != null && support.amount() < selected.amount() ? support : selected;
        final int state = chunkTracker.getBlockState(position);
        if (use.start()) {
            PlayerActionPacketFactory.sendBedrockPlayerAction(
                    user, clientPlayer.runtimeId(), PlayerActionType.StartItemUseOn,
                    position, insideBlock ? position : position.getRelative(face), faceInt);
        }

        if (blockUse.held() && use.successful()) {
            clientPlayer.startSwing(hand);
            ActorSwingPacketFactory.sendSwing(user, clientPlayer.runtimeId(), use.swingSource(), hand);
        }
        final BlockPlacementPrediction prediction;
        if (use.result() == BlockUsePrediction.Result.INTERACTED && hand == HandSlot.Mainhand
                && clientPlayer.javaGameMode() == GameMode.SURVIVAL && !usedItem.isEmpty()
                && "minecraft:bucket".equals(user.get(ItemRewriter.class).itemIdentifier(usedItem))) {
            prediction = bucketPickup(inventoryTracker, user.get(ItemRewriter.class),
                    user.get(BlockStateRewriter.class).blockState(state), slot, usedItem);
        } else {
            prediction = blockPlacementPrediction(inventoryTracker, clientPlayer.javaGameMode(), use.result(), hand, slot, usedItem);
        }
        final PacketWrapper transactionPacket = PacketWrapper.create(ServerboundBedrockPackets.INVENTORY_TRANSACTION, user);

        final BedrockInventoryTransaction inventoryTransaction = new BedrockInventoryTransaction(
                prediction.requestId(),
                prediction.slots(),
                prediction.actions(),
                ComplexInventoryTransaction_Type.ItemUseTransaction,
                new InventoryTransactionData.UseItemTransactionData(
                        ItemUseActionType.Place,
                        use.trigger(),
                        position,
                        faceInt,
                        slot,
                        hand,
                        usedItem,
                        clientPlayer.position(),
                        use.cursor(),
                        support != null && state == chunkTracker.bedrockAirId() ? support.blockRuntimeId() : state,
                        use.successful() ? ItemUsePredictedResult.Success : ItemUsePredictedResult.Failure,
                        ItemUseClientCooldownState.Off
                )
        );
        transactionPacket.write(inventoryTransactionRewriter.getInventoryTransactionType(), inventoryTransaction);

        transactionPacket.sendToServer(BedrockProtocol.class);

        if (blockUse.held() && use.trigger() == ItemUseTriggerType.Player_Input && !use.successful()
                && hand == HandSlot.Mainhand && clientPlayer.javaGameMode() == GameMode.ADVENTURE
                && usedItem.hasBlockState()) {
            final BedrockItem other = inventoryTracker.getOffhandContainer().getItem(0);
            if (other.isEmpty() || "minecraft:shield".equals(user.get(ItemRewriter.class).itemIdentifier(other))) {
                blockUse.rememberDeniedPlacement(sequence, (InventoryTransactionData.UseItemTransactionData) inventoryTransaction.transactionData(), other);
            }
        }

        if (blockUse.held() && use.airAllowed() && use.trigger() == ItemUseTriggerType.Player_Input && use.result() == BlockUsePrediction.Result.PLACED
                && usedItem.hasBlockState() && !prediction.remainder().isEmpty()) {
            // Native input invokes the block item's ordinary use after its first successful use-on.
            final PacketWrapper itemUse = PacketWrapper.create(ServerboundBedrockPackets.INVENTORY_TRANSACTION, user);
            itemUse.write(inventoryTransactionRewriter.getInventoryTransactionType(),
                    blockItemUseTransaction(hand, slot, prediction.remainder(), clientPlayer.position()));
            itemUse.sendToServer(BedrockProtocol.class);
        }
        if (!prediction.actions().isEmpty()) {
            for (final InventoryActionData change : prediction.actions()) {
                container.setItem(change.slot(), change.toItem().copy());
            }
            if (use.result() == BlockUsePrediction.Result.PLACED) {
                blockUse.rememberPlacement(hand, slot, prediction.remainder());
            }
        }
        sendBlockUseStop(user, blockUse.complete());
        if (prediction.refreshInventory()) {
            requestInventoryRefresh(user, inventoryTransactionRewriter);
        }
    }

    static BlockPlacementPrediction blockPlacementPrediction(final InventoryTracker inventory, final GameMode mode,
            final BlockUsePrediction.Result result, final HandSlot hand, final int hotbarSlot, final BedrockItem item) {
        if (result != BlockUsePrediction.Result.PLACED || mode == GameMode.CREATIVE || !item.hasBlockState() || item.isEmpty()) {
            return new BlockPlacementPrediction(0, List.of(), List.of(), item.copy(), false);
        }
        final BedrockItem remainder = item.copy();
        remainder.setAmount(remainder.amount() - 1);
        final BedrockItem remaining = remainder.amount() > 0 ? remainder : BedrockItem.empty();
        return slotChange(inventory, hand, hotbarSlot, item, remaining, false);
    }

    static boolean isBucketSource(final BlockState state) {
        return state != null && "0".equals(state.properties().get("liquid_depth"))
                && ("minecraft:water".equals(state.namespacedIdentifier()) || "minecraft:lava".equals(state.namespacedIdentifier()));
    }

    static BlockPlacementPrediction bucketPickup(final InventoryTracker inventory, final ItemRewriter items,
                                                  final BlockState state, final int slot, final BedrockItem bucket) {
        if (isBucketSource(state)) {
            final Integer id = items.getItems().get(state.namespacedIdentifier() + "_bucket");
            if (id != null && id > 0) {
                final BedrockItem filled = new BedrockItem(id, (short) 0, (byte) 1);
                if (bucket.amount() == 1) {
                    return slotChange(inventory, HandSlot.Mainhand, slot, bucket, filled, false);
                }
                final BedrockItem[] contents = inventory.getInventoryContainer().getItems();
                final BedrockItem remainder = bucket.copy();
                remainder.setAmount(bucket.amount() - 1);
                for (int i = 0; i < contents.length; i++) {
                    if (i == slot || !contents[i].isEmpty()) {
                        continue;
                    }
                    final InventorySource source = new InventorySource(InventorySourceType.Container_Inventory,
                            ContainerID.CONTAINER_ID_INVENTORY.getValue(), InventorySourceFlags.No_Flag);
                    return new BlockPlacementPrediction(inventory.nextLegacyRequestId(),
                            List.of(new LegacySetItemSlotData(ContainerEnumName.InventoryContainer, new byte[]{(byte) i, (byte) slot})),
                            List.of(new InventoryActionData(source, i, contents[i], filled),
                                    new InventoryActionData(source, slot, bucket, remainder)), remainder, false);
                }
                // The server drops the filled bucket when there is no free slot.
                return slotChange(inventory, HandSlot.Mainhand, slot, bucket, remainder, true);
            }
        }
        return new BlockPlacementPrediction(0, List.of(), List.of(), bucket.copy(), false);
    }

    private static BlockPlacementPrediction slotChange(final InventoryTracker inventory, final HandSlot hand,
                                                        final int hotbarSlot, final BedrockItem item, final BedrockItem remaining,
                                                        final boolean refreshInventory) {
        final int requestId = remaining.isEmpty() ? 0 : inventory.nextLegacyRequestId();
        final boolean offhand = hand == HandSlot.Offhand;
        // The offhand uses slot 0 for inventory actions and slot 1 for stack requests.
        final int slot = offhand ? 0 : hotbarSlot;
        final ContainerEnumName container = offhand ? ContainerEnumName.OffhandContainer : ContainerEnumName.InventoryContainer;
        final ContainerID source = offhand ? ContainerID.CONTAINER_ID_OFFHAND : ContainerID.CONTAINER_ID_INVENTORY;
        return new BlockPlacementPrediction(requestId,
                requestId == 0 ? List.of() : List.of(new LegacySetItemSlotData(container, new byte[]{(byte) (offhand ? 1 : slot)})),
                List.of(new InventoryActionData(new InventorySource(InventorySourceType.Container_Inventory,
                        source.getValue(), InventorySourceFlags.No_Flag), slot, item, remaining)), remaining, refreshInventory);
    }

    static BedrockInventoryTransaction blockItemUseTransaction(final HandSlot hand, final int slot, final BedrockItem item, final Position3f position) {
        return new BedrockInventoryTransaction(0, null, List.of(), ComplexInventoryTransaction_Type.ItemUseTransaction,
                new InventoryTransactionData.UseItemTransactionData(
                        ItemUseActionType.Use, ItemUseTriggerType.Unknown, new BlockPosition(0, 0, 0), -1,
                        slot, hand, item, position, new Position3f(0, 0, 0), 0,
                        ItemUsePredictedResult.Failure, ItemUseClientCooldownState.Off));
    }

    private static void sendOffhandAttempt(final UserConnection user, final BedrockInventoryTransaction transaction) {
        final PacketWrapper packet = PacketWrapper.create(ServerboundBedrockPackets.INVENTORY_TRANSACTION, user);
        packet.write(user.get(InventoryTransactionRewriter.class).getInventoryTransactionType(), transaction);
        packet.sendToServer(BedrockProtocol.class);
    }

    public static void releaseBlockUse(final UserConnection user) {
        final BlockUseStorage blockUse = user.get(BlockUseStorage.class);
        if (blockUse != null && blockUse.hasShieldUse()) {
            final InventoryTracker inventory = user.get(InventoryTracker.class);
            final ClientPlayerEntity player = user.get(EntityTracker.class).getClientPlayer();
            final int slot = inventory.getInventoryContainer().getSelectedHotbarSlot();
            final BedrockItem other = inventory.getOffhandContainer().getItem(0);
            if (blockUse.releaseShield(player.age(), slot, other)) {
                final var release = new InventoryTransactionData.ReleaseItemTransactionData(ItemReleaseActionType.Release,
                        slot, other, player.position(), HandSlot.Offhand);
                sendOffhandAttempt(user, new BedrockInventoryTransaction(0, null, null, ComplexInventoryTransaction_Type.ItemReleaseTransaction, release));
            }
        }
        stopBlockUse(user);
    }

    public static void stopBlockUse(final UserConnection user) {
        final BlockUseStorage blockUse = user.get(BlockUseStorage.class);
        if (blockUse != null) {
            sendBlockUseStop(user, blockUse.release());
        }
    }

    private static void sendBlockUseStop(final UserConnection user, final BlockPosition result) {
        if (result != null) {
            PlayerActionPacketFactory.sendBedrockPlayerAction(
                    user, user.get(EntityTracker.class).getClientPlayer().runtimeId(), PlayerActionType.StopItemUseOn,
                    result, new BlockPosition(0, 0, 0), 0);
        }
    }

    private static void requestInventoryRefresh(final UserConnection user, final InventoryTransactionRewriter inventoryTransactionRewriter) {
        final PacketWrapper refresh = PacketWrapper.create(ServerboundBedrockPackets.INVENTORY_TRANSACTION, user);
        refresh.write(inventoryTransactionRewriter.getInventoryTransactionType(), new BedrockInventoryTransaction(
                0, List.of(), List.of(), ComplexInventoryTransaction_Type.InventoryMismatch,
                new InventoryTransactionData.MismatchTransactionData()));
        refresh.sendToServer(BedrockProtocol.class);
    }

    private static boolean acceptsInventoryChange(final UserConnection user, final BedrockInventoryTransaction transaction) {
        if (transaction.actions().isEmpty()) {
            return true;
        }
        // A full content update can arrive before a batch whose first debit it already includes.
        final InventoryActionData first = transaction.actions().getFirst();
        if (first.source().type() != InventorySourceType.Container_Inventory || first.fromItem().isEmpty()) {
            return true;
        }
        final InventoryContainer inventory = user.get(InventoryTracker.class).getInventoryContainer();
        if (first.source().containerId() != inventory.containerId() || first.slot() < 0 || first.slot() >= inventory.size()) {
            return true;
        }
        final BedrockItem current = inventory.getItem(first.slot());
        final boolean sameSource = !current.isDifferent(first.fromItem());
        if (sameSource && current.amount() == first.fromItem().amount()) {
            return true;
        }
        if (current.isEmpty() && first.toItem().isEmpty()
                || !current.isDifferent(first.toItem()) && current.amount() == first.toItem().amount()) {
            // A standalone correction can still settle a pending click or supply a new stack ID.
            return !Objects.equals(current.netId(), first.toItem().netId()) || transaction.actions().stream().skip(1)
                    .noneMatch(action -> action.source().type() == InventorySourceType.Container_Inventory);
        }
        if (sameSource && !current.isDifferent(first.toItem())) {
            requestInventoryRefresh(user, user.get(InventoryTransactionRewriter.class));
            return false;
        }
        return true;
    }

    private static boolean acceptsServerTransaction(final UserConnection user, final BedrockInventoryTransaction transaction) {
        // Legacy slot lists describe client requests. Only actions contain authoritative items.
        final int requestId = transaction.legacyRequestId();
        if (requestId > 0 || (requestId & 1) != 0) {
            return false;
        }
        if (transaction.transactionType() == ComplexInventoryTransaction_Type.NormalTransaction) {
            return acceptsInventoryChange(user, transaction);
        }
        final HandSlot hand;
        if (transaction.transactionData() instanceof InventoryTransactionData.UseItemTransactionData use) {
            hand = use.handSlot();
        } else if (transaction.transactionData() instanceof InventoryTransactionData.UseItemOnEntityTransactionData interaction) {
            if (user.get(EntityTracker.class).getEntityByRid(interaction.entityRuntimeId()) == null) {
                return false;
            }
            hand = interaction.handSlot();
        } else if (transaction.transactionData() instanceof InventoryTransactionData.ReleaseItemTransactionData release) {
            hand = release.handSlot();
        } else {
            return true;
        }
        final ClientPlayerEntity player = user.get(EntityTracker.class).getClientPlayer();
        return player != null && !player.isDead()
                && (hand == HandSlot.Mainhand || hand == HandSlot.Offhand && user.get(GameSessionStorage.class).isOffhandParity());
    }

    private static PlayerEntity remoteExit(final EntityTracker tracker, final EntityLink link) {
        if (link.type() != ActorLinkType.None || (!link.immediate() && !link.riderInitiated())) {
            return null;
        }
        final Entity vehicle = tracker.getEntityByUid(link.fromEntityUniqueId());
        if (vehicle == null || vehicle.position() == null || !vehicle.position().isFinite()
                || !(tracker.getEntityByUid(link.toEntityUniqueId()) instanceof PlayerEntity player)
                || player == tracker.getClientPlayer() || player.mountEntityRuntimeId() != vehicle.runtimeId()
                || !vehicle.passengers().contains(player.uniqueId())) {
            return null;
        }
        final Position3f exit = link.riderInitiated() ? player.dismountExit(vehicle, vehicle.passengerExitMotion()) : vehicle.javaPosition();
        if (exit == null || !exit.isFinite()) {
            return null;
        }
        player.setJavaPosition(exit);
        return player;
    }

    public static void register(final BedrockProtocol protocol) {
        protocol.registerServerbound(ServerboundPackets26_3.USE_ITEM, ServerboundBedrockPackets.INVENTORY_TRANSACTION, wrapper -> {
            final EntityTracker entityTracker = wrapper.user().get(EntityTracker.class);
            final InventoryTracker inventoryTracker = wrapper.user().get(InventoryTracker.class);
            final InventoryContainer inventoryContainer = inventoryTracker.getInventoryContainer();
            final InventoryTransactionRewriter inventoryTransactionRewriter = wrapper.user().get(InventoryTransactionRewriter.class);

            final int javaHand = wrapper.read(Types.VAR_INT); // hand
            final int sequence = wrapper.read(Types.VAR_INT); // sequence
            final ItemUsePrediction prediction = wrapper.user().get(PlayerInputStorage.class).takeItemUsePrediction(sequence);
            final float yaw = wrapper.read(Types.FLOAT); // yaw
            final float pitch = wrapper.read(Types.FLOAT); // pitch

            if (javaHand < 0 || javaHand >= InteractionHand.values().length) {
                wrapper.cancel();
                return;
            }
            final InteractionHand hand = InteractionHand.values()[javaHand];
            final BedrockItem usedItem = itemInHand(inventoryTracker, hand);
            final ClientPlayerEntity clientPlayer = entityTracker.getClientPlayer();
            final ItemRewriter itemRewriter = wrapper.user().get(ItemRewriter.class);
            final String itemIdentifier = itemRewriter.itemIdentifier(usedItem);
            if (hand == InteractionHand.MAIN_HAND && !usedItem.isEmpty()
                    && "minecraft:written_book".equals(itemIdentifier)) {
                wrapper.cancel();
                // Bedrock opens signed books locally; Java waits for its server to open the reading screen.
                final PacketWrapper openBook = PacketWrapper.create(ClientboundPackets26_4.OPEN_BOOK, wrapper.user());
                openBook.write(Types.VAR_INT, javaHand);
                openBook.send(BedrockProtocol.class);
                return;
            }
            if (hand == InteractionHand.MAIN_HAND && BoatPlacement.isBoat(itemIdentifier)) {
                // Native places a boat with a block use on the water it looks at, before the air use.
                final ChunkTracker chunkTracker = wrapper.user().get(ChunkTracker.class);
                final BlockStateRewriter blockStateRewriter = wrapper.user().get(BlockStateRewriter.class);
                final BoatPlacement.Hit hit = BoatPlacement.waterHit(clientPlayer.position(), yaw, pitch, BOAT_PLACEMENT_REACH, position -> {
                    final BlockState state = blockStateRewriter.blockState(chunkTracker.getBlockState(position));
                    return state == null ? null : state.namespacedIdentifier();
                });
                if (hit != null) {
                    sendUseItemOnBlock(wrapper.user(), hit.position(), hit.face(), hit.click(), false, sequence);
                }
            }
            final ItemFoodProperties food = itemRewriter.foodProperties(usedItem);
            // Native still sends refused food use; only admission controls StartUsingItem.
            final boolean startUsingItem = food.food()
                    ? canStartFoodUse(clientPlayer, food, wrapper.user().get(GameSessionStorage.class))
                    : itemRewriter.getItemRegistry().airUseProperties(usedItem).timedUseTicks() != null
                            || isContinuousUseItem(itemIdentifier, itemIdentifier == null ? Set.of()
                                    : BedrockProtocol.MAPPINGS.getBedrockItemTags().getOrDefault(itemIdentifier, Set.of()));
            final int feedData = usedItem.identifier() << 16 | usedItem.data() & 0xFFFF;
            if (food.food() && startUsingItem && clientPlayer.foodUseFeed().matches(feedData)) {
                // Java can restart before the server confirms the previous use. Wait for the updated
                // stack, then recheck admission because eating can fill hunger or difficulty can change.
                wrapper.cancel();
                final var transactionType = inventoryTransactionRewriter.getInventoryTransactionType();
                final var user = wrapper.user();
                clientPlayer.foodUseFeed().holdRestart(() -> {
                    final BedrockItem current = hand == InteractionHand.OFF_HAND
                            ? inventoryTracker.getOffhandContainer().getItem(0)
                            : inventoryContainer.getSelectedHotbarItem();
                    if (current.isEmpty() || current.identifier() != usedItem.identifier() || current.data() != (feedData & 0xFFFF)
                            || !canStartFoodUse(clientPlayer, food, user.get(GameSessionStorage.class))) {
                        return;
                    }
                    final BedrockInventoryTransaction restartTransaction = beginItemUse(clientPlayer,
                            user.get(InventoryTracker.class), hand, inventoryContainer.getSelectedHotbarSlot(), current,
                            itemIdentifier, true, food, prediction);
                    if (restartTransaction == null) {
                        return;
                    }
                    clientPlayer.foodUseFeed().restart(feedData);
                    final PacketWrapper restart = PacketWrapper.create(ServerboundBedrockPackets.INVENTORY_TRANSACTION, user);
                    writeItemUse(restart, transactionType, restartTransaction, inventoryContainer);
                    if (!restart.isCancelled()) {
                        restart.sendToServer(BedrockProtocol.class);
                    }
                });
                return;
            }
            final BedrockInventoryTransaction transaction = beginItemUse(clientPlayer,
                    wrapper.user().get(InventoryTracker.class), hand,
                    inventoryContainer.getSelectedHotbarSlot(), usedItem, itemIdentifier,
                    startUsingItem, food, prediction);
            if (transaction == null) {
                wrapper.cancel();
                if (hand == InteractionHand.OFF_HAND && !"minecraft:shield".equals(itemIdentifier)) {
                    PacketFactory.sendJavaContainerSetContent(wrapper.user(), inventoryContainer);
                }
                return;
            }
            if (startUsingItem) {
                if ("minecraft:milk_bucket".equals(itemIdentifier) || "minecraft:potion".equals(itemIdentifier)) {
                    clientPlayer.foodUseFeed().startTimedUse(feedData, 32, false);
                } else if ("minecraft:honey_bottle".equals(itemIdentifier)) {
                    clientPlayer.foodUseFeed().startTimedUse(feedData, 40, true);
                } else if (food.food()) {
                    final Integer duration = itemRewriter.useDurationTicks(itemIdentifier);
                    if (duration != null && duration > 0) {
                        clientPlayer.foodUseFeed().startTimedUse(feedData, duration, true);
                    } else {
                        clientPlayer.foodUseFeed().start(feedData);
                    }
                } else {
                    clientPlayer.foodUseFeed().stop();
                }
            }
            writeItemUse(wrapper, inventoryTransactionRewriter.getInventoryTransactionType(), transaction, inventoryContainer);
            final BlockUseStorage blockUse = wrapper.user().get(BlockUseStorage.class);
            if (blockUse != null && hand == InteractionHand.MAIN_HAND && clientPlayer.javaGameMode() == GameMode.ADVENTURE) {
                final int slot = inventoryContainer.getSelectedHotbarSlot();
                final BedrockItem other = inventoryTracker.getOffhandContainer().getItem(0);
                final var fallback = blockUse.takeOffhandUse(sequence, slot, usedItem, other);
                if (fallback != null && !wrapper.isCancelled()) {
                    // The offhand starts on the same face after the main-hand air use.
                    wrapper.sendToServer(BedrockProtocol.class);
                    wrapper.cancel();
                    sendOffhandAttempt(wrapper.user(), new BedrockInventoryTransaction(0, null, null, ComplexInventoryTransaction_Type.ItemUseTransaction, fallback));
                    if (!other.isEmpty()) {
                        sendOffhandAttempt(wrapper.user(), blockItemUseTransaction(HandSlot.Offhand, slot, other, clientPlayer.position()));
                        clientPlayer.addAuthInputData(PlayerAuthInputData.StartUsingItem);
                        blockUse.startShieldUse(clientPlayer.age(), slot, other);
                    }
                }
            }
        });

        protocol.registerServerbound(ServerboundPackets26_3.USE_ITEM_ON, null, wrapper -> {
            wrapper.cancel();

            final InteractionHand hand = InteractionHand.values()[wrapper.read(Types.VAR_INT)]; // hand

            final BlockPosition position = wrapper.read(Types.BLOCK_POSITION1_14); // block position
            final int faceInt = wrapper.read(Types.UNSIGNED_BYTE); // face
            final Position3f clickPosition = new Position3f(
                    wrapper.read(Types.FLOAT), // x
                    wrapper.read(Types.FLOAT), // y
                    wrapper.read(Types.FLOAT)  // z
            );
            final boolean insideBlock = wrapper.read(Types.BOOLEAN); // inside block
            wrapper.read(Types.BOOLEAN); // world border, this doesn't exist on Bedrock.

            final int sequence = wrapper.read(Types.VAR_INT);
            final Direction direction = Direction.getFromVerticalId(faceInt);
            if (direction == null) {
                PacketFactory.sendJavaBlockChangedAck(wrapper.user(), sequence);
                return;
            }
            final ChunkTracker chunkTracker = wrapper.user().get(ChunkTracker.class);
            final BlockPosition placedPosition = insideBlock ? position : position.getRelative(direction.blockFace());
            final InventoryTracker inventoryTracker = wrapper.user().get(InventoryTracker.class);
            final boolean offhand = hand == InteractionHand.OFF_HAND;
            final BedrockItem usedItem = offhand ? inventoryTracker.getOffhandContainer().getItem(0)
                    : inventoryTracker.getInventoryContainer().getSelectedHotbarItem();
            final BlockUseStorage held = wrapper.user().get(BlockUseStorage.class);
            if (held != null && held.hasShieldUse() && held.usingShield(inventoryTracker.getInventoryContainer().getSelectedHotbarSlot(), inventoryTracker.getOffhandContainer().getItem(0))) {
                PacketFactory.sendJavaBlockChangedAck(wrapper.user(), sequence);
                return;
            }
            if (offhand && (!wrapper.user().get(GameSessionStorage.class).isOffhandParity() || !usedItem.hasBlockState())) {
                PacketFactory.sendJavaBlockUpdate(wrapper.user(), position, chunkTracker.getJavaBlockState(position));
                if (!placedPosition.equals(position)) {
                    PacketFactory.sendJavaBlockUpdate(wrapper.user(), placedPosition, chunkTracker.getJavaBlockState(placedPosition));
                }
                PacketFactory.sendJavaBlockChangedAck(wrapper.user(), sequence);
                PacketFactory.sendJavaContainerSetContent(wrapper.user(),
                        wrapper.user().get(InventoryTracker.class).getInventoryContainer());
                return;
            }
            wrapper.user().get(BlockInteractionSoundTracker.class).recordInteraction(position,
                    BedrockProtocol.MAPPINGS.getJavaBlockStates().inverse().get(chunkTracker.getJavaBlockState(position)));
            if (usedItem.hasBlockState()) {
                wrapper.user().get(BlockInteractionSoundTracker.class).recordPlacement(position, placedPosition);
            }
            chunkTracker.trackBlockPrediction(sequence, position, placedPosition);
            sendUseItemOnBlock(wrapper.user(), position, faceInt, clickPosition, insideBlock, sequence,
                    offhand ? HandSlot.Offhand : HandSlot.Mainhand);
        });
        protocol.registerClientbound(ClientboundBedrockPackets.INVENTORY_TRANSACTION, null, wrapper -> {
            final InventoryTransactionRewriter inventoryTransactionRewriter = wrapper.user().get(InventoryTransactionRewriter.class);
            final InventoryTracker inventoryTracker = wrapper.user().get(InventoryTracker.class);

            wrapper.cancel();
            final BedrockInventoryTransaction inventoryTransaction = wrapper.read(inventoryTransactionRewriter.getInventoryTransactionType());

            if (!acceptsServerTransaction(wrapper.user(), inventoryTransaction)) {
                return;
            }

            // Apply the entire correction before an authoritative slot can release queued clicks.
            final Map<Container, Set<Integer>> changed = new LinkedHashMap<>();
            for (final InventoryActionData action : inventoryTransaction.actions()) {
                if (action.source().type() != InventorySourceType.Container_Inventory) {
                    continue;
                }
                final Container container = inventoryTracker.getContainerClientboundSlot(
                        (byte) action.source().containerId(), action.slot(), null, null);
                if (container == null) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received inventory action for unknown container ID: " + action.source().containerId());
                    continue;
                }
                container.retainStackIdentity(action.slot(), action.toItem());
                if (container.setServerItem(action.slot(), action.toItem())) {
                    changed.computeIfAbsent(container, ignored -> new LinkedHashSet<>()).add(action.slot());
                }
            }
            final var requests = wrapper.user().get(InventoryRequestTracker.class);
            changed.forEach((container, slots) -> {
                for (final int slot : slots) {
                    requests.handleAuthoritativeSlot(container, slot);
                }
                PacketFactory.sendJavaContainerSetContent(wrapper.user(), container);
            });

            // The server already resolved the action. Replaying a click or attack would send another request.
            if (inventoryTransaction.transactionData() instanceof InventoryTransactionData.ReleaseItemTransactionData release
                    && release.actionType() == ItemReleaseActionType.Use
                    && wrapper.user().get(ChannelStorage.class).hasChannel(ITEM_USE_STOP_CHANNEL)) {
                final PacketWrapper stop = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, wrapper.user());
                stop.write(Types.STRING, ITEM_USE_STOP_CHANNEL);
                stop.send(BedrockProtocol.class);
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.COMPLETED_USING_ITEM, ClientboundPackets26_4.ENTITY_EVENT, wrapper -> {
            final short usedItemId = wrapper.read(BedrockTypes.SHORT_LE);
            final int useMethod = wrapper.read(BedrockTypes.INT_LE);
            // The matching native handler accepts only use methods 0 through 16.
            if (useMethod < 0 || useMethod > 16) {
                wrapper.cancel();
                return;
            }
            final ClientPlayerEntity player = wrapper.user().get(EntityTracker.class).getClientPlayer();
            if (!player.foodUseFeed().complete(usedItemId)) {
                // A late completion must not end another use or discard a queued restart.
                wrapper.cancel();
                return;
            }
            final InventoryTracker inventory = wrapper.user().get(InventoryTracker.class);
            final BedrockItem heldItem = itemInHand(inventory, player.itemUseHand());
            if (heldItem.isEmpty() || heldItem.identifier() != usedItemId) {
                // A completion for a previous selected item must not consume its replacement.
                wrapper.cancel();
                return;
            }
            player.setItemUseHand(InteractionHand.MAIN_HAND);
            wrapper.write(Types.INT, player.javaId());
            wrapper.write(Types.BYTE, EntityEvent.USE_ITEM_COMPLETE.getValue());
        });
        protocol.registerClientbound(ClientboundBedrockPackets.SET_ENTITY_LINK, ClientboundPackets26_4.ENTITY_POSITION_SYNC, wrapper -> {
            final EntityTracker entityTracker = wrapper.user().get(EntityTracker.class);
            final EntityLink link = wrapper.read(BedrockTypes.ENTITY_LINK);
            final PlayerEntity rider = remoteExit(entityTracker, link);
            entityTracker.applyEntityLink(link);
            sendPassengerUpdates(wrapper, entityTracker);
            if (rider == null) {
                wrapper.cancel();
                return;
            }

            // The Java client can process both links before its first riding tick.
            // Send the destination after the passenger list so the player is free to move.
            PassengerOfBlockPackets.sendPlayerPose(rider, null);
            PassengerOfBlockPackets.writePassengerSnap(wrapper, rider);
        });

    }

    static boolean canStartFoodUse(final ClientPlayerEntity player, final ItemFoodProperties food, final GameSessionStorage session) {
        final var hunger = player.attributes().get("minecraft:player.hunger");
        final boolean ignoresHunger = player.javaGameMode() == GameMode.CREATIVE
                || session != null && session.getDifficulty() == Difficulty.Peaceful;
        return hunger == null || food.allowsUse(hunger.computeClampedValue(), hunger.maxValue(), ignoresHunger);
    }

    static void writeItemUse(final PacketWrapper wrapper, final Type<BedrockInventoryTransaction> transactionType,
                             final BedrockInventoryTransaction transaction, final InventoryContainer inventory) {
        wrapper.write(transactionType, transaction);
        if (transaction.actions() == null || transaction.actions().isEmpty()) {
            return;
        }
        // Native commits its hotbar debit after the request; the resulting equipment update follows it.
        wrapper.sendToServer(BedrockProtocol.class);
        wrapper.cancel();
        final var debit = transaction.actions().getFirst();
        final BedrockItem remainder = debit.toItem().copy();
        remainder.setNetId(inventory.getItem(debit.slot()).netId());
        inventory.setItem(debit.slot(), remainder.isEmpty() ? BedrockItem.empty() : remainder);
        // Java can send use while cooldown suppresses its local debit. Publish the core-owned prediction.
        final PacketWrapper quantity = PacketWrapper.create(ClientboundPackets26_4.CONTAINER_SET_SLOT, wrapper.user());
        quantity.write(Types.VAR_INT, (int) inventory.javaContainerId());
        quantity.write(Types.VAR_INT, 0);
        quantity.write(Types.SHORT, (short) inventory.javaSlot(debit.slot()));
        quantity.write(VersionedTypes.V26_4.item, inventory.getJavaItem(debit.slot()));
        quantity.send(BedrockProtocol.class);
    }

    static BedrockInventoryTransaction beginItemUse(final ClientPlayerEntity player,
            final InventoryTracker inventory, final InteractionHand hand, final int hotbarSlot, final BedrockItem item,
            final String identifier, final boolean startUsingItem) {
        return beginItemUse(player, inventory, hand, hotbarSlot, item, identifier, startUsingItem, ItemFoodProperties.NONE, null);
    }

    static BedrockInventoryTransaction beginItemUse(final ClientPlayerEntity player,
            final InventoryTracker inventory, final InteractionHand hand, final int hotbarSlot, final BedrockItem item,
            final String identifier, final boolean startUsingItem, final ItemFoodProperties food,
            final ItemUsePrediction prediction) {
        if (item.isEmpty()) {
            return null;
        }
        if ("minecraft:shield".equals(identifier)) {
            player.setItemUseHand(InteractionHand.MAIN_HAND);
            player.setShieldBlockingHand(hand);
            return null;
        }
        if (hand == InteractionHand.OFF_HAND && !player.canUseFromOffhand(identifier, food.food())) {
            return null;
        }
        player.setShieldBlockingHand(null);
        if (startUsingItem) {
            player.addAuthInputData(PlayerAuthInputData.StartUsingItem);
        }
        final boolean flightRocket = isFlightRocket(identifier, player.isGliding());
        final boolean consumingAirUse = flightRocket || (identifier != null && CONSUMING_AIR_USE_ITEMS.contains(identifier));
        final boolean predictsConsumption = consumingAirUse && (prediction == null || prediction.consumed());
        int legacyRequestId = 0;
        List<LegacySetItemSlotData> legacySlots = null;
        List<InventoryActionData> actions = null;
        final BedrockItem heldItem = item.copy();
        final boolean firing = hand == InteractionHand.MAIN_HAND && ItemDataRewriter.chargedProjectile(heldItem.tag()) != null
                && ("minecraft:crossbow".equals(identifier) || chargesOnDraw(player, heldItem));
        player.setItemUseHand(startUsingItem ? hand : InteractionHand.MAIN_HAND, firing);
        if (startUsingItem && hand == InteractionHand.MAIN_HAND && "minecraft:bow".equals(identifier)) {
            player.startBowDraw(hotbarSlot);
        }
        if (consumingAirUse || firing) {
            heldItem.setNetId(null);
        }
        if (firing || predictsConsumption && player.javaGameMode() != GameMode.CREATIVE) {
            final BedrockItem remaining = heldItem.copy();
            if (firing) {
                remaining.tag().remove("chargedItem");
            } else {
                remaining.setAmount(remaining.amount() - 1);
            }
            legacyRequestId = inventory.nextLegacyRequestId();
            legacySlots = List.of(new LegacySetItemSlotData(
                    ContainerEnumName.InventoryContainer, new byte[]{(byte) hotbarSlot}));
            actions = List.of(new InventoryActionData(
                    new InventorySource(InventorySourceType.Container_Inventory,
                            ContainerID.CONTAINER_ID_INVENTORY.getValue(), InventorySourceFlags.No_Flag),
                    hotbarSlot, heldItem.copy(), remaining.amount() > 0 ? remaining : BedrockItem.empty()));
        }
        final BedrockInventoryTransaction transaction = new BedrockInventoryTransaction(
                legacyRequestId, legacySlots, actions, ComplexInventoryTransaction_Type.ItemUseTransaction,
                new InventoryTransactionData.UseItemTransactionData(
                        ItemUseActionType.Use,
                        ItemUseTriggerType.Unknown,
                        new BlockPosition(0, 0, 0), 255, hotbarSlot,
                        hand == InteractionHand.OFF_HAND ? HandSlot.Offhand : HandSlot.Mainhand, heldItem,
                        player.position(), Position3f.ZERO, 0,
                        ItemUsePredictedResult.Failure,
                        ItemUseClientCooldownState.Off));
        if (flightRocket) {
            player.pendingFlightItemUses().addLast(transaction);
            return null;
        }
        return transaction;
    }

    static boolean isContinuousUseItem(final String identifier, final Set<String> tags) {
        return identifier != null && (tags.contains("minecraft:is_food") || CONTINUOUS_USE_ITEMS.contains(identifier));
    }

    static boolean isFlightRocket(final String identifier, final boolean gliding) {
        return gliding && "minecraft:firework_rocket".equals(identifier);
    }

    static void sendPassengerUpdates(final PacketWrapper source, final EntityTracker entityTracker) {
        for (Entity vehicle : entityTracker.drainPassengerUpdates()) {
            PlayerActionPacketFactory.sendJavaSetPassengers(source.user(), vehicle);
        }
    }

    record BlockPlacementPrediction(int requestId, List<LegacySetItemSlotData> slots,
                                    List<InventoryActionData> actions, BedrockItem remainder, boolean refreshInventory) { }

}
