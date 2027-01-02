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

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.Via;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.IntTag;
import com.viaversion.nbt.tag.NumberTag;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.Vector3d;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandlers;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.exception.InformativeException;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import com.viaversion.viaversion.util.Pair;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.HoveredActor;
import net.raphimc.viabedrock.api.model.BedrockBlockState;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.api.model.BorderBlockAnimation;
import net.raphimc.viabedrock.api.model.CameraMovement;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.api.model.NativeActorAttack;
import net.raphimc.viabedrock.api.model.container.player.OffhandContainer;
import net.raphimc.viabedrock.api.model.entity.AbstractHorseEntity;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.api.model.entity.PlayerEntity;
import net.raphimc.viabedrock.api.util.BitSets;
import net.raphimc.viabedrock.api.util.MathUtil;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ActorSwingPacketFactory;
import net.raphimc.viabedrock.api.model.PlayerCorrection;
import net.pistonmaster.stackanvil.movement.MovementCorrectionTiming;
import net.raphimc.viabedrock.api.model.PlayerInput;
import net.raphimc.viabedrock.api.model.PlayerPrediction;
import net.raphimc.viabedrock.api.model.VehiclePrediction;
import net.raphimc.viabedrock.api.model.PlayerPosture;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.Enchant_Type;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.SharedTypes_Legacy_ArmorSlot;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.BedrockMappingData;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import net.raphimc.viabedrock.protocol.data.enums.Direction;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.AbilitiesIndex;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ComplexInventoryTransaction_Type;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.SerializedAbilitiesData_SerializedAbilitiesLayer;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.*;
import net.raphimc.viabedrock.protocol.data.enums.java.*;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.*;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.ItemUseModifiers;
import net.raphimc.viabedrock.protocol.model.Position2f;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.provider.CameraRotationProvider;
import net.raphimc.viabedrock.protocol.provider.EmoteProvider;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.rewriter.blockentity.SignBlockEntityRewriter;
import net.raphimc.viabedrock.protocol.rewriter.GameTypeRewriter;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.rewriter.item.AdventureModeBlocks;
import net.raphimc.viabedrock.protocol.model.inventory.BedrockInventoryTransaction;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryActionData;
import net.raphimc.viabedrock.protocol.model.inventory.InventorySource;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryTransactionData;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.rewriter.InventoryTransactionRewriter;
import net.raphimc.viabedrock.protocol.storage.*;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import net.raphimc.viabedrock.protocol.types.inventory.ItemStackRequestType;

import java.math.BigInteger;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;

public final class ClientPlayerPackets {

    private static final float GROUNDED_BOAT_FALL = -0.0392F;
    private static final Set<PlayerAuthInputData> DISMOUNT_SNEAK_EVENTS = EnumSet.of(PlayerAuthInputData.SneakCurrentRaw,
            PlayerAuthInputData.SneakPressedRaw, PlayerAuthInputData.SneakReleasedRaw);
    private static final int CREDITS_START = 0;
    private static final int CREDITS_END = 1;

    private static final PacketHandler CLIENT_PLAYER_GAME_MODE_INFO_UPDATE = wrapper -> {
        final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();

        final PacketWrapper playerInfoUpdate = PacketWrapper.create(ClientboundPackets26_4.PLAYER_INFO_UPDATE, wrapper.user());
        playerInfoUpdate.write(Types.PROFILE_ACTIONS_ENUM1_21_4, BitSets.create(8, PlayerInfoUpdateAction.UPDATE_GAME_MODE)); // actions
        playerInfoUpdate.write(Types.VAR_INT, 1); // length
        playerInfoUpdate.write(Types.UUID, clientPlayer.javaUuid()); // uuid
        playerInfoUpdate.write(Types.VAR_INT, clientPlayer.javaGameMode().ordinal()); // game mode
        playerInfoUpdate.send(BedrockProtocol.class);
    };

    private static final PacketHandler CLIENT_PLAYER_GAME_MODE_UPDATE = wrapper -> sendGameModeUpdate(wrapper, 0);

    private static void sendGameModeUpdate(final PacketWrapper wrapper, final long tick) {
        final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
        PacketFactory.sendJavaGameEvent(wrapper.user(), GameEventType.CHANGE_GAME_MODE, clientPlayer.javaGameMode().ordinal());
        // Java's game event writes its own spectator abilities. Apply native owners afterwards.
        final PlayerModeStorage modes = wrapper.user().get(PlayerModeStorage.class);
        if (modes != null) {
            modes.send(wrapper.user(), true, tick);
        }
        HudPackets.sendNativeRoot(wrapper.user(), true);
    }

    static boolean mayMine(final UserConnection user, final ClientPlayerEntity player, final BlockPosition position) {
        if (user.get(GameSessionStorage.class).isImmutableWorld() && !player.abilities().getBooleanValue(AbilitiesIndex.PrivilegedBuilder)) {
            return false;
        }
        return player.abilities().getBooleanValue(AbilitiesIndex.Mine) || heldItemMayBreak(user, position);
    }

    /** A held item's CanDestroy list admits mining without the Mine ability, like the native destroy permission check. */
    static boolean heldItemMayBreak(final UserConnection user, final BlockPosition position) {
        final BedrockItem held = user.get(InventoryTracker.class).getInventoryContainer().getSelectedHotbarItem();
        if (held == null || held.isEmpty()) {
            return false;
        }
        final BlockStateRewriter blocks = user.get(BlockStateRewriter.class);
        final BlockState state = blocks.blockState(user.get(ChunkTracker.class).getBlockState(position));
        return AdventureModeBlocks.allows(held.canBreak(), state instanceof BedrockBlockState bedrock ? bedrock.namespacedIdentifier() : null,
                blocks::restrictionBlocks);
    }

    /** Adds the Border Block dust of one native client block animation pass. */
    static void animateBorderBlocks(final UserConnection user, final ClientPlayerEntity clientPlayer) {
        final GameRulesStorage gameRules = user.get(GameRulesStorage.class);
        final ChunkTracker chunkTracker = user.get(ChunkTracker.class);
        if (gameRules == null || chunkTracker == null || !Boolean.TRUE.equals(gameRules.getGameRule("showBorderEffect"))) {
            return;
        }
        final BlockStateRewriter blocks = user.get(BlockStateRewriter.class);
        for (BorderBlockAnimation.Particle particle : BorderBlockAnimation.tick(clientPlayer.position(), ThreadLocalRandom.current(), (x, y, z) ->
                blocks.blockState(chunkTracker.getBlockState(new BlockPosition(x, y, z))) instanceof BedrockBlockState state
                        && "minecraft:border_block".equals(state.namespacedIdentifier()))) {
            final BedrockMappingData.JavaParticle javaParticle = BedrockProtocol.MAPPINGS.getBedrockToJavaLevelEventParticles().get(particle.type());
            if (javaParticle != null) {
                PacketFactory.sendJavaLevelParticles(user, particle.position(), javaParticle);
            }
        }
    }

    static void updateDestroyDirection(final ClientPlayerEntity clientPlayer, final BlockPosition position,
                                       final Direction direction, final boolean serverAuthoritative) {
        final ClientPlayerEntity.BlockBreakingInfo breakingInfo = clientPlayer.blockBreakingInfo();
        if (breakingInfo == null) {
            clientPlayer.updateBlockBreakingAfterClose(position, direction);
            return;
        }
        if (!breakingInfo.position().equals(position)) {
            return;
        }

        clientPlayer.setBlockBreakingInfo(new ClientPlayerEntity.BlockBreakingInfo(position, direction));
        if (serverAuthoritative) {
            clientPlayer.addAuthInputBlockAction(new ClientPlayerEntity.AuthInputBlockAction(PlayerActionType.ContinueDestroyBlock, position, direction.ordinal()));
        }
    }

    static void writeSpearJabTransaction(final PacketWrapper wrapper, final Type<BedrockItem> itemType,
                                        final int hotbarSlot, final BedrockItem held,
                                        final Position3f position, final Position3f rotation) {
        final Position3f direction = MathUtil.calculateCameraOrientation(rotation.y(), rotation.x());
        wrapper.write(BedrockTypes.VAR_INT, 0); // legacy request id
        wrapper.write(Types.BOOLEAN, false); // has legacy data
        wrapper.write(BedrockTypes.UNSIGNED_VAR_INT, ComplexInventoryTransaction_Type.ItemUseTransaction.getValue());
        wrapper.write(BedrockTypes.UNSIGNED_VAR_INT, 0); // actions count
        wrapper.write(BedrockTypes.VAR_INT, ItemUseActionType.Use_As_Attack.getValue());
        wrapper.write(Types.BYTE, (byte) ItemUseTriggerType.Unknown.getValue());
        wrapper.write(BedrockTypes.BLOCK_POSITION, new BlockPosition(0, 0, 0));
        wrapper.write(Types.BYTE, (byte) 0); // face
        wrapper.write(BedrockTypes.VAR_INT, hotbarSlot);
        wrapper.write(Types.BYTE, (byte) HandSlot.Mainhand.getValue());
        wrapper.write(itemType, held);
        wrapper.write(BedrockTypes.POSITION_3F, position);
        wrapper.write(BedrockTypes.POSITION_3F, position.add(direction));
        wrapper.write(BedrockTypes.UNSIGNED_VAR_INT, 0); // block runtime id
        wrapper.write(Types.BYTE, (byte) ItemUsePredictedResult.Failure.getValue());
        wrapper.write(Types.BYTE, (byte) ItemUseClientCooldownState.Off.getValue());
    }

    static Entity predictedVehicle(final EntityTracker entityTracker, final ClientPlayerEntity clientPlayer) {
        final Entity vehicle = entityTracker.getEntityByRid(clientPlayer.mountEntityRuntimeId());
        // Native vehicle input intent follows only the passenger in the controlling seat.
        if (vehicle == null || !vehicle.controlledBy(clientPlayer.uniqueId())
                || !(vehicle.javaType().isOrHasParent(EntityTypes26_4.ABSTRACT_BOAT)
                || vehicle instanceof AbstractHorseEntity horse && horse.isClientPredicted())) {
            return null;
        }
        return vehicle;
    }

    /**
     * Java simulates any mount its local player controls and then ignores entity moves for it. Bedrock moves every
     * vehicle except predicted boats and horses on the server, so the server's position must reach Java as a
     * vehicle correction instead.
     */
    static boolean isServerMovedVehicle(final EntityTracker entityTracker, final ClientPlayerEntity clientPlayer, final Entity vehicle) {
        if (clientPlayer == null || vehicle.runtimeId() != clientPlayer.mountEntityRuntimeId()
                || vehicle.mountEntityRuntimeId() != -1 || vehicle.passengers().isEmpty()) {
            return false;
        }
        // Plain Java still simulates its first passenger's vehicle if Bedrock selects an empty seat.
        final int seat = vehicle.controllingSeat();
        final int javaDriver = seat >= 0 && seat < vehicle.passengers().size() ? seat : 0;
        return vehicle.passengers().get(javaDriver) == clientPlayer.uniqueId() && predictedVehicle(entityTracker, clientPlayer) == null;
    }

    static void handleNativeActorAttack(final UserConnection user, final NativeActorAttack attack) {
        final Entity entity = user.get(EntityTracker.class).nativeAttackTarget(attack);
        if (entity == null) {
            return;
        }
        sendActorAttack(user, entity, attack.position());
    }

    private static void sendMiningSwing(final ClientPlayerEntity player) {
        if (player.startSwing(HandSlot.Mainhand)) {
            ActorSwingPacketFactory.sendSwing(player.user(), player.runtimeId(), ActorSwingSource.Mine, HandSlot.Mainhand);
        }
    }

    private static void sendActorAttack(final UserConnection user, final Entity entity, final Position3f hit) {
        final ClientPlayerEntity player = user.get(EntityTracker.class).getClientPlayer();
        final InventoryContainer inventoryContainer = user.get(InventoryTracker.class).getInventoryContainer();
        final PacketWrapper wrapper = PacketWrapper.create(ServerboundBedrockPackets.INVENTORY_TRANSACTION, user);
        wrapper.write(BedrockTypes.VAR_INT, 0); // legacy request id
        wrapper.write(Types.BOOLEAN, false); // has legacy data
        wrapper.write(BedrockTypes.UNSIGNED_VAR_INT, ComplexInventoryTransaction_Type.ItemUseOnEntityTransaction.getValue()); // transaction type
        wrapper.write(BedrockTypes.UNSIGNED_VAR_INT, 0); // actions count
        wrapper.write(BedrockTypes.UNSIGNED_VAR_LONG, entity.runtimeId()); // entity runtime id
        wrapper.write(BedrockTypes.VAR_INT, ItemUseOnActorActionType.Attack.getValue()); // action type
        wrapper.write(BedrockTypes.VAR_INT, (int) inventoryContainer.getSelectedHotbarSlot()); // hotbar slot
        wrapper.write(Types.UNSIGNED_BYTE, (short) HandSlot.Mainhand.getValue()); // hand
        wrapper.write(user.get(ItemRewriter.class).newItemType(), inventoryContainer.getSelectedHotbarItem()); // held item
        wrapper.write(BedrockTypes.POSITION_3F, player.position()); // player position
        wrapper.write(BedrockTypes.POSITION_3F, hit); // click position

        // A newly admitted swing brackets the hit. An active swing never suppresses damage.
        final boolean swing = player.startSwing(HandSlot.Mainhand);
        if (swing) {
            ActorSwingPacketFactory.sendSwing(user, player.runtimeId(), ActorSwingSource.Attack, HandSlot.Mainhand);
        }
        wrapper.sendToServer(BedrockProtocol.class);
        if (swing) {
            ActorSwingPacketFactory.sendSwing(user, player.runtimeId(), ActorSwingSource.Attack, HandSlot.Mainhand);
        }
        player.cancelNextSwingPacket();
    }

    /** Records the actor under the Java crosshair and reports a change to the server like the native client. */
    public static void hoverActor(final UserConnection user, final HoveredActor hovered) {
        final EntityTracker entityTracker = user.get(EntityTracker.class);
        final ClientPlayerEntity clientPlayer = entityTracker.getClientPlayer();
        final Entity entity = hovered.javaEntityId() < 0 ? null : entityTracker.getEntityByJid(hovered.javaEntityId());
        final long runtimeId = entity == null || entity == clientPlayer ? 0L : entity.runtimeId();
        final Position3f position = runtimeId == 0L ? null : entityTracker.interactionClickPosition(hovered.javaEntityId(),
                new Vector3d(hovered.x(), hovered.y(), hovered.z()));
        if (clientPlayer.hoverActor(runtimeId, position)) {
            sendInteractUpdate(user, clientPlayer);
        }
    }

    private static void sendInteractUpdate(final UserConnection user, final ClientPlayerEntity clientPlayer) {
        final PacketWrapper interact = PacketWrapper.create(ServerboundBedrockPackets.INTERACT, user);
        writeInteractUpdate(interact, clientPlayer);
        interact.sendToServer(BedrockProtocol.class);
    }

    /**
     * Reports the hovered actor. The server answers with the player's interact text for that actor and the held item, so
     * a native client sends this when the target, its metadata or the held item changes.
     */
    public static void writeInteractUpdate(final PacketWrapper wrapper, final ClientPlayerEntity clientPlayer) {
        wrapper.write(Types.UNSIGNED_BYTE, (short) InteractPacketPayload_Action.InteractUpdate.getValue()); // action
        wrapper.write(BedrockTypes.UNSIGNED_VAR_LONG, clientPlayer.hoveredActorRuntimeId()); // target entity runtime id
        wrapper.write(BedrockTypes.OPTIONAL_POSITION_3F, clientPlayer.hoveredActorPosition()); // position
    }

    static void writeOpenInventoryInteraction(final PacketWrapper wrapper, final ClientPlayerEntity clientPlayer) {
        final long mountRuntimeId = clientPlayer.mountEntityRuntimeId();
        writeOpenInventoryInteraction(wrapper,
                mountRuntimeId >= 0 ? mountRuntimeId : clientPlayer.runtimeId());
    }

    static void writeOpenInventoryInteraction(final PacketWrapper wrapper, final long targetRuntimeId) {
        wrapper.write(Types.UNSIGNED_BYTE, (short) InteractPacketPayload_Action.OpenInventory.getValue());
        wrapper.write(BedrockTypes.UNSIGNED_VAR_LONG, targetRuntimeId);
        wrapper.write(BedrockTypes.OPTIONAL_POSITION_3F, null);
    }

    static void queueCompletedDestroyActions(final ClientPlayerEntity clientPlayer,
                                             final BlockPosition position, final Direction direction) {
        clientPlayer.addAuthInputBlockAction(new ClientPlayerEntity.AuthInputBlockAction(PlayerActionType.ContinueDestroyBlock, position, direction.ordinal()));
        clientPlayer.addAuthInputBlockAction(new ClientPlayerEntity.AuthInputBlockAction(PlayerActionType.PredictDestroyBlock, position, direction.ordinal()));
        if (clientPlayer.hasNativeMiningInput()) {
            // Held attack keeps the native gesture across blocks. The add-on reports release or a miss.
            clientPlayer.retainCompletedBlockBreaking(new ClientPlayerEntity.BlockBreakingInfo(position, direction));
        } else {
            clientPlayer.addNextAuthInputBlockAction(new ClientPlayerEntity.AuthInputBlockAction(PlayerActionType.AbortDestroyBlock, position, direction.ordinal()));
        }
    }

    static boolean tryExtinguishFire(final ClientPlayerEntity player, final BlockPosition position,
                                      final ChunkTracker chunks, final BlockStateRewriter blocks) {
        final var state = blocks.blockState(chunks.getBlockState(position));
        if (state == null || !("minecraft:fire".equals(state.namespacedIdentifier()) || "minecraft:soul_fire".equals(state.namespacedIdentifier()))) {
            return false;
        }
        final BlockPosition support = position.getRelative(Direction.DOWN.blockFace());
        if (chunks.getBlockState(support) == chunks.bedrockAirId()) {
            return false;
        }

        // Bedrock extinguishes fire on Start. Predicting a break fires a block-break event instead.
        player.takeInstantBreak();
        player.discardCompletedBlockBreaking();
        player.setBlockBreakingInfo(null);
        player.addAuthInputBlockAction(new ClientPlayerEntity.AuthInputBlockAction(
                PlayerActionType.StartDestroyBlock, support, Direction.UP.ordinal()));
        player.addNextAuthInputBlockAction(new ClientPlayerEntity.AuthInputBlockAction(
                PlayerActionType.AbortDestroyBlock, support, Direction.UP.ordinal()));
        return true;
    }

    static void queueStartDestroyAction(final ClientPlayerEntity clientPlayer,
            final BlockPosition position, final Direction direction, final boolean creative) {
        final var target = new ClientPlayerEntity.BlockBreakingInfo(position, direction, clientPlayer.takeInstantBreak());
        if (!creative && clientPlayer.continueBlockBreaking(target)) {
            return;
        }
        if (!creative && clientPlayer.isClosingCompletedBlockBreak()) {
            // Native serializes the completed gesture's Abort before admitting the next Start.
            clientPlayer.startBlockBreakingAfterClose(target);
            return;
        }
        clientPlayer.setBlockBreakingInfo(creative ? null : target);
        clientPlayer.addAuthInputBlockAction(new ClientPlayerEntity.AuthInputBlockAction(
                PlayerActionType.StartDestroyBlock, position, direction.ordinal()));
        if (creative) {
            // CreativeDestroyBlock is only valid in PlayerActionPacket, not PlayerAuthInputPacket.
            clientPlayer.addAuthInputBlockAction(new ClientPlayerEntity.AuthInputBlockAction(
                    PlayerActionType.PredictDestroyBlock, position, direction.ordinal()));
        }
    }

    static BedrockItem predictedMinedItem(final BedrockItem item,
                                          final boolean damageableWithoutTag) {
        if (item.isEmpty()) {
            return null;
        }
        final int damage;
        if (item.tag() != null && item.tag().get("Damage") instanceof NumberTag currentDamage) {
            damage = currentDamage.asInt();
        } else if (damageableWithoutTag) {
            damage = 0;
        } else {
            return null;
        }
        final BedrockItem predicted = item.copy();
        final CompoundTag tag = predicted.tag() != null ? predicted.tag() : new CompoundTag();
        tag.put("Damage", new IntTag(damage + 1));
        predicted.setTag(tag);
        return predicted;
    }

    private static boolean damageableMiningItem(final BedrockItem item,
                                                final ItemRewriter itemRewriter) {
        final String identifier = itemRewriter.itemIdentifier(item);
        final Set<String> tags = BedrockProtocol.MAPPINGS.getBedrockItemTags()
                .getOrDefault(identifier, Set.of());
        return tags.contains("minecraft:is_tool") || tags.contains("minecraft:is_shears");
    }

    static void completeAuthoritativeBreak(final UserConnection user, final ClientPlayerEntity player,
                                           final BlockPosition position, final Direction direction) {
        queueMineBlockRequest(player, user.get(InventoryTracker.class), user.get(InventoryRequestTracker.class), user.get(ItemRewriter.class));
        queueCompletedDestroyActions(player, position, direction);
    }

    // A rapid re-press can defer Start until the previous Abort was sent. Complete it in the frame that carries Start.
    static void finishInstantBreak(final UserConnection user, final ClientPlayerEntity player) {
        if (player.blockBreakingInfo() == null || !player.blockBreakingInfo().instantBreak() || !player.hasNativeMiningInput()) {
            return;
        }
        final var target = player.blockBreakingInfo();
        player.setBlockBreakingInfo(null);
        user.get(BlockInteractionSoundTracker.class).stopMining(target.position());
        completeAuthoritativeBreak(user, player, target.position(), target.direction());
        final var chunks = user.get(ChunkTracker.class);
        chunks.handleBlockChange(target.position(), 0, chunks.bedrockAirId());
    }

    private static void queueMineBlockRequest(final ClientPlayerEntity player,
                                              final InventoryTracker inventory,
                                              final InventoryRequestTracker requests,
                                              final ItemRewriter itemRewriter) {
        if (player.authInputItemStackRequest() != null || requests.hasPending()
                || requests.hasPendingMineBlockRequest()) {
            return;
        }
        final InventoryContainer hotbar = inventory.getInventoryContainer();
        final BedrockItem held = hotbar.getSelectedHotbarItem();
        final BedrockItem predicted = predictedMinedItem(
                held, damageableMiningItem(held, itemRewriter));
        if (predicted == null || held.netId() == null || held.netId() <= 0) {
            return;
        }
        final int slot = Byte.toUnsignedInt(hotbar.getSelectedHotbarSlot());
        player.setAuthInputItemStackRequest(new ItemStackRequestInfo(
                requests.nextRequestId(),
                List.of(new ItemStackRequestAction.MineBlockAction(
                        slot, predicted.tag().getIntTag("Damage").asInt(), held.netId())),
                List.of(), TextProcessingEventOrigin.unknown));
    }

    private static void queueLegacyDestroyTransaction(final ClientPlayerEntity player,
                                                       final InventoryTracker inventory,
                                                       final ChunkTracker chunks,
                                                       final BlockPosition position,
                                                       final Direction direction,
                                                       final ItemRewriter itemRewriter) {
        final InventoryContainer hotbar = inventory.getInventoryContainer();
        final int slot = Byte.toUnsignedInt(hotbar.getSelectedHotbarSlot());
        final BedrockItem held = hotbar.getSelectedHotbarItem();
        final BedrockItem predicted = predictedMinedItem(
                held, damageableMiningItem(held, itemRewriter));
        final List<InventoryActionData> actions = predicted == null ? List.of()
                : List.of(new InventoryActionData(
                        new InventorySource(InventorySourceType.Container_Inventory,
                                ContainerID.CONTAINER_ID_INVENTORY.getValue(),
                                InventorySourceFlags.No_Flag),
                        slot, held, predicted));
        player.setAuthInputItemInteraction(new BedrockInventoryTransaction(
                0, null, actions, ComplexInventoryTransaction_Type.ItemUseTransaction,
                new InventoryTransactionData.UseItemTransactionData(
                        ItemUseActionType.Destroy, ItemUseTriggerType.Player_Input,
                        position, direction.ordinal(), slot, HandSlot.Mainhand, held,
                        player.position(), Position3f.ZERO, chunks.getBlockState(position),
                        ItemUsePredictedResult.Success, ItemUseClientCooldownState.Off)));
    }

    static void flushFlightItemUses(final PacketWrapper authInput, final ClientPlayerEntity player,
                                    final Type<BedrockInventoryTransaction> transactionType) {
        if (player.pendingFlightItemUses().isEmpty()) {
            return;
        }
        // Establish this frame's glide start and movement before applying item use.
        // Native air-use transactions are separate packets paired with the next input frame.
        // A horse jump exit can already have sent this input before the stop-riding request.
        if (!authInput.isCancelled()) {
            authInput.sendToServer(BedrockProtocol.class);
            authInput.cancel();
        }
        while (!player.pendingFlightItemUses().isEmpty()) {
            final PacketWrapper itemUse = authInput.create(ServerboundBedrockPackets.INVENTORY_TRANSACTION);
            itemUse.write(transactionType, player.pendingFlightItemUses().removeFirst());
            itemUse.sendToServer(BedrockProtocol.class);
        }
    }

    public static void register(final BedrockProtocol protocol) {
        protocol.registerClientbound(ClientboundBedrockPackets.CURRENT_STRUCTURE_FEATURE, null, wrapper -> {
            wrapper.cancel();
            final String identifier = wrapper.read(BedrockTypes.STRING);
            final EntityTracker tracker = wrapper.user().get(EntityTracker.class);
            final ClientPlayerEntity player = tracker == null ? null : tracker.getClientPlayer();
            if (player != null) {
                player.setCurrentStructureFeature(identifier);
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.SET_LAST_HURT_BY, null, wrapper -> {
            wrapper.cancel();
            final int type = wrapper.read(BedrockTypes.VAR_INT);
            final ClientPlayerEntity player = wrapper.user().get(EntityTracker.class).getClientPlayer();
            if (player != null) {
                player.setLastHurtByActorType(type);
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.SET_HEALTH, null, wrapper -> {
            wrapper.cancel();
            final int requested;
            try {
                requested = wrapper.read(BedrockTypes.VAR_INT);
                if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    return;
                }
            } catch (final InformativeException malformed) {
                return;
            }
            final ClientPlayerEntity player = wrapper.user().get(EntityTracker.class).getClientPlayer();
            if (player == null) {
                return;
            }

            // Bedrock applies an integer delta to the current attribute, preserving fractional health.
            final var health = player.attributes().get("minecraft:health");
            final float current = health.computeClampedValue();
            final float updated = current + (requested - (long) Math.ceil(current));
            player.setHealth(health.withValue(updated).computeClampedValue());
            player.sendAttribute("minecraft:health");
            if (player.isDead()) {
                PacketFactory.sendJavaLocalDeath(wrapper.user(), current > 0F);
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.RESPAWN, ClientboundPackets26_4.RESPAWN, wrapper -> {
            final Position3f position = wrapper.read(BedrockTypes.POSITION_3F); // position
            final byte rawState = wrapper.read(Types.BYTE); // state
            final PlayerRespawnState state = PlayerRespawnState.getByValue(rawState);
            if (state == null) {
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown PlayerRespawnState: " + rawState);
                wrapper.cancel();
                return;
            }
            wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG); // entity runtime id

            switch (state) {
                case ReadyToSpawn -> {
                    if (!position.isFinite()) {
                        wrapper.cancel();
                        return;
                    }
                    final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
                    clientPlayer.setShieldBlockingHand(null);
                    clientPlayer.setPosition(position);

                    if (clientPlayer.isInitiallySpawned()) {
                        final GameSessionStorage gameSession = wrapper.user().get(GameSessionStorage.class);
                        final GameRulesStorage gameRulesStorage = wrapper.user().get(GameRulesStorage.class);
                        final ChunkTracker chunkTracker = wrapper.user().get(ChunkTracker.class);
                        final InventoryTracker inventoryTracker = wrapper.user().get(InventoryTracker.class);

                        boolean restoreInventory = gameRulesStorage.getGameRule("keepInventory");
                        if (clientPlayer.isDead() && !restoreInventory) {
                            restoreInventory = inventoryTracker.getInventoryContainer().retainItemsOnDeath();
                            restoreInventory |= inventoryTracker.getOffhandContainer().retainItemsOnDeath();
                            restoreInventory |= inventoryTracker.getArmorContainer().retainItemsOnDeath();
                            inventoryTracker.getHudContainer().clearItems();
                            // TODO: InventoryTransactionPacket(legacyRequestId=0, legacySlots=[], actions=[], transactionType=INVENTORY_MISMATCH, actionType=0, entityRuntimeId=0, blockPosition=null, blockFace=0, hotbarSlot=0, itemInHand=null, playerPosition=null, clickPosition=null, headPosition=null, usingNetIds=false, blockDefinition=null)
                        }
                        clientPlayer.clearEffects();

                        clientPlayer.setHealth(clientPlayer.attributes().get("minecraft:health").maxValue());
                        clientPlayer.acknowledgeRespawn();
                        WorldPackets.writeRespawn(wrapper, chunkTracker.getDimension(), clientPlayer, gameSession.isFlatGenerator());
                        wrapper.send(BedrockProtocol.class);
                        clientPlayer.sendStepHeight();
                        inventoryTracker.getArmorContainer().sendAttributes();
                        clientPlayer.sendAttribute("minecraft:health"); // Ensure health is synced
                        clientPlayer.setAbilities(clientPlayer.abilities()); // Java client always resets abilities on respawn. Resend them
                        PacketFactory.sendJavaGameEvent(wrapper.user(), GameEventType.LEVEL_CHUNKS_LOAD_START, 0F);
                        if (restoreInventory) {
                            // Java resets every slot, even when Bedrock retained individual stacks before ReadyToSpawn.
                            PacketFactory.sendJavaContainerSetContent(wrapper.user(), inventoryTracker.getInventoryContainer());
                        }
                        inventoryTracker.getInventoryContainer().sendSelectedHotbarSlotToClient(); // Java client always resets selected hotbar slot on respawn. Resend it
                    } else {
                        // PlayerSpawn or a new perspective can satisfy this refresh before the next tick.
                        wrapper.user().get(CameraEffectsStorage.class).queueInitialPositionRefresh();
                    }
                    wrapper.cancel();

                    final boolean respawning = clientPlayer.isInitiallySpawned();
                    clientPlayer.sendPlayerPositionPacketToClient(Relative.NONE);
                    if (respawning) {
                        // Java can still end a tick of the dead player before it applies the respawn.
                        clientPlayer.awaitRespawn();
                    }
                }
                case SearchingForSpawn, ClientReadyToSpawn -> wrapper.cancel();
                default -> throw new IllegalStateException("Unhandled PlayerRespawnState: " + state);
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.SHOW_CREDITS, null, wrapper -> {
            wrapper.cancel();
            final long runtimeId = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG); // player runtime id
            final int status = wrapper.read(BedrockTypes.VAR_INT); // credits state
            final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
            if (runtimeId != clientPlayer.runtimeId() || status != CREDITS_START || clientPlayer.showingCredits()) {
                return;
            }
            // Java shows the End credits and reports their end with PERFORM_RESPAWN.
            clientPlayer.setShowingCredits(true);
            PacketFactory.sendJavaGameEvent(wrapper.user(), GameEventType.WIN_GAME, 1F);
        });
        protocol.registerClientbound(ClientboundBedrockPackets.PLAYER_ACTION, null, wrapper -> {
            wrapper.cancel();
            wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG); // entity runtime id
            final int rawAction = wrapper.read(BedrockTypes.VAR_INT); // action
            final PlayerActionType action = PlayerActionType.getByValue(rawAction);
            if (action == null) {
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown PlayerActionType: " + rawAction);
                return;
            }
            wrapper.read(BedrockTypes.BLOCK_POSITION); // block position
            wrapper.read(BedrockTypes.BLOCK_POSITION); // result position
            wrapper.read(BedrockTypes.VAR_INT); // face

            if (action == PlayerActionType.ChangeDimensionAck) {
                final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
                if (clientPlayer.dimensionChangeInfo() != null) {
                    clientPlayer.acknowledgeDimensionChange();
                    clientPlayer.sendPlayerPositionPacketToClient(Relative.NONE);
                    PacketFactory.sendJavaGameEvent(wrapper.user(), GameEventType.LEVEL_CHUNKS_LOAD_START, 0F);
                    clientPlayer.setDimensionChangeInfo(null);
                }
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.CORRECT_PLAYER_MOVE_PREDICTION, ClientboundPackets26_4.PLAYER_POSITION, wrapper -> {
            final byte rawRewindType = wrapper.read(Types.BYTE); // rewind type
            final RewindType rewindType = RewindType.getByValue(rawRewindType);
            if (rewindType == null) {
                wrapper.cancel();
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Unknown RewindType: " + rawRewindType);
                return;
            }
            final Position3f position = wrapper.read(BedrockTypes.POSITION_3F); // position
            final Position3f correctedVelocity = wrapper.read(BedrockTypes.POSITION_3F); // corrected velocity
            final Position2f vehicleRotation = wrapper.read(BedrockTypes.POSITION_2F);
            final Float angularVelocity = wrapper.read(Types.BOOLEAN) ? wrapper.read(BedrockTypes.FLOAT_LE) : null;
            final boolean onGround = wrapper.read(Types.BOOLEAN);
            final long correctionTick = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
            if (!position.isFinite() || !correctedVelocity.isFinite() || !Float.isFinite(vehicleRotation.x()) || !Float.isFinite(vehicleRotation.y())
                    || angularVelocity != null && !Float.isFinite(angularVelocity)
                    || !wrapper.user().get(PlayerPredictionStorage.class).acceptsCorrectionTick(correctionTick)) {
                wrapper.cancel();
                return;
            }
            final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
            final PlayerPredictionStorage predictions = wrapper.user().get(PlayerPredictionStorage.class);
            final boolean replayChannel = wrapper.user().get(ChannelStorage.class).hasChannel(PlayerCorrection.CHANNEL);
            final boolean replay = predictions.inputFrame() >= 0 && replayChannel;
            final MovementCorrectionTiming timing = replay ? new MovementCorrectionTiming(correctionTick, predictions.inputTick(),
                    predictions.inputFrame(), predictions.oldestInputTick(), predictions.clientFrame(correctionTick + 1)) : null;
            switch (rewindType) {
                case Player -> {
                    if (replay) {
                        clientPlayer.writePlayerPositionPacketToClient(wrapper, Relative.ROTATION, true, correctedVelocity, position);
                        final PacketWrapper state = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, wrapper.user());
                        state.write(Types.STRING, PlayerCorrection.CHANNEL);
                        state.write(PlayerCorrection.TYPE, new PlayerCorrection(clientPlayer.javaId(), clientPlayer.javaUuid(),
                                clientPlayer.nativeActorSnapshot().lifetime(), wrapper.get(Types.VAR_INT, 0), -1, timing,
                                position, correctedVelocity, new Position2f(0F, 0F), null, clientPlayer.movementEyeOffset(), 0F, onGround));
                        state.send(BedrockProtocol.class);
                        // Replay is deferred; the next tick-end packet still owns any completed input.
                        break;
                    }
                    if (replayChannel) {
                        // Native applies corrections only through input replay. Without a completed frame for the
                        // latest input the add-on cannot replay, and a direct snap with a Java teleport would clear
                        // its history, so the next correction would fail the same way. Wait for a replayable one.
                        wrapper.cancel();
                        return;
                    }
                    predictions.requestMovementSync();
                    clientPlayer.setPosition(position);
                    clientPlayer.setOnGround(onGround);
                    clientPlayer.writePlayerPositionPacketToClient(wrapper, Relative.ROTATION, true, correctedVelocity);

                }
                case Vehicle -> {
                    final Entity vehicle = predictedVehicle(wrapper.user().get(EntityTracker.class), clientPlayer);
                    if (vehicle == null) {
                        wrapper.cancel();
                        return;
                    }
                    final VehiclePredictionStorage vehiclePredictions = wrapper.user().get(VehiclePredictionStorage.class);
                    if (replay && vehiclePredictions != null && vehiclePredictions.context().vehicle() != null
                            && vehiclePredictions.context().vehicle().javaUuid().equals(vehicle.javaUuid())) {
                        final float yawOffset = vehicle.rotation().y() - vehicle.javaRotation().y();
                        final PlayerCorrection correction = new PlayerCorrection(vehicle.javaId(), vehicle.javaUuid(),
                                vehicle.nativeActorSnapshot().lifetime(), 0, vehiclePredictions.context().epoch(), timing,
                                position, correctedVelocity, vehicleRotation, angularVelocity, vehicle.eyeOffset(), yawOffset, onGround);
                        final PacketWrapper state = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, wrapper.user());
                        state.write(Types.STRING, PlayerCorrection.CHANNEL);
                        state.write(PlayerCorrection.TYPE, correction);
                        state.send(BedrockProtocol.class);
                        wrapper.setPacketType(ClientboundPackets26_4.MOVE_VEHICLE);
                        wrapper.write(Types.DOUBLE, (double) correction.javaPosition().x());
                        wrapper.write(Types.DOUBLE, (double) correction.javaPosition().y());
                        wrapper.write(Types.DOUBLE, (double) correction.javaPosition().z());
                        wrapper.write(Types.FLOAT, correction.javaYaw());
                        wrapper.write(Types.FLOAT, vehicleRotation.x());
                        vehiclePredictions.discardPending();
                        break;
                    }
                    predictions.requestMovementSync();
                    vehicle.setPosition(position);
                    vehicle.setRotation(new Position3f(vehicleRotation.x(), vehicleRotation.y(), vehicleRotation.y()));
                    vehicle.setOnGround(onGround);
                    clientPlayer.vehiclePositionDelta(vehicle);
                    final PacketWrapper motion = PacketWrapper.create(ClientboundPackets26_4.SET_ENTITY_MOTION, wrapper.user());
                    motion.write(Types.VAR_INT, vehicle.javaId());
                    motion.write(Types.LOW_PRECISION_VECTOR, new Vector3d(correctedVelocity.x(), correctedVelocity.y(), correctedVelocity.z()));
                    motion.send(BedrockProtocol.class);
                    wrapper.setPacketType(ClientboundPackets26_4.MOVE_VEHICLE);
                    wrapper.write(Types.DOUBLE, (double) position.x());
                    wrapper.write(Types.DOUBLE, (double) vehicle.javaPosition().y());
                    wrapper.write(Types.DOUBLE, (double) position.z());
                    wrapper.write(Types.FLOAT, vehicle.javaRotation().y()); // yaw
                    wrapper.write(Types.FLOAT, vehicleRotation.x()); // pitch
                }
                default -> throw new IllegalStateException("Unhandled RewindType: " + rewindType);
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.SET_PLAYER_GAME_TYPE, null, wrapper -> {
            wrapper.cancel();
            final GameType gameType = readGameType(wrapper);
            if (gameType == null) {
                return;
            }
            wrapper.user().get(EntityTracker.class).getClientPlayer().setGameType(gameType);
            CLIENT_PLAYER_GAME_MODE_INFO_UPDATE.handle(wrapper);
            CLIENT_PLAYER_GAME_MODE_UPDATE.handle(wrapper);
        });
        protocol.registerClientbound(ClientboundBedrockPackets.SET_DEFAULT_GAME_TYPE, null, new PacketHandlers() {
            @Override
            protected void register() {
                handler(wrapper -> {
                    wrapper.cancel();
                    final GameSessionStorage gameSession = wrapper.user().get(GameSessionStorage.class);
                    final GameType previousDefault = gameSession.getLevelGameType();
                    final GameType nextDefault = readGameType(wrapper);
                    if (nextDefault == null || nextDefault == GameType.Undefined || nextDefault == previousDefault) {
                        return;
                    }
                    gameSession.setLevelGameType(nextDefault);
                    final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
                    final var updates = wrapper.user().get(PlayerListStorage.class).getGameModeUpdates(previousDefault, nextDefault);
                    updates.remove(clientPlayer.javaUuid());
                    if (!updates.isEmpty()) {
                        final PacketWrapper playerInfoUpdate = PacketWrapper.create(ClientboundPackets26_4.PLAYER_INFO_UPDATE, wrapper.user());
                        playerInfoUpdate.write(Types.PROFILE_ACTIONS_ENUM1_21_4, BitSets.create(8, PlayerInfoUpdateAction.UPDATE_GAME_MODE)); // actions
                        playerInfoUpdate.write(Types.VAR_INT, updates.size()); // length
                        updates.forEach((uuid, mode) -> {
                            playerInfoUpdate.write(Types.UUID, uuid);
                            playerInfoUpdate.write(Types.VAR_INT, mode.ordinal());
                        });
                        playerInfoUpdate.send(BedrockProtocol.class);
                    }
                    if (clientPlayer.javaGameMode() != GameTypeRewriter.getEffectiveGameMode(clientPlayer.gameType(), nextDefault)) {
                        clientPlayer.updateJavaGameMode();
                        CLIENT_PLAYER_GAME_MODE_INFO_UPDATE.handle(wrapper);
                        CLIENT_PLAYER_GAME_MODE_UPDATE.handle(wrapper);
                    }
                });
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.UPDATE_PLAYER_GAME_TYPE, ClientboundPackets26_4.PLAYER_INFO_UPDATE, wrapper -> {
            final GameSessionStorage gameSession = wrapper.user().get(GameSessionStorage.class);
            final EntityTracker tracker = wrapper.user().get(EntityTracker.class);
            final PlayerListStorage playerList = wrapper.user().get(PlayerListStorage.class);

            final GameType gameType;
            final long entityUniqueId;
            final long tick;
            try {
                gameType = GameType.getByValue(wrapper.read(BedrockTypes.VAR_INT));
                entityUniqueId = wrapper.read(BedrockTypes.VAR_LONG);
                tick = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
                if (gameType == null || wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    wrapper.cancel();
                    return;
                }
            } catch (final InformativeException malformed) {
                wrapper.cancel();
                return;
            }
            final Pair<UUID, String> playerListEntry = playerList.getPlayer(entityUniqueId);
            if (playerListEntry == null || !(tracker.getEntityByUid(entityUniqueId) instanceof PlayerEntity player)
                    || !player.javaUuid().equals(playerListEntry.key())) {
                wrapper.cancel();
                return;
            }

            final ClientPlayerEntity clientPlayer = tracker.getClientPlayer();
            final boolean localPlayer = player == clientPlayer;
            if (localPlayer) {
                clientPlayer.setGameType(gameType);
            } else {
                playerList.setGameType(player.javaUuid(), entityUniqueId, gameType);
            }

            wrapper.write(Types.PROFILE_ACTIONS_ENUM1_21_4, BitSets.create(8, PlayerInfoUpdateAction.UPDATE_GAME_MODE)); // actions
            wrapper.write(Types.VAR_INT, 1); // length
            wrapper.write(Types.UUID, player.javaUuid()); // uuid
            wrapper.write(Types.VAR_INT, localPlayer ? clientPlayer.javaGameMode().ordinal()
                : GameTypeRewriter.getEffectiveGameMode(gameType, gameSession.getLevelGameType()).ordinal()); // game mode

            if (localPlayer) {
                sendGameModeUpdate(wrapper, tick);
            }
        });
        protocol.registerClientbound(ClientboundBedrockPackets.UPDATE_ADVENTURE_SETTINGS, null, wrapper -> {
            wrapper.cancel();
            final byte[] flags = wrapper.read(Types.REMAINING_BYTES);
            if (flags.length != 5) {
                return;
            }
            wrapper.user().get(GameSessionStorage.class).setAdventureSettings(new GameSessionStorage.AdventureSettings(
                    flags[0] != 0, flags[1] != 0, flags[2] != 0, flags[3] != 0, flags[4] != 0));
        });
        protocol.registerClientbound(ClientboundBedrockPackets.OPEN_SIGN, ClientboundPackets26_4.OPEN_SIGN_EDITOR, new PacketHandlers() {
            @Override
            protected void register() {
                map(BedrockTypes.BLOCK_POSITION, Types.BLOCK_POSITION1_14); // position
                map(Types.BOOLEAN, Types.VAR_INT, b -> b ? 1 : 0); // sign text slot
                handler(wrapper -> {
                    if (!SignBlockEntityRewriter.prepareEditor(wrapper.user(), wrapper.get(Types.BLOCK_POSITION1_14, 0))) {
                        wrapper.cancel();
                    }
                });
            }
        });

        protocol.registerServerbound(ServerboundPackets26_3.PLAYER_LOADED, null, wrapper -> {
            wrapper.cancel();
            final ClientPlayerEntity player = wrapper.user().get(EntityTracker.class).getClientPlayer();
            if (player.isLoadingDimension() && player.dimensionChangeInfo() == null) {
                final InventoryTracker inventory = wrapper.user().get(InventoryTracker.class);
                if (inventory.getCurrentForm() != null) {
                    inventory.closeCurrentForm();
                }
            }
            player.finishDimensionLoad();
        });
        protocol.registerServerbound(ServerboundPackets26_3.CLIENT_COMMAND, ServerboundBedrockPackets.RESPAWN, wrapper -> {
            final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
            final ClientCommandAction action = ClientCommandAction.values()[wrapper.read(Types.VAR_INT)]; // action

            switch (action) {
                case PERFORM_RESPAWN -> {
                    if (clientPlayer.showingCredits()) {
                        // Native 1.26.60.5 ends the credits with ShowCredits; the server then changes dimension.
                        clientPlayer.setShowingCredits(false);
                        wrapper.setPacketType(ServerboundBedrockPackets.SHOW_CREDITS);
                        wrapper.write(BedrockTypes.UNSIGNED_VAR_LONG, clientPlayer.runtimeId()); // player runtime id
                        wrapper.write(BedrockTypes.VAR_INT, CREDITS_END); // credits state
                        return;
                    }
                    if (clientPlayer.isInitiallySpawned() && Boolean.TRUE.equals(wrapper.user().get(GameRulesStorage.class).getGameRule("doImmediateRespawn"))) {
                        wrapper.cancel();
                        if (clientPlayer.isDead()) {
                            clientPlayer.requestAutomaticRespawn();
                        }
                        return;
                    }
                    clientPlayer.writeRespawnRequest(wrapper);
                }
                case REQUEST_STATS -> wrapper.cancel();
                case REQUEST_GAMERULE_VALUES -> {
                    wrapper.cancel();
                    PlayPackets.sendJavaGameRuleValues(wrapper.user());
                }
                default -> throw new IllegalStateException("Unhandled ClientCommandAction: " + action);
            }
        });
        protocol.registerServerbound(ServerboundPackets26_3.PLAYER_COMMAND, null, wrapper -> {
            wrapper.cancel();
            final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
            wrapper.read(Types.VAR_INT); // entity id
            final PlayerCommandAction action = PlayerCommandAction.values()[wrapper.read(Types.VAR_INT)]; // action
            wrapper.read(Types.VAR_INT); // data

            switch (action) {
                case STOP_SLEEPING -> {
                    if (clientPlayer.requestWake()) {
                        final PacketWrapper wake = wrapper.create(ClientboundPackets26_4.ANIMATE);
                        wake.write(Types.VAR_INT, clientPlayer.javaId());
                        wake.write(Types.UNSIGNED_BYTE, (short) AnimateAction.WAKE_UP.ordinal());
                        wake.send(BedrockProtocol.class);
                    }
                }
                case START_SPRINTING, STOP_SPRINTING -> {
                    // Sprint edges are the net change at the next sent input (see ClientPlayerEntity#takeSprintTransition).
                    // Java stops sprinting on the death screen and can restart from the kept actor data on respawn.
                    final boolean sprinting = action == PlayerCommandAction.START_SPRINTING;
                    if (clientPlayer.isSprinting() != sprinting) {
                        clientPlayer.setSprinting(sprinting);
                    }
                }
                case START_FALL_FLYING -> {
                    clientPlayer.setGliding(true);
                    clientPlayer.addAuthInputData(PlayerAuthInputData.StartGliding);
                }
                case START_RIDING_JUMP, STOP_RIDING_JUMP -> {
                    // Native riding jumps send only the held jump input flags, which PLAYER_INPUT already carries.
                }
                case OPEN_INVENTORY -> {
                    final PacketWrapper interact = PacketWrapper.create(ServerboundBedrockPackets.INTERACT, wrapper.user());
                    writeOpenInventoryInteraction(interact, clientPlayer);
                    interact.sendToServer(BedrockProtocol.class);
                }
                default -> throw new IllegalStateException("Unhandled PlayerCommandAction: " + action);
            }
        });
        protocol.registerServerbound(ServerboundPackets26_3.PLAYER_ACTION, null, wrapper -> {
            wrapper.cancel();
            final GameSessionStorage gameSession = wrapper.user().get(GameSessionStorage.class);
            final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
            final ChunkTracker chunkTracker = wrapper.user().get(ChunkTracker.class);
            final PlayerActionAction action = PlayerActionAction.values()[wrapper.read(Types.VAR_INT)]; // action
            if (InteractionPackets.handlePlayerAction(wrapper, action)) {
                return;
            }
            final BlockPosition position = wrapper.read(Types.BLOCK_POSITION1_14); // block position
            final Direction direction = Direction.values()[wrapper.read(Types.UNSIGNED_BYTE)]; // face
            final int sequence = wrapper.read(Types.VAR_INT); // sequence number

            final boolean isMining = action == PlayerActionAction.START_DESTROY_BLOCK || action == PlayerActionAction.ABORT_DESTROY_BLOCK || action == PlayerActionAction.STOP_DESTROY_BLOCK || action == PlayerActionAction.CHANGE_DESTROY_DIRECTION;
            if (isMining && !mayMine(wrapper.user(), clientPlayer, position)) {
                clientPlayer.takeInstantBreak();
                clientPlayer.cancelNextSwingPacket();
                PacketFactory.sendJavaBlockUpdate(wrapper.user(), position, chunkTracker.getJavaBlockState(position));
                PacketFactory.sendJavaBlockChangedAck(wrapper.user(), sequence);
                return;
            }

            // Bucket aim can select a fluid source. Swing once without starting a break or reporting a miss.
            if (isMining && clientPlayer.blockBreakingInfo() == null) {
                final BlockState target = wrapper.user().get(BlockStateRewriter.class).blockState(chunkTracker.getBlockState(position));
                if (InteractionPackets.isBucketSource(target)) {
                    if (action == PlayerActionAction.START_DESTROY_BLOCK) {
                        sendMiningSwing(clientPlayer);
                        clientPlayer.cancelNextSwingPacket();
                    }
                    clientPlayer.takeInstantBreak();
                    PacketFactory.sendJavaBlockUpdate(wrapper.user(), position, chunkTracker.getJavaBlockState(position));
                    PacketFactory.sendJavaBlockChangedAck(wrapper.user(), sequence);
                    return;
                }
            }

            switch (action) {
                case START_DESTROY_BLOCK -> {
                    sendMiningSwing(clientPlayer);
                    clientPlayer.cancelNextSwingPacket();
                    if (tryExtinguishFire(clientPlayer, position, chunkTracker, wrapper.user().get(BlockStateRewriter.class))) {
                        PacketFactory.sendJavaBlockUpdate(wrapper.user(), position, chunkTracker.getJavaBlockState(position));
                        break;
                    }
                    wrapper.user().get(BlockInteractionSoundTracker.class).startMining(position);
                    final boolean creative = clientPlayer.javaGameMode() == GameMode.CREATIVE;
                    queueStartDestroyAction(clientPlayer, position, direction, creative);
                    if (!creative && clientPlayer.blockBreakingInfo() != null && clientPlayer.blockBreakingInfo().instantBreak()) {
                        finishInstantBreak(wrapper.user(), clientPlayer);
                        PacketFactory.sendJavaBlockUpdate(wrapper.user(), position, ProtocolConstants.JAVA_AIR_ID);
                    }
                    if (creative) {
                        clientPlayer.sendPlayerActionPacketToServer(
                                PlayerActionType.CreativeDestroyBlock, position, direction.ordinal());
                        chunkTracker.handleBlockChange(position, 0, chunkTracker.bedrockAirId());
                        PacketFactory.sendJavaBlockUpdate(wrapper.user(), position, ProtocolConstants.JAVA_AIR_ID);
                    }
                }
                case CHANGE_DESTROY_DIRECTION -> updateDestroyDirection(clientPlayer, position, direction, gameSession.isBlockBreakingServerAuthoritative());
                case ABORT_DESTROY_BLOCK -> {
                    clientPlayer.discardCompletedBlockBreaking();
                    wrapper.user().get(BlockInteractionSoundTracker.class).stopMining(position);
                    clientPlayer.abortBlockBreaking(position, direction.ordinal());
                }
                case STOP_DESTROY_BLOCK -> {
                    wrapper.user().get(BlockInteractionSoundTracker.class).stopMining(position);
                    clientPlayer.cancelNextSwingPacket();
                    clientPlayer.setBlockBreakingInfo(null);

                    if (clientPlayer.javaGameMode() == GameMode.CREATIVE) {
                        break;
                    }

                    if (!gameSession.isBlockBreakingServerAuthoritative()) {
                        queueLegacyDestroyTransaction(clientPlayer,
                                wrapper.user().get(InventoryTracker.class), chunkTracker,
                                position, direction,
                                wrapper.user().get(ItemRewriter.class));
                        clientPlayer.addAuthInputBlockAction(new ClientPlayerEntity.AuthInputBlockAction(PlayerActionType.StopDestroyBlock));
                        clientPlayer.addAuthInputBlockAction(new ClientPlayerEntity.AuthInputBlockAction(PlayerActionType.CrackBlock, position, direction.ordinal()));
                        clientPlayer.addAuthInputBlockAction(new ClientPlayerEntity.AuthInputBlockAction(PlayerActionType.AbortDestroyBlock, position, direction.ordinal()));
                    } else {
                        completeAuthoritativeBreak(wrapper.user(), clientPlayer, position, direction);
                    }

                    chunkTracker.handleBlockChange(position, 0, chunkTracker.bedrockAirId());
                    PacketFactory.sendJavaBlockUpdate(wrapper.user(), position, ProtocolConstants.JAVA_AIR_ID);
                }
                case SWAP_ITEM_WITH_OFFHAND -> swapOffhand(wrapper);
                case STAB -> {
                    final InventoryContainer inventory = wrapper.user().get(InventoryTracker.class).getInventoryContainer();
                    final PacketWrapper jab = PacketWrapper.create(ServerboundBedrockPackets.INVENTORY_TRANSACTION, wrapper.user());
                    writeSpearJabTransaction(jab, wrapper.user().get(ItemRewriter.class).newItemType(),
                            Byte.toUnsignedInt(inventory.getSelectedHotbarSlot()),
                            inventory.getSelectedHotbarItem(), clientPlayer.position(), clientPlayer.rotation());
                    jab.sendToServer(BedrockProtocol.class);
                    clientPlayer.sendSwingPacketToServer();
                    clientPlayer.cancelNextSwingPacket();
                }
                default -> throw new IllegalStateException("Unhandled PlayerActionAction: " + action);
            }

            if (sequence > 0) {
                PacketFactory.sendJavaBlockChangedAck(wrapper.user(), sequence);
            }
        });
        protocol.registerServerbound(ServerboundPackets26_3.ATTACK, ServerboundBedrockPackets.INVENTORY_TRANSACTION, wrapper -> {
            final EntityTracker entityTracker = wrapper.user().get(EntityTracker.class);
            final int entityId = wrapper.read(Types.VAR_INT); // entity id
            final EntityTracker.ItemFrame frame = entityTracker.getItemFrameByJid(entityId);
            if (frame != null) {
                wrapper.cancel();
                final ClientPlayerEntity player = entityTracker.getClientPlayer();
                if (mayMine(wrapper.user(), player, frame.position())) {
                    player.attackFrame(entityId, frame);
                }
                return;
            }
            final Entity entity = entityTracker.getAttackTarget(entityId);
            if (entity == null) {
                wrapper.cancel();
                return;
            }

            wrapper.cancel();
            sendActorAttack(wrapper.user(), entity, Position3f.ZERO);
        });
        protocol.registerServerbound(ServerboundPackets26_3.INTERACT, ServerboundBedrockPackets.INVENTORY_TRANSACTION, wrapper -> {
            final EntityTracker entityTracker = wrapper.user().get(EntityTracker.class);
            final InventoryContainer inventoryContainer = wrapper.user().get(InventoryTracker.class).getInventoryContainer();
            final int entityId = wrapper.read(Types.VAR_INT); // entity id
            final EntityTracker.ItemFrame itemFrame = entityTracker.getItemFrameByJid(entityId);
            if (itemFrame != null) {
                wrapper.cancel();
                final InteractionHand hand = InteractionHand.values()[wrapper.read(Types.VAR_INT)];
                final Vector3d location = wrapper.read(Types.LOW_PRECISION_VECTOR);
                wrapper.read(Types.BOOLEAN); // using secondary action
                if (hand == InteractionHand.MAIN_HAND) {
                    InteractionPackets.sendUseItemOnBlock(
                            wrapper.user(), itemFrame.position(), itemFrame.facing(),
                            new Position3f((float) location.x() + 0.5F, (float) location.y() + 0.5F, (float) location.z() + 0.5F),
                            false, -1
                    );
                } else {
                    PacketFactory.sendJavaContainerSetContent(wrapper.user(), inventoryContainer);
                }
                return;
            }
            final Entity entity = entityTracker.getEntityByJid(entityId);
            if (entity == null) {
                wrapper.cancel();
                return;
            }
            final InteractionHand hand = InteractionHand.values()[wrapper.read(Types.VAR_INT)]; // hand
            if (hand != InteractionHand.MAIN_HAND) {
                wrapper.cancel();
                return;
            }

            wrapper.write(BedrockTypes.VAR_INT, 0); // legacy request id
            wrapper.write(Types.BOOLEAN, false); // has legacy data
            wrapper.write(BedrockTypes.UNSIGNED_VAR_INT, ComplexInventoryTransaction_Type.ItemUseOnEntityTransaction.getValue()); // transaction type
            wrapper.write(BedrockTypes.UNSIGNED_VAR_INT, 0); // actions count
            wrapper.write(BedrockTypes.UNSIGNED_VAR_LONG, entity.runtimeId()); // entity runtime id
            wrapper.write(BedrockTypes.VAR_INT, ItemUseOnActorActionType.Interact.getValue()); // action type
            wrapper.write(BedrockTypes.VAR_INT, (int) inventoryContainer.getSelectedHotbarSlot()); // hotbar slot
            wrapper.write(Types.BYTE, (byte) HandSlot.Mainhand.getValue()); // hand slot
            wrapper.write(wrapper.user().get(ItemRewriter.class).newItemType(), inventoryContainer.getSelectedHotbarItem()); // held item
            wrapper.write(BedrockTypes.POSITION_3F, entityTracker.getClientPlayer().position()); // player position
            final Vector3d location = wrapper.read(Types.LOW_PRECISION_VECTOR); // location
            wrapper.write(BedrockTypes.POSITION_3F, entityTracker.interactionClickPosition(entityId, location)); // click position
            wrapper.read(Types.BOOLEAN); // using secondary action
        });
        protocol.registerServerbound(ServerboundPackets26_3.MOVE_PLAYER_STATUS_ONLY, null, wrapper -> {
            wrapper.cancel();
            final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
            clientPlayer.updatePlayerPosition(wrapper.read(Types.UNSIGNED_BYTE));
        });
        protocol.registerServerbound(ServerboundPackets26_3.MOVE_PLAYER_POS, null, wrapper -> {
            wrapper.cancel();
            final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
            clientPlayer.updatePlayerPosition(wrapper.read(Types.DOUBLE), wrapper.read(Types.DOUBLE), wrapper.read(Types.DOUBLE), wrapper.read(Types.UNSIGNED_BYTE));
        });
        protocol.registerServerbound(ServerboundPackets26_3.MOVE_PLAYER_POS_ROT, null, wrapper -> {
            wrapper.cancel();
            final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
            clientPlayer.updatePlayerPosition(wrapper.read(Types.DOUBLE), wrapper.read(Types.DOUBLE), wrapper.read(Types.DOUBLE), MathUtil.wrapDegrees(wrapper.read(Types.FLOAT)), wrapper.read(Types.FLOAT), wrapper.read(Types.UNSIGNED_BYTE));
        });
        protocol.registerServerbound(ServerboundPackets26_3.MOVE_PLAYER_ROT, null, wrapper -> {
            wrapper.cancel();
            final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
            clientPlayer.updatePlayerPosition(MathUtil.wrapDegrees(wrapper.read(Types.FLOAT)), wrapper.read(Types.FLOAT), wrapper.read(Types.UNSIGNED_BYTE));
        });
        protocol.registerServerbound(ServerboundPackets26_3.MOVE_VEHICLE, null, wrapper -> {
            wrapper.cancel();
            final Position3f position = new Position3f(
                    wrapper.read(Types.DOUBLE).floatValue(),
                    wrapper.read(Types.DOUBLE).floatValue(),
                    wrapper.read(Types.DOUBLE).floatValue());
            final float yaw = MathUtil.wrapDegrees(wrapper.read(Types.FLOAT));
            final float pitch = wrapper.read(Types.FLOAT);
            final boolean onGround = wrapper.read(Types.BOOLEAN);
            final Entity vehicle = predictedVehicle(wrapper.user().get(EntityTracker.class),
                    wrapper.user().get(EntityTracker.class).getClientPlayer());
            if (vehicle != null) {
                vehicle.setPredictedJavaPosition(position);
                vehicle.setJavaRotation(new Position3f(pitch, yaw, yaw));
                vehicle.setOnGround(onGround);
            }
        });
        // Bedrock paddle flags follow the turn input (see ClientPlayerEntity#addPaddlingInput), not Java's paddle state.
        protocol.cancelServerbound(ServerboundPackets26_3.PADDLE_BOAT);
        protocol.registerServerbound(ServerboundPackets26_3.ACCEPT_TELEPORTATION, null, wrapper -> {
            wrapper.cancel();
            final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
            clientPlayer.confirmTeleport(wrapper.read(Types.VAR_INT)); // teleport id
        });
        protocol.registerServerbound(ServerboundPackets26_3.PLAYER_INPUT, null, wrapper -> {
            wrapper.cancel();
            final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
            final byte flags = wrapper.read(Types.BYTE); // input flags
            final PlayerInputStorage storage = wrapper.user().get(PlayerInputStorage.class);
            storage.recordStandardInput(new PlayerInput(flags & 127));
            clientPlayer.setInputFlags(storage.standardInputFlags());
        });
        protocol.registerServerbound(ServerboundPackets26_3.CLIENT_TICK_END, ServerboundBedrockPackets.PLAYER_AUTH_INPUT, wrapper -> {
            final EntityTracker entityTracker = wrapper.user().get(EntityTracker.class);
            final ClientPlayerEntity clientPlayer = entityTracker.getClientPlayer();
            final Entity refresh = clientPlayer.takeHoverRefresh();
            if (refresh != null && entityTracker.getEntityByRid(refresh.runtimeId()) == refresh) {
                sendInteractUpdate(wrapper.user(), clientPlayer);
            }
            clientPlayer.tickDimensionScreen();
            final PlayerPredictionStorage predictionStorage = wrapper.user().get(PlayerPredictionStorage.class);
            final Position3f prevPosition = clientPlayer.prevPosition();
            final boolean prevOnGround = clientPlayer.prevOnGround();
            final Set<InputFlag> prevInputFlags = clientPlayer.prevInputFlags();
            final PlayerInputStorage playerInput = wrapper.user().get(PlayerInputStorage.class);
            final boolean dismountSneak = clientPlayer.dismountOnSneakPress(playerInput.rawInput().sneaking());
            final Entity mountedVehicle = predictedVehicle(entityTracker, clientPlayer);
            // A rider that asked to leave reports its exit spot on foot, as native does, until the server unlinks it.
            final boolean leavingVehicle = clientPlayer.isLeavingVehicle();
            final Entity vehicle = leavingVehicle ? null : mountedVehicle;
            final VehiclePredictionStorage vehicleStorage = wrapper.user().get(VehiclePredictionStorage.class);
            final CompletedPredictions predictions = completedPredictions(predictionStorage, vehicleStorage, mountedVehicle, clientPlayer.javaPosition());
            final PlayerPrediction prediction = predictions.player();
            final VehiclePrediction vehiclePrediction = leavingVehicle ? null : predictions.vehicle();
            if (vehiclePrediction != null) {
                vehicle.setPredictedJavaPosition(vehiclePrediction.position());
            }
            // A rider of a vehicle that the server moves reports its seat, still and touching the seat, as native does.
            final Position3f seatEye = leavingVehicle || mountedVehicle != null ? null : clientPlayer.tickRiderSeatEye();
            final boolean completedPrediction = prediction != null && mountedVehicle == null && seatEye == null
                    && clientPlayer.isInitiallySpawned() && !clientPlayer.isDead() && clientPlayer.dimensionChangeInfo() == null
                    && clientPlayer.updatePredictionPosition(prediction.position());
            clientPlayer.flushSleepStart();
            clientPlayer.tick();
            // The input cadence follows Java's tick rate, but input continues while the level is frozen.
            if (!wrapper.user().get(SimulationTimer.class).isFrozen()) {
                entityTracker.tick();
                if (clientPlayer.isInitiallySpawned()) {
                    WorldEffectPackets.tickLabTables(wrapper.user());
                    animateBorderBlocks(wrapper.user(), clientPlayer);
                }
            }
            final Runnable restart = clientPlayer.foodUseFeed().takeQueuedRestart();
            if (restart != null) {
                restart.run();
            }
            final Integer feed = clientPlayer.foodUseFeed().tick();
            if (feed != null) {
                final PacketWrapper actorEvent = PacketWrapper.create(ServerboundBedrockPackets.ENTITY_EVENT, wrapper.user());
                writeFeedEvent(actorEvent, clientPlayer.runtimeId(), feed);
                actorEvent.sendToServer(BedrockProtocol.class);
            }

            if (completedPrediction ? prediction.groundJump() : prevOnGround && clientPlayer.inputFlags().contains(InputFlag.JUMP)) {
                clientPlayer.addAuthInputData(PlayerAuthInputData.StartJumping);
            }

            stopGliding(clientPlayer, completedPrediction, completedPrediction && prediction.stopGliding());

            if (!clientPlayer.isInitiallySpawned() || clientPlayer.isDead() || clientPlayer.isAwaitingRespawn()) {
                if ((clientPlayer.isDead() || clientPlayer.isAwaitingRespawn()) && prediction != null) {
                    // The client keeps evaluating the dead body's posture. Its edges wait for the respawn input.
                    predictionStorage.deferPostureTransitions(prediction);
                }
                clientPlayer.discardUnsentAuthInput();
                if (clientPlayer.isInitiallySpawned()) {
                    // The death screen releases held buttons. Native reports that release in the first input after respawn.
                    wrapper.user().get(PlayerInputStorage.class).deferButtonEvents();
                } else {
                    wrapper.user().get(PlayerInputStorage.class).takeButtonEvents();
                }
                // Held sneak is state, not a one-shot transition. Java releases it when the death screen opens.
                clientPlayer.setSneaking(clientPlayer.inputFlags().contains(InputFlag.SHIFT));
                clientPlayer.setShieldBlockingHand(null);
                clientPlayer.setAuthInputItemInteraction(null);
                clientPlayer.setAuthInputItemStackRequest(null);
                clientPlayer.pendingFlightItemUses().clear();
                wrapper.cancel();
                return;
            }

            final Set<PlayerAuthInputData> buttonEvents = playerInput.takeButtonEvents();
            // A blocked exit still consumes the rider's Shift input.
            if (dismountSneak || clientPlayer.mountEntityRuntimeId() != -1) {
                buttonEvents.removeAll(DISMOUNT_SNEAK_EVENTS);
            }
            clientPlayer.authInputData().addAll(buttonEvents);
            final PlayerAuthInputData sprintTransition = clientPlayer.takeSprintTransition();
            if (sprintTransition != null) {
                clientPlayer.addAuthInputData(sprintTransition);
            }
            clientPlayer.addAuthInputData(PlayerAuthInputData.BlockBreakingDelayEnabled);
            if (completedPrediction ? prediction.verticalCollision() : seatEye != null || clientPlayer.isOnGround()) {
                clientPlayer.addAuthInputData(PlayerAuthInputData.VerticalCollision);
            }
            if (completedPrediction ? prediction.horizontalCollision() : clientPlayer.horizontalCollision()) {
                clientPlayer.addAuthInputData(PlayerAuthInputData.HorizontalCollision);
            }
            if (clientPlayer.inputFlags().contains(InputFlag.FORWARD)) {
                clientPlayer.addAuthInputData(PlayerAuthInputData.Up);
            }
            if (clientPlayer.inputFlags().contains(InputFlag.BACKWARD)) {
                clientPlayer.addAuthInputData(PlayerAuthInputData.Down);
            }
            if (clientPlayer.inputFlags().contains(InputFlag.LEFT)) {
                clientPlayer.addAuthInputData(PlayerAuthInputData.Left);
            }
            if (clientPlayer.inputFlags().contains(InputFlag.RIGHT)) {
                clientPlayer.addAuthInputData(PlayerAuthInputData.Right);
            }
            if (clientPlayer.inputFlags().contains(InputFlag.JUMP)) {
                clientPlayer.addAuthInputData(PlayerAuthInputData.JumpDown, PlayerAuthInputData.Jumping, PlayerAuthInputData.WantUp);
            }
            if (clientPlayer.inputFlags().contains(InputFlag.SPRINT)) {
                clientPlayer.addAuthInputData(PlayerAuthInputData.SprintDown, PlayerAuthInputData.Sprinting);
            }
            if (clientPlayer.inputFlags().contains(InputFlag.SHIFT) && !prevInputFlags.contains(InputFlag.SHIFT) && !dismountSneak) {
                clientPlayer.setSneaking(true);
            }
            if (prevInputFlags.contains(InputFlag.SHIFT) && !clientPlayer.inputFlags().contains(InputFlag.SHIFT)) {
                clientPlayer.setSneaking(false);
            }

            if (clientPlayer.isShieldBlocking()) {
                final InventoryTracker inventoryTracker = wrapper.user().get(InventoryTracker.class);
                final BedrockItem usedItem = clientPlayer.shieldBlockingHand() == InteractionHand.OFF_HAND
                        ? inventoryTracker.getOffhandContainer().getItem(0)
                        : inventoryTracker.getInventoryContainer().getSelectedHotbarItem();
                if (usedItem.identifier() != wrapper.user().get(ItemRewriter.class).getItems().getOrDefault("minecraft:shield", -1)) {
                    clientPlayer.setShieldBlockingHand(null);
                }
            }
            // Native MoveInput uses held sneak and the previous posture before SneakTriggerIntent.
            final boolean slowMovement = completedPrediction
                    ? predictionStorage.posture().slowsMovementInput(
                            clientPlayer.isSneaking() || clientPlayer.isShieldBlocking() || clientPlayer.isBedrockSneaking(),
                            clientPlayer.abilities().getBooleanValue(AbilitiesIndex.Flying), prediction.inWater())
                    : clientPlayer.isSneaking() || clientPlayer.isShieldBlocking();
            final PlayerPosture inputPosture = completedPrediction ? predictionStorage.posture()
                    : new PlayerPosture(false, clientPlayer.entityFlags().contains(ActorFlags.CRAWLING), clientPlayer.isBedrockSneaking());
            final float sneakingScale = predictionStorage.sneakingInput().advance(inputPosture,
                    wrapper.user().get(InventoryTracker.class).getArmorContainer()
                            .getItem(SharedTypes_Legacy_ArmorSlot.Legs.getValue()).enchantmentLevel(Enchant_Type.SwiftSneak));
            final float inputScale = slowMovement ? sneakingScale : 1F;
            final float itemUseScale = completedPrediction ? prediction.itemUseScale()
                    : vehicle == null && clientPlayer.entityFlags().contains(ActorFlags.USINGITEM)
                    ? wrapper.user().get(ItemRewriter.class).useModifiers(wrapper.user().get(InventoryTracker.class)
                            .getInventoryContainer().getSelectedHotbarItem()).movementScale() : 1F;
            clientPlayer.updateBedrockSneakingInput(completedPrediction ? prediction.posture().sneaking() : clientPlayer.isSneaking());

            final Position3f inputPosition;
            final Position3f positionDelta;
            if (vehicle != null) {
                clientPlayer.addPredictedVehicleInput(vehicle);
                if (vehiclePrediction != null && vehiclePrediction.verticalCollision()) {
                    // Native reports a grounded vehicle's vertical collision; without it BDS rejects some horse dismounts.
                    clientPlayer.addAuthInputData(PlayerAuthInputData.VerticalCollision);
                }
                clientPlayer.addPaddlingInput();
                inputPosition = vehicle.position();
                positionDelta = clientPlayer.vehiclePositionDelta(vehicle);
            } else if (seatEye != null) {
                clientPlayer.resetPredictedVehicle();
                clientPlayer.setPosition(seatEye);
                inputPosition = seatEye;
                positionDelta = Position3f.ZERO;
            } else {
                clientPlayer.resetPredictedVehicle();
                inputPosition = clientPlayer.takeDismountInputPosition();
                // Only entry retains the floor contact. Sleeping does not collide again each tick.
                if (clientPlayer.hasSleepingInput() && inputPosition.equals(prevPosition)) {
                    clientPlayer.authInputData().remove(PlayerAuthInputData.VerticalCollision);
                }
                positionDelta = clientPlayer.playerInputDelta(prevPosition);
            }
            if (completedPrediction) {
                clientPlayer.authInputData().addAll(predictionStorage.postureTransitions(prediction));
            }
            final Position3f velocity;
            if (vehiclePrediction != null) {
                velocity = vehicle != null && vehicle.javaType().isOrHasParent(EntityTypes26_4.ABSTRACT_BOAT)
                        ? groundedBoatMotion(vehiclePrediction) : vehiclePrediction.motion();
            } else if (vehicle == null && clientPlayer.hasSleepingInput()) {
                velocity = Position3f.ZERO;
            } else if (completedPrediction) {
                velocity = prediction.motion();
            } else if (vehicle != null || seatEye != null || clientPlayer.isGliding() || !clientPlayer.isInitiallySpawned() || clientPlayer.dimensionChangeInfo() != null || clientPlayer.abilities().getBooleanValue(AbilitiesIndex.Flying)) {
                velocity = positionDelta;
            } else {
                float dx = positionDelta.x() * 0.98F;
                float dy = positionDelta.y();
                float dz = positionDelta.z() * 0.98F;
                final float friction = clientPlayer.isOnGround() ? ProtocolConstants.BLOCK_FRICTION : 1F;
                dx *= friction;
                dz *= friction;

                if (clientPlayer.effects().containsKey("minecraft:levitation")) {
                    dy += (0.05F * (clientPlayer.effects().get("minecraft:levitation").amplifier() + 1)) * 0.2F;
                } else {
                    dy -= ProtocolConstants.PLAYER_GRAVITY;
                }
                // Slow falling does not change the velocity when standing still

                velocity = new Position3f(dx * 0.91F, dy * 0.98F, dz * 0.91F);
            }

            final CameraRotationProvider camera = Via.getManager().getProviders().get(CameraRotationProvider.class);
            final Position2f view = camera.cameraRotation(wrapper.user(), clientPlayer.rotation());
            final CameraEffectsStorage effects = wrapper.user().get(CameraEffectsStorage.class);
            final Integer scheme = vehicle == null && effects != null ? effects.movementScheme() : null;
            final Position2f directions = MathUtil.calculateMovementDirections(clientPlayer.authInputData(), inputScale);
            final Position2f movement = CameraMovement.movement(scheme, directions, clientPlayer.rotation().y(), view.y());
            wrapper.write(BedrockTypes.FLOAT_LE, clientPlayer.rotation().x()); // pitch
            final float bodyYaw = scheme == null || scheme == 0 ? clientPlayer.rotation().y() : effects.heading().advance(scheme, directions, clientPlayer.rotation().y(), camera.pointerYaw(wrapper.user()));
            final Position2f interactRotation = camera.interactionRotation(wrapper.user(), clientPlayer.rotation(), clientPlayer.position());
            final var inputYaw = clientPlayer.advanceInputYaw(vehicle, bodyYaw, interactRotation.y());
            wrapper.write(BedrockTypes.FLOAT_LE, inputYaw.body()); // yaw
            wrapper.write(BedrockTypes.POSITION_3F, inputPosition); // predicted player or vehicle position
            wrapper.write(BedrockTypes.POSITION_2F, ItemUseModifiers.apply(movement, itemUseScale)); // move vector
            wrapper.write(BedrockTypes.FLOAT_LE, clientPlayer.rotation().z()); // head yaw
            if (Via.getManager().getProviders().get(EmoteProvider.class).isEmoting(wrapper.user())) {
                clientPlayer.addAuthInputData(PlayerAuthInputData.Emoting);
            }
            clientPlayer.advanceFrameAttack();
            finishInstantBreak(wrapper.user(), clientPlayer);
            wrapper.write(BedrockTypes.UNSIGNED_VAR_INT, clientPlayer.authInputData().size()); // input flags count
            for (PlayerAuthInputData inputData : clientPlayer.authInputData()) {
                wrapper.write(BedrockTypes.VAR_INT, inputData.getValue()); // input flag
            }
            wrapper.write(BedrockTypes.UNSIGNED_VAR_INT, InputMode.Mouse.getValue()); // input mode
            wrapper.write(BedrockTypes.UNSIGNED_VAR_INT, ClientPlayMode.Screen.getValue()); // play mode
            wrapper.write(BedrockTypes.VAR_INT, NewInteractionModel.Touch.getValue()); // interaction mode
            wrapper.write(BedrockTypes.FLOAT_LE, interactRotation.x()); // interact pitch
            wrapper.write(BedrockTypes.FLOAT_LE, inputYaw.interaction()); // interact yaw
            if (predictionStorage.movementSyncDue(clientPlayer.age())) {
                final var sync = PacketWrapper.create(ServerboundBedrockPackets.MOVEMENT_PREDICTION_SYNC, wrapper.user());
                writeMovementSync(sync, clientPlayer, completedPrediction ? prediction.posture() : inputPosture);
                sync.sendToServer(BedrockProtocol.class);
            }
            predictionStorage.remember(clientPlayer.age(), predictions.clockFrame());
            wrapper.write(BedrockTypes.UNSIGNED_VAR_LONG, (long) clientPlayer.age()); // tick
            wrapper.write(BedrockTypes.POSITION_3F, velocity); // delta
            final BedrockInventoryTransaction itemInteraction = clientPlayer.authInputItemInteraction();
            wrapper.write(Types.BOOLEAN, itemInteraction != null);
            if (itemInteraction != null) {
                wrapper.write(wrapper.user().get(InventoryTransactionRewriter.class)
                        .getPackedItemUseTransactionType(), itemInteraction);
            }
            final ItemStackRequestInfo itemStackRequest = clientPlayer.authInputItemStackRequest();
            wrapper.write(Types.BOOLEAN, itemStackRequest != null);
            if (itemStackRequest != null) {
                wrapper.write(new ItemStackRequestType(
                        wrapper.user().get(ItemRewriter.class).stackRequestResultType()),
                        itemStackRequest);
                final ItemStackRequestAction.MineBlockAction mining =
                        (ItemStackRequestAction.MineBlockAction) itemStackRequest.actions().get(0);
                wrapper.user().get(InventoryRequestTracker.class).addMineBlockRequest(
                        itemStackRequest.requestId(), mining.hotbarSlot(), mining.stackNetworkId());
            }
            final boolean hasBlockActions = clientPlayer.authInputData().contains(PlayerAuthInputData.PerformBlockActions);
            wrapper.write(Types.BOOLEAN, hasBlockActions);
            if (hasBlockActions) {
                wrapper.write(BedrockTypes.UNSIGNED_VAR_INT, clientPlayer.authInputBlockActions().size()); // player block actions count
                for (ClientPlayerEntity.AuthInputBlockAction blockAction : clientPlayer.authInputBlockActions()) {
                    wrapper.write(BedrockTypes.VAR_INT, blockAction.action().getValue()); // action
                    wrapper.write(BedrockTypes.BLOCK_POSITION, blockAction.position() != null ? blockAction.position() : new BlockPosition(0, 0, 0)); // position
                    wrapper.write(BedrockTypes.VAR_INT, blockAction.direction()); // facing
                }
            }
            wrapper.write(Types.BOOLEAN, vehicle != null); // vehicle rotation present
            if (vehicle != null) {
                wrapper.write(BedrockTypes.POSITION_2F, new Position2f(vehicle.rotation().x(), vehicle.rotation().y()));
            }
            wrapper.write(Types.BOOLEAN, vehicle != null); // predicted vehicle id present
            if (vehicle != null) {
                wrapper.write(BedrockTypes.VAR_LONG, vehicle.uniqueId());
            }
            wrapper.write(BedrockTypes.POSITION_2F, vehicle != null
                    ? MathUtil.calculateMovementDirections(clientPlayer.authInputData(), 1F)
                    : new Position2f(0F, 0F)); // analog move vector
            wrapper.write(BedrockTypes.POSITION_3F, MathUtil.calculateCameraOrientation(view.y(), view.x())); // camera orientation
            wrapper.write(BedrockTypes.POSITION_2F, playerInput.rawInput().movement()); // raw move vector

            if (clientPlayer.inputFlags().contains(InputFlag.JUMP) && !prevInputFlags.contains(InputFlag.JUMP)
                    && clientPlayer.handleHorseJumpExit(vehicle, () -> {
                        wrapper.sendToServer(BedrockProtocol.class);
                        wrapper.cancel();
                    })) {
                InteractionPackets.sendPassengerUpdates(wrapper, entityTracker);
            }

            clientPlayer.completeAuthInputFrame();
            flushFlightItemUses(wrapper, clientPlayer,
                    wrapper.user().get(InventoryTransactionRewriter.class).getInventoryTransactionType());
        });
        protocol.registerServerbound(ServerboundPackets26_3.PLAYER_ABILITIES, null, wrapper -> {
            wrapper.cancel();
            final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
            final byte flags = wrapper.read(Types.BYTE); // flags
            final boolean flying = (flags & AbilitiesFlag.FLYING.getBit()) != 0;
            // The Java client can stop flight on landing before the next simulation tick.
            if (!flying && clientPlayer.correctGroundedFlight()) {
                return;
            }
            if (flying != clientPlayer.abilities().getBooleanValue(AbilitiesIndex.Flying)) {
                clientPlayer.abilities().getOrCreateLayer(SerializedAbilitiesData_SerializedAbilitiesLayer.Base).setAbility(AbilitiesIndex.Flying, flying);
                clientPlayer.addAuthInputData(flying ? PlayerAuthInputData.StartFlying : PlayerAuthInputData.StopFlying);
            }
        });
        protocol.registerServerbound(ServerboundPackets26_3.CHANGE_GAME_MODE, ServerboundBedrockPackets.SET_PLAYER_GAME_TYPE, wrapper -> {
            final int mode = wrapper.read(Types.VAR_INT);
            if (mode < 0 || mode >= GameMode.values().length) {
                wrapper.cancel();
                return;
            }
            final GameType gameType = switch (GameMode.values()[mode]) {
                case SURVIVAL -> GameType.Survival;
                case CREATIVE -> GameType.Creative;
                case ADVENTURE -> GameType.Adventure;
                case SPECTATOR -> GameType.Spectator;
                default -> null;
            };
            if (gameType == null) {
                wrapper.cancel();
                return;
            }
            wrapper.write(BedrockTypes.VAR_INT, gameType.getValue());
            wrapper.user().get(EntityTracker.class).getClientPlayer().setGameType(gameType);
            CLIENT_PLAYER_GAME_MODE_INFO_UPDATE.handle(wrapper);
            CLIENT_PLAYER_GAME_MODE_UPDATE.handle(wrapper);
        });
        protocol.registerServerbound(ServerboundPackets26_3.PUNCH, ServerboundBedrockPackets.ANIMATE, wrapper -> {
            final GameSessionStorage gameSession = wrapper.user().get(GameSessionStorage.class);
            final ClientPlayerEntity clientPlayer = wrapper.user().get(EntityTracker.class).getClientPlayer();
            if (clientPlayer.checkCancelSwingPacket()) {
                wrapper.cancel();
                return;
            }

            if (clientPlayer.blockBreakingInfo() != null) {
                wrapper.cancel();
                sendMiningSwing(clientPlayer);
                if (!gameSession.isBlockBreakingServerAuthoritative()) {
                    final ClientPlayerEntity.BlockBreakingInfo breaking = clientPlayer.blockBreakingInfo();
                    clientPlayer.addAuthInputBlockAction(new ClientPlayerEntity.AuthInputBlockAction(
                            PlayerActionType.CrackBlock, breaking.position(), breaking.direction().ordinal()));
                    sendMiningHitSound(wrapper.user(), gameSession, clientPlayer, breaking.position());
                }
                return;
            }

            // The input frame records a miss even when the previous hand cannot restart yet.
            if (clientPlayer.startSwing(HandSlot.Mainhand)) {
                ActorSwingPacketFactory.writeSwing(wrapper, clientPlayer.runtimeId(), ActorSwingSource.Attack, HandSlot.Mainhand);
            } else {
                wrapper.cancel();
            }

            clientPlayer.addAuthInputData(PlayerAuthInputData.MissedSwing);
        });
    }

    /**
     * Without server-authoritative block breaking, the native client sends the Hit sound of the block it keeps mining,
     * and the server relays it to nearby players. It is the only sound the native client sends. A server with
     * server-authoritative sounds disconnects a client that sends one, so the sound stays local there.
     */
    static void sendMiningHitSound(final UserConnection user, final GameSessionStorage gameSession,
                                   final ClientPlayerEntity clientPlayer, final BlockPosition position) {
        if (gameSession.isSoundServerAuthoritative() || clientPlayer.javaGameMode() == GameMode.CREATIVE
                || !user.get(BlockInteractionSoundTracker.class).takeMiningHit()) {
            return;
        }
        final PacketWrapper sound = PacketWrapper.create(ServerboundBedrockPackets.LEVEL_SOUND_EVENT, user);
        sound.write(BedrockTypes.STRING, "hit"); // sound event
        sound.write(BedrockTypes.POSITION_3F, new Position3f(position.x() + 0.5F, position.y() + 0.5F, position.z() + 0.5F)); // position
        sound.write(BedrockTypes.VAR_INT, user.get(ChunkTracker.class).getBlockState(position)); // data: mined block runtime id
        sound.write(BedrockTypes.STRING, ""); // entity identifier
        sound.write(Types.BOOLEAN, false); // is baby mob
        sound.write(Types.BOOLEAN, false); // is global sound
        sound.write(BedrockTypes.LONG_LE, -1L); // entity unique id
        sound.write(BedrockTypes.OPTIONAL_POSITION_3F, null); // fire at position
        sound.sendToServer(BedrockProtocol.class);
    }

    /**
     * Native StopGlidingIntentSystem ends a glide on a jump press, water entry or ground contact before the frame's
     * travel. A landing frame still glides, and the next frame reports StopGliding. The add-on reports those stops
     * in the completed frame; the other conditions follow the actor state.
     */
    static void stopGliding(final ClientPlayerEntity clientPlayer, final boolean completedPrediction, final boolean predictedStop) {
        if (clientPlayer.isGliding() && (predictedStop
                || !completedPrediction && clientPlayer.isOnGround()
                || clientPlayer.effects().containsKey("minecraft:levitation")
                || clientPlayer.entityFlags().contains(ActorFlags.WALLCLIMBING)
                || clientPlayer.entityFlags().contains(ActorFlags.IN_ASCENDABLE_BLOCK)
                || clientPlayer.entityFlags().contains(ActorFlags.IN_SCAFFOLDING))) {
            clientPlayer.setGliding(false);
            clientPlayer.addAuthInputData(PlayerAuthInputData.StopGliding);
        }
    }

    static void writeMovementSync(final PacketWrapper packet, final ClientPlayerEntity player, final PlayerPosture posture) {
        BigInteger flags = BigInteger.ZERO;
        for (final ActorFlags flag : player.entityFlags()) {
            flags = flags.setBit(flag.getValue());
        }
        if (posture.swimming()) {
            flags = flags.setBit(ActorFlags.SWIMMING.getValue());
        }
        if (posture.crawling()) {
            flags = flags.setBit(ActorFlags.CRAWLING.getValue());
        }
        if (posture.sneaking()) {
            flags = flags.setBit(ActorFlags.SNEAKING.getValue());
        }
        if (player.isSprinting()) {
            flags = flags.setBit(ActorFlags.SPRINTING.getValue());
        }
        if (player.isGliding()) {
            flags = flags.setBit(ActorFlags.GLIDING.getValue());
        }
        // ActorDataFlagComponent is one compressed bitset, including flags above bit 63.
        while (flags.bitLength() > 7) {
            packet.write(Types.BYTE, (byte) (flags.intValue() | 0x80));
            flags = flags.shiftRight(7);
        }
        packet.write(Types.BYTE, flags.byteValue());
        final var dimensions = player.boundingBoxDimensions();
        packet.write(BedrockTypes.FLOAT_LE, player.scale());
        packet.write(BedrockTypes.FLOAT_LE, dimensions.width().orElse(0.6F));
        packet.write(BedrockTypes.FLOAT_LE, dimensions.height().orElse(1.8F));
        writeMovementAttribute(packet, player, "minecraft:movement", 0.1F);
        writeMovementAttribute(packet, player, "minecraft:underwater_movement", 0.02F);
        writeMovementAttribute(packet, player, "minecraft:lava_movement", 0.02F);
        writeMovementAttribute(packet, player, "minecraft:horse.jump_strength", 0F);
        writeMovementAttribute(packet, player, "minecraft:health", 20F);
        writeMovementAttribute(packet, player, "minecraft:player.hunger", 20F);
        writeMovementAttribute(packet, player, "minecraft:friction_modifier", 1F);
        writeMovementAttribute(packet, player, "minecraft:bounciness", 0F);
        writeMovementAttribute(packet, player, "minecraft:air_drag_modifier", 1F);
        packet.write(BedrockTypes.VAR_LONG, player.uniqueId());
        packet.write(Types.BOOLEAN, player.abilities().getBooleanValue(AbilitiesIndex.Flying));
    }

    private static void writeMovementAttribute(final PacketWrapper packet, final ClientPlayerEntity player,
                                               final String name, final float fallback) {
        final var attribute = player.attributes().get(name);
        packet.write(BedrockTypes.FLOAT_LE, attribute != null ? attribute.computeClampedValue() : fallback);
    }

    static CompletedPredictions completedPredictions(final PlayerPredictionStorage players, final VehiclePredictionStorage vehicles,
                                                    final Entity vehicle, final Position3f playerPosition) {
        final PlayerPrediction frame = players.take();
        final PlayerPrediction player = frame != null && frame.matches(playerPosition) ? frame : null;
        // Passenger position packets update the vehicle, so the tracked rider position can be stale.
        // Validate the vehicle itself while retaining the shared frame identity for the input clock.
        final VehiclePrediction mounted = vehicles != null ? vehicles.take(vehicle, frame) : null;
        return new CompletedPredictions(player, mounted, vehicle == null ? player : mounted != null ? frame : null);
    }

    /**
     * A native 1.26.60.5 boat resting on a block reports a vertical velocity of -0.0392 (boat gravity 0.04 after the 0.98
     * drag) on every tick; a Java boat zeroes it on landing. BDS corrects a ridden boat every six ticks while the two differ.
     */
    static Position3f groundedBoatMotion(final VehiclePrediction prediction) {
        final Position3f motion = prediction.motion();
        return prediction.verticalCollision() && motion.y() == 0F ? new Position3f(motion.x(), GROUNDED_BOAT_FALL, motion.z()) : motion;
    }

    private static void swapOffhand(final PacketWrapper wrapper) {
        if (wrapper.user().get(GameSessionStorage.class).isInventoryServerAuthoritative()) {
            OffhandPackets.swapOffhand(wrapper.user());
            return;
        }
        final InventoryTracker inventory = wrapper.user().get(InventoryTracker.class);
        final InventoryContainer hotbar = inventory.getInventoryContainer();
        final OffhandContainer offhand = inventory.getOffhandContainer();
        final int slot = Byte.toUnsignedInt(hotbar.getSelectedHotbarSlot());
        final BedrockItem held = hotbar.getItem(slot);
        final BedrockItem equipped = offhand.getItem(0);
        if (held.isEmpty() && equipped.isEmpty()) {
            return;
        }

        final BedrockInventoryTransaction transaction = new BedrockInventoryTransaction(
                0, null,
                List.of(
                        new InventoryActionData(
                                new InventorySource(InventorySourceType.Container_Inventory, ContainerID.CONTAINER_ID_INVENTORY.getValue(), InventorySourceFlags.No_Flag),
                                slot, held, equipped),
                        new InventoryActionData(
                                new InventorySource(InventorySourceType.Container_Inventory, ContainerID.CONTAINER_ID_OFFHAND.getValue(), InventorySourceFlags.No_Flag),
                                0, equipped, held)),
                ComplexInventoryTransaction_Type.NormalTransaction,
                new InventoryTransactionData.NormalTransactionData());
        final PacketWrapper packet = PacketWrapper.create(ServerboundBedrockPackets.INVENTORY_TRANSACTION, wrapper.user());
        packet.write(wrapper.user().get(InventoryTransactionRewriter.class).getInventoryTransactionType(), transaction);
        packet.sendToServer(BedrockProtocol.class);
        hotbar.setItem(slot, equipped.copy());
        offhand.setItem(0, held.copy());
    }

    private static GameType readGameType(final PacketWrapper wrapper) {
        try {
            final GameType mode = GameType.getByValue(wrapper.read(BedrockTypes.VAR_INT));
            return wrapper.read(Types.REMAINING_BYTES).length == 0 ? mode : null;
        } catch (final InformativeException malformed) {
            return null;
        }
    }

    private ClientPlayerPackets() {
    }

    /** Writes a FEED ActorEvent body the way the native client does, with no fire-at position. */
    static void writeFeedEvent(final PacketWrapper wrapper, final long runtimeId, final int data) {
        wrapper.write(BedrockTypes.UNSIGNED_VAR_LONG, runtimeId); // runtime entity id
        wrapper.write(Types.UNSIGNED_BYTE, (short) ActorEvent.FEED.getValue()); // event
        wrapper.write(BedrockTypes.VAR_INT, data); // data
        wrapper.write(BedrockTypes.OPTIONAL_POSITION_3F, null); // fire at position
    }

    record CompletedPredictions(PlayerPrediction player, VehiclePrediction vehicle, PlayerPrediction clockFrame) {
    }

}
