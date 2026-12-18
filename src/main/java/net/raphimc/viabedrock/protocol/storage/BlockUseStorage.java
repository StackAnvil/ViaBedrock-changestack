/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemUseTriggerType;
import net.raphimc.viabedrock.api.model.BlockUsePrediction;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.HandSlot;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ActorSwingSource;

/** A held control can span targets, selected items, and authoritative corrections. */
public final class BlockUseStorage implements StorableObject {

    private boolean held;
    private boolean used;
    private boolean active;
    private BlockPosition resultPosition;
    private BlockUsePrediction prediction;
    private Placement placement;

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

    public BlockPosition complete() {
        return this.held ? null : this.release();
    }

    public BlockPosition release() {
        final BlockPosition result = this.resultPosition;
        this.resultPosition = null;
        this.placement = null;
        this.prediction = null;
        this.held = false;
        this.used = false;
        this.active = false;
        return result;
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
