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
package com.viaversion.viafabricplus.bedrock.input;

import net.pistonmaster.stackanvil.interactions.LedgePlacement;

import com.viaversion.viafabricplus.bedrock.camera.BedrockCameraItem;
import com.viaversion.viafabricplus.bedrock.inventory.TrapdoorPlacement;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockItemMetadata;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.raphimc.viabedrock.api.model.BlockUsePrediction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.rewriter.ItemDataRewriter;
import net.raphimc.viabedrock.api.model.PlayerBlockUse;
import net.raphimc.viabedrock.api.model.ItemUsePrediction;

public final class BedrockItemUse {

    private static final TrapdoorPlacement PLACEMENT = new TrapdoorPlacement();
    private static final BlockPlacementPath PATH = new BlockPlacementPath();
    private static final float TICKS_PER_SECOND = 20F;
    private static boolean held;
    private static boolean placedBlock;
    private static boolean pacedAttempt;
    private static boolean outsideHeightAttempt;
    private static Boolean pendingAirPredicate;
    private static boolean pendingAirItem;
    private static boolean pendingFoodUse;
    private static BedrockItemMetadata pendingRelease;
    private static ItemStack predictedItem = ItemStack.EMPTY;
    private static final ItemUseState INPUT = new ItemUseState();
    private static Position3f cursor;
    private static BlockUsePrediction.Result predictedResult = BlockUsePrediction.Result.FAILED;

    private BedrockItemUse() {
    }

    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(BlockUsePayload.TYPE, BlockUsePayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ItemUsePredictionPayload.TYPE, ItemUsePredictionPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(BlockUsePredictionPayload.TYPE, BlockUsePredictionPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(BlockUsePredictionPayload.AIR_TYPE, BlockUsePredictionPayload.AIR_CODEC);
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            refresh();
            // The frame callback also refreshes input. Only simulation ticks advance item duration.
            if (client.player != null && INPUT.timedUseActive()) {
                final var item = client.player.getMainHandItem();
                INPUT.tickUse(client.player.getInventory().getSelectedSlot(), BedrockItemMetadata.get(item.get(DataComponents.CUSTOM_DATA)).identifier());
            }
        });
        PayloadTypeRegistry.clientboundPlay().register(ChargeFinishedPayload.TYPE, ChargeFinishedPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, client) -> {
            reset();
            ClientPlayNetworking.registerReceiver(ChargeFinishedPayload.TYPE, (payload, _) -> {
                final var player = client.player;
                if (client.getConnection() != listener || player == null || player.getId() != payload.playerId()
                        || !bedrockConnection()) {
                    return;
                }
                final ItemStack item = player.getMainHandItem();
                if (item.getItem() instanceof CrossbowItem) {
                    if (client.options.keyUse.isDown()) {
                        INPUT.finishCrossbowCharge();
                    }
                    return;
                }
                final var data = item.get(DataComponents.CUSTOM_DATA);
                if (data != null && data.copyTag().getBooleanOr(ItemDataRewriter.BEDROCK_CHARGE_ON_DRAW_TAG, false)) {
                    INPUT.finishComponentCharge(player.getInventory().getSelectedSlot(), BedrockItemMetadata.get(data).identifier(),
                            client.options.keyUse.isDown());
                }
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((_, _) -> reset());
    }

    public static void begin(final boolean freshPress) {
        if (freshPress) {
            update(false);
        }
        update(true);
        INPUT.beginAttempt(freshPress);
        pacedAttempt = false;
        outsideHeightAttempt = false;
    }

    public static boolean beginAirUse(final InteractionHand hand, final ItemStack item) {
        if (!bedrockConnection()) {
            return true;
        }
        final var consumable = item.get(DataComponents.CONSUMABLE);
        final boolean canConsume = consumable != null && consumable.canConsume(Minecraft.getInstance().player, item);
        pendingAirPredicate = null;
        final Boolean predicate = BedrockItemMetadata.get(item.get(DataComponents.CUSTOM_DATA)).retainsAirUse();
        if (predicate == null) {
            return INPUT.admitLegacyAirUse(System.nanoTime(), hand, item.has(DataComponents.FOOD), held && item.getItem() instanceof BlockItem, canConsume);
        }
        if (hand == InteractionHand.OFF_HAND && item.has(DataComponents.FOOD) && canConsume) {
            return INPUT.admitOffhandFood(System.nanoTime(), Minecraft.getInstance().player.getMainHandItem().isEmpty());
        }
        final boolean admitted = INPUT.admitAirUse(System.nanoTime(), hand);
        if (admitted && hand == InteractionHand.MAIN_HAND) {
            pendingAirPredicate = predicate;
            pendingAirItem = !item.isEmpty();
            // Java can finish zero-duration food inside useItem; retain its admitted native use route.
            pendingFoodUse = item.has(DataComponents.FOOD) && canConsume;
        }
        return admitted;
    }

    public static void beginItemPrediction(final InteractionHand hand, final ItemStack item) {
        final var metadata = BedrockItemMetadata.get(item.get(DataComponents.CUSTOM_DATA));
        pendingRelease = hand == InteractionHand.MAIN_HAND && bedrockConnection()
            && (metadata.releaseOnStop() || metadata.timedUseTicks() != null) ? metadata : null;
        predictedItem = hand == InteractionHand.MAIN_HAND && bedrockConnection()
            && ClientPlayNetworking.canSend(ItemUsePredictionPayload.TYPE) ? item.copy() : ItemStack.EMPTY;
    }

    public static void sendItemPrediction(final int sequence, final InteractionHand hand) {
        final var player = Minecraft.getInstance().player;
        if (!predictedItem.isEmpty() && hand == InteractionHand.MAIN_HAND && player != null && bedrockConnection()
                && ClientPlayNetworking.canSend(ItemUsePredictionPayload.TYPE)) {
            final ItemStack after = player.getItemInHand(hand);
            final boolean consumed = after.getCount() < predictedItem.getCount()
                && (after.isEmpty() || BedrockUsedItem.matches(after, predictedItem));
            ClientPlayNetworking.send(new ItemUsePredictionPayload(new ItemUsePrediction(sequence, consumed)));
        }
        predictedItem = ItemStack.EMPTY;
    }

    public static void airResult(final InteractionHand hand) {
        final var player = Minecraft.getInstance().player;
        if (hand == InteractionHand.MAIN_HAND && pendingRelease != null && player != null && bedrockConnection()) {
            INPUT.armRelease(player.getInventory().getSelectedSlot(), pendingRelease.identifier(), pendingRelease.timedUseTicks());
        }
        pendingRelease = null;
        if (hand == InteractionHand.MAIN_HAND && pendingAirPredicate != null && bedrockConnection()) {
            final ItemStack other = player.getOffhandItem();
            final var consumable = other.get(DataComponents.CONSUMABLE);
            final boolean canEat = other.has(DataComponents.FOOD) && consumable != null && consumable.canConsume(player, other);
            INPUT.airResult(player.isUsingItem() || pendingFoodUse, pendingAirItem, pendingAirPredicate, canEat);
        }
        pendingAirPredicate = null;
        predictedItem = ItemStack.EMPTY;
    }

    public static HitResult.Type hitType(final HitResult.Type target, final InteractionHand hand) {
        return INPUT.hitType(System.nanoTime(), target, hand);
    }

    private static boolean bedrockConnection() {
        return Minecraft.getInstance().getConnection() != null && BedrockInputPermissions.isBedrockConnection();
    }

    public static void release() {
        update(false);
    }

    public static void releaseKey() {
        release();
        stopItemUse(Minecraft.getInstance());
    }

    private static void stopItemUse(final Minecraft client) {
        if (bedrockConnection() && client.player != null && client.gameMode != null) {
            final String definition = BedrockItemMetadata.get(client.player.getMainHandItem().get(DataComponents.CUSTOM_DATA)).identifier();
            final boolean nativeRelease = INPUT.takeRelease(client.player.getInventory().getSelectedSlot(), definition);
            if (client.player.isUsingItem() || nativeRelease) {
                client.gameMode.releaseUsingItem(client.player);
            }
        }
    }

    private static boolean canPredict() {
        return ClientPlayNetworking.canSend(BlockUsePredictionPayload.TYPE)
            || ClientPlayNetworking.canSend(BlockUsePredictionPayload.AIR_TYPE);
    }

    private static void update(final boolean value) {
        if (!bedrockConnection()) {
            reset();
            return;
        }
        if (!value) {
            INPUT.release();
        }
        if (!ClientPlayNetworking.canSend(BlockUsePayload.TYPE) || !canPredict()) {
            resetBlockUse();
            return;
        }
        if (held != value) {
            // Opening the bed screen clears Java key mappings. Keep the Bedrock hold until wake.
            final var client = Minecraft.getInstance();
            if (value || client.player == null || !client.player.isSleeping() || client.gui.screen() == null) {
                held = value;
                ClientPlayNetworking.send(new BlockUsePayload(new PlayerBlockUse(value)));
            }
        }
        if (!value) {
            PLACEMENT.clear();
            PATH.clear();
        }
    }

    private static boolean holdingTrapdoor() {
        final var player = Minecraft.getInstance().player;
        return player != null && player.getMainHandItem().getItem() instanceof BlockItem block
            && block.getBlock() instanceof TrapDoorBlock;
    }

    public static InteractionResult blockResult(final InteractionResult result, final InteractionHand hand) {
        final var player = Minecraft.getInstance().player;
        if (held && hand == InteractionHand.MAIN_HAND && player != null && result == InteractionResult.PASS) {
            // A camera block use places a tripod. Falling through would also take a handheld photo.
            if (BedrockCameraItem.camera(player.getMainHandItem())) {
                return InteractionResult.CONSUME;
            }
            // Paper cannot predict placement. Pace retries without reporting a successful prediction.
            final var data = player.getMainHandItem().get(DataComponents.CUSTOM_DATA);
            pacedAttempt |= data != null && data.copyTag().getBooleanOr(ItemDataRewriter.BEDROCK_BLOCK_PLACER_TAG, false);
        }
        // Java stops at FAIL; native still invokes the block item's first ordinary air use.
        return held && hand == InteractionHand.MAIN_HAND && !INPUT.blockActive() && player != null
            && player.getMainHandItem().getItem() instanceof BlockItem && result instanceof InteractionResult.Fail
            ? InteractionResult.PASS : result;
    }

    public static void attempted() {
        if (held && Minecraft.getInstance().player.getMainHandItem().isEmpty()) {
            INPUT.retainBlockUse();
        }
        if (held && (pacedAttempt || INPUT.blockActive())) {
            INPUT.attemptedBlock(System.nanoTime(), pacedAttempt || outsideHeightAttempt);
        }
    }

    /** A held repeat cannot fire the crossbow its hold loaded; a fresh press can. */
    public static boolean admitsUse(final boolean freshPress) {
        final var player = Minecraft.getInstance().player;
        if (!bedrockConnection() || player == null) {
            return true;
        }
        final var item = player.getMainHandItem();
        if (INPUT.hasComponentCharge() && INPUT.consumeComponentCharge(player.getInventory().getSelectedSlot(),
                BedrockItemMetadata.get(item.get(DataComponents.CUSTOM_DATA)).identifier())) {
            return false;
        }
        return INPUT.admitsHeldUse(freshPress, item.getItem() instanceof CrossbowItem);
    }

    public static boolean repeatsFromFrames() {
        return INPUT.repeatsFromFrames() && FeelFeature.NATIVE_USE_CONTROLS.enabled();
    }

    public static boolean frameReady() {
        if (!repeatsFromFrames()) {
            return false;
        }
        final var client = Minecraft.getInstance();
        final var player = client.player;
        if (player != null) {
            // Native reads PostTickPositionDeltaComponent in blocks per tick, including vertical movement.
            final float x = (float) (player.getX() - player.xo) * TICKS_PER_SECOND;
            final float y = (float) (player.getY() - player.yo) * TICKS_PER_SECOND;
            final float z = (float) (player.getZ() - player.zo) * TICKS_PER_SECOND;
            INPUT.pace(PATH.active(), player.isShiftKeyDown(), z * z + (y * y + x * x),
                client.gameMode != null && client.gameMode.getPlayerMode() == GameType.CREATIVE);
        }
        return INPUT.frameReady(System.nanoTime());
    }

    public static void refresh() {
        final var client = Minecraft.getInstance();
        final boolean down = client.options.keyUse.isDown();
        final var player = client.player;
        if (INPUT.hasComponentCharge()) {
            INPUT.checkComponentCharge(player == null ? -1 : player.getInventory().getSelectedSlot(),
                    player == null ? null : BedrockItemMetadata.get(player.getMainHandItem().get(DataComponents.CUSTOM_DATA)).identifier());
        }
        INPUT.observeCrossbowUse(player != null && player.isUsingItem() && player.getUseItem().getItem() instanceof CrossbowItem);
        if (!down) {
            stopItemUse(client);
        }
        update(client.player != null && client.gui.screen() == null && client.gui.overlay() == null
            && !client.player.isSpectator() && down);
    }

    public static boolean suppressInteraction() {
        final var player = Minecraft.getInstance().player;
        return held && INPUT.blockActive() && player != null && player.getMainHandItem().getItem() instanceof BlockItem;
    }

    public static boolean allows(final BlockPos target, final BlockState state) {
        return !held || !holdingTrapdoor() || PLACEMENT.allows(target, state);
    }

    public static BlockHitResult blockHit(final BlockHitResult hit, final boolean frameRepeat) {
        final var player = Minecraft.getInstance().player;
        // Native reads the actor's motion here, not the post-tick position delta that paces the repeat.
        return frameRepeat && repeatsBuild(player)
            ? PATH.select(player.getEyePosition(1F), hit, player.getDeltaMovement(), player.isShiftKeyDown()) : hit;
    }

    /** Project only a missed use ray onto the adjacent empty cell at the player's feet. */
    public static HitResult ledgeHit(final HitResult hit) {
        final var player = Minecraft.getInstance().player;
        if (hit == null || hit.getType() != HitResult.Type.MISS || player == null || !player.onGround()
                || !(player.getMainHandItem().getItem() instanceof BlockItem) || !bedrockConnection() || !FeelFeature.NATIVE_USE_CONTROLS.enabled()) {
            return hit;
        }
        final BlockPos support = BlockPos.containing(player.getX(), player.getY() - .001, player.getZ());
        // The rendered miss can come from an interpolated camera. Use one tick fraction for both ray endpoints.
        final Vec3 eye = player.getEyePosition(1F);
        final Vec3 end = eye.add(player.getViewVector(1F).scale(player.blockInteractionRange()));
        final BlockHitResult edge = projectLedge(support, eye, end, player.getXRot());
        if (edge == null || !player.level().isEmptyBlock(support.relative(edge.getDirection()))
                || !player.level().getBlockState(support).isFaceSturdy(player.level(), support, Direction.UP)) {
            return hit;
        }
        return edge;
    }

    static BlockHitResult projectLedge(final BlockPos support, final Vec3 eye, final Vec3 end, final float pitch) {
        final var hit = LedgePlacement.project(support.getX(), support.getY(), support.getZ(),
                new LedgePlacement.Point(eye.x, eye.y, eye.z), new LedgePlacement.Point(end.x, end.y, end.z), pitch);
        if (hit == null) {
            return null;
        }
        final var cursor = hit.cursor();
        return new BlockHitResult(new Vec3(cursor.x(), cursor.y(), cursor.z()), Direction.valueOf(hit.face().name()), support, false);
    }

    /** A held repeat with an established line can build while the crosshair shows air or an entity. */
    public static HitResult repeatHit(final HitResult hit) {
        final var player = Minecraft.getInstance().player;
        if (hit == null || hit.getType() == HitResult.Type.BLOCK || !repeatsBuild(player)) {
            return hit;
        }
        if (!PATH.active()) {
            return ledgeHit(hit);
        }
        final BlockHitResult line = PATH.lineHit(player.getEyePosition(1F), hit);
        return line == null ? hit : line;
    }

    private static boolean repeatsBuild(final Player player) {
        return held && INPUT.blockActive() && player != null && player.getMainHandItem().getItem() instanceof BlockItem;
    }

    /**
     * Records a block item placement by the local player. Other placers are ignored, including a dispenser on the
     * integrated server, which places without a player and can run while the client has no player either.
     */
    public static void placementAttempt(final BlockPlaceContext context, final boolean success) {
        final Player placer = context.getPlayer();
        if (placer == null || placer != Minecraft.getInstance().player) {
            return;
        }
        final BlockPos position = context.getClickedPos();
        buildAttempt(position, success, context.getLevel().isOutsideBuildHeight(position), placer.isShiftKeyDown());
        if (success) {
            final var support = context.replacingClickedOnBlock() ? position : position.relative(context.getClickedFace().getOpposite());
            placed(context.getLevel().getBlockState(position), support, context.getClickLocation());
        }
    }

    private static void buildAttempt(final BlockPos position, final boolean success, final boolean outsideHeight, final boolean sneaking) {
        if (held) {
            PATH.attempted(position, success, outsideHeight, sneaking);
            outsideHeightAttempt |= outsideHeight;
        }
    }

    private static void placed(final BlockState state, final BlockPos support, final Vec3 hit) {
        placedBlock = true;
        if (held) {
            PLACEMENT.remember(state, support, hit);
        }
    }

    public static void beginPrediction(final BlockHitResult hit) {
        clearPrediction();
        final Vec3 relative = held && holdingTrapdoor() ? PLACEMENT.clickPosition(hit.getBlockPos(), hit.getLocation())
            : hit.getLocation().subtract(Vec3.atLowerCornerOf(hit.getBlockPos()));
        cursor = new Position3f((float) relative.x, (float) relative.y, (float) relative.z);
    }

    private static void clearPrediction() {
        cursor = null;
        placedBlock = false;
        predictedResult = BlockUsePrediction.Result.FAILED;
    }

    /**
     * Java predicts a bucket pickup as a pass, but the server picks the fluid up through a block use. Count it as the
     * successful block use it is, so a held use waits the native build delay instead of placing the fluid back on the
     * next frame.
     */
    public static void pickedUpFluid() {
        pacedAttempt = true;
    }

    public static void denyBucketPickup() {
        INPUT.denyBucketPickup();
    }

    public static void predicted(final boolean success) {
        pacedAttempt |= success;
        predictedResult = !success ? BlockUsePrediction.Result.FAILED
            : placedBlock ? BlockUsePrediction.Result.PLACED : BlockUsePrediction.Result.INTERACTED;
        if (held && predictedResult == BlockUsePrediction.Result.PLACED) {
            INPUT.placedBlock(System.nanoTime(), !Minecraft.getInstance().player.getMainHandItem().isEmpty());
        }
    }

    public static void sendPrediction(final int sequence) {
        if (cursor != null && BedrockInputPermissions.isBedrockConnection() && Minecraft.getInstance().getConnection() != null
                && canPredict()) {
            // The placement consumes the click. Keep the local use deadline without requesting an air transaction.
            ClientPlayNetworking.send(new BlockUsePredictionPayload(new BlockUsePrediction(sequence, predictedResult, cursor, false),
                ClientPlayNetworking.canSend(BlockUsePredictionPayload.AIR_TYPE)));
        }
        clearPrediction();
    }

    public static BlockState placement(final BlockState state) {
        return held ? PLACEMENT.apply(state) : state;
    }

    private static void resetBlockUse() {
        held = false;
        INPUT.cancelPlacement();
        clearPrediction();
        PLACEMENT.clear();
        PATH.clear();
    }

    private static void reset() {
        resetBlockUse();
        INPUT.clear();
        pendingAirPredicate = null;
        pendingAirItem = false;
        pendingFoodUse = false;
        pendingRelease = null;
        predictedItem = ItemStack.EMPTY;
    }

}
