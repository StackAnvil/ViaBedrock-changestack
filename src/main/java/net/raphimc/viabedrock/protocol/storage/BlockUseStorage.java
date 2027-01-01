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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemUseTriggerType;
import net.raphimc.viabedrock.api.model.BlockUsePrediction;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.HandSlot;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryTransactionData.UseItemTransactionData;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ActorSwingSource;

/** A held control can span targets, selected items, and authoritative corrections. */
public final class BlockUseStorage implements StorableObject {

    private boolean held;
    private boolean used;
    private boolean active;
    private BlockPosition resultPosition;
    private BlockUsePrediction prediction;
    private Placement placement;
    private UseItemTransactionData deniedPlacement;
    private int airSequence;
    private BedrockItem deniedOffhand;
    private ShieldUse shieldUse;

    public boolean held() {
        return this.held;
    }

    public void hold() {
        this.held = true;
    }

    public void predict(final BlockUsePrediction prediction) {
        this.prediction = prediction;
    }

    public Use begin(final int sequence, final BlockPosition resultPosition, final Position3f cursor) {
        this.deniedPlacement = null;
        final boolean matched = this.prediction != null && this.prediction.sequence() == sequence;
        final BlockUsePrediction.Result result = matched ? this.prediction.result() : BlockUsePrediction.Result.INTERACTED;
        final Position3f nativeCursor = matched ? this.prediction.cursor() : cursor;
        final boolean success = result != BlockUsePrediction.Result.FAILED;
        final boolean airAllowed = !matched || this.prediction.airAllowed();
        this.prediction = null;
        final ItemUseTriggerType trigger = this.used ? ItemUseTriggerType.Simulation_Tick : ItemUseTriggerType.Player_Input;
        this.used = true;
        final boolean start = !this.active && success;
        this.active |= success;
        if (this.active) {
            this.resultPosition = resultPosition;
        }
        return new Use(trigger, start, result, nativeCursor, airAllowed);
    }

    // A server snapshot for an earlier placement can arrive between two repeats. Carry only the
    // immediately preceding local placement, and only when it supports the next block in this hold.
    public BedrockItem takeSupport(final Use use, final BlockPosition support, final HandSlot hand, final int slot, final BedrockItem item) {
        final Placement previous = this.placement;
        this.placement = null;
        if (previous == null || use.result() != BlockUsePrediction.Result.PLACED || !previous.position.equals(support)
                || previous.hand != hand || previous.slot != slot || item.isDifferent(previous.remainder)) {
            return null;
        }
        return previous.remainder;
    }

    public void rememberPlacement(final HandSlot hand, final int slot, final BedrockItem remainder) {
        if (this.held && this.resultPosition != null && !remainder.isEmpty()) {
            this.placement = new Placement(this.resultPosition, hand, slot, remainder.copy());
        }
    }

    public void rememberDeniedPlacement(final int sequence, final UseItemTransactionData placement, final BedrockItem offhand) {
        this.deniedOffhand = offhand.copy();
        this.deniedPlacement = placement;
        this.airSequence = sequence + 1;
    }

    public UseItemTransactionData takeOffhandUse(final int sequence, final int slot, final BedrockItem item, final BedrockItem offhand) {
        final UseItemTransactionData placement = this.deniedPlacement;
        this.deniedPlacement = null;
        if (placement == null || sequence != this.airSequence || slot != placement.hotbarSlot()
                || !item.equals(placement.itemInHand()) || !offhand.equals(this.deniedOffhand)) {
            return null;
        }
        return new UseItemTransactionData(placement.actionType(), placement.triggerType(), placement.blockPosition(),
                placement.face(), slot, HandSlot.Offhand, offhand.copy(), placement.playerPosition(),
                placement.clickPosition(), placement.blockRuntimeId(), placement.predictedResult(), placement.clientCooldownState());
    }

    public void startShieldUse(final int frame, final int slot, final BedrockItem shield) {
        this.shieldUse = new ShieldUse(frame, slot, shield.copy());
    }

    public boolean hasShieldUse() {
        return this.shieldUse != null;
    }

    public boolean usingShield(final int slot, final BedrockItem offhand) {
        if (this.shieldUse == null) {
            return false;
        }
        if (this.shieldUse.slot != slot || !this.shieldUse.shield.equals(offhand)) {
            this.shieldUse = null;
            return false;
        }
        return true;
    }

    public boolean releaseShield(final int frame, final int slot, final BedrockItem offhand) {
        // Only a release before the second input frame still belongs to this use.
        final boolean release = this.usingShield(slot, offhand) && Integer.compareUnsigned(frame - this.shieldUse.frame, 2) < 0;
        this.shieldUse = null;
        return release;
    }

    public BlockPosition complete() {
        return this.held ? null : this.release();
    }

    public BlockPosition release() {
        final BlockPosition result = this.resultPosition;
        this.resultPosition = null;
        this.placement = null;
        this.prediction = null;
        this.deniedPlacement = null;
        this.shieldUse = null;
        this.deniedOffhand = null;
        this.held = false;
        this.used = false;
        this.active = false;
        return result;
    }

    private record ShieldUse(int frame, int slot, BedrockItem shield) {
    }

    private record Placement(BlockPosition position, HandSlot hand, int slot, BedrockItem remainder) {
    }

    public record Use(ItemUseTriggerType trigger, boolean start, BlockUsePrediction.Result result, Position3f cursor, boolean airAllowed) {

        public boolean successful() {
            return this.result != BlockUsePrediction.Result.FAILED;
        }

        public ActorSwingSource swingSource() {
            return switch (this.result) {
                case FAILED -> ActorSwingSource.None;
                case INTERACTED -> ActorSwingSource.Interact;
                case PLACED -> ActorSwingSource.Build;
            };
        }

    }

}
