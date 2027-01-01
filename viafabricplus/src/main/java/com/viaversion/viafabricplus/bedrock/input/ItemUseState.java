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

import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.HitResult;

/** A physical hold retains its air or placement route until release. */
public final class ItemUseState {

    private static final long AIR_DELAY_NANOS = 200_000_000L;
    private static final float BLOCK_DELAY_MILLIS = 300F;
    private static final float LINE_DELAY_MILLIS = 200F;
    private static final float MOVING_DELAY_MILLIS = 900F;
    private static final float MAX_MOVING_DELAY_MILLIS = 180F;
    private static final float MIN_DELAY_MILLIS = 100F;
    private static final long MOVING_ANCHOR_NANOS = 180_000_000L;
    private int releaseSlot = -1;
    private String releaseDefinition;
    private int remainingUseTicks;
    private boolean airActive;
    private boolean offhandFood;
    private boolean airAttempted;
    private long airStartedAt;
    private boolean blockActive;
    private boolean deniedBucketPickup;
    private long blockStartedAt;
    private boolean blockDelayed;
    private long blockDelay = (long) BLOCK_DELAY_MILLIS * 1_000_000L;
    private boolean moving;
    private boolean heldRepeat;
    private boolean loadingCrossbow;
    private boolean loadedCrossbowHold;
    private int chargeSlot;
    private String chargeDefinition;
    private boolean awaitingChargePress;

    public boolean canAttempt(final long now) {
        return this.remainingUseTicks == 0 && (!this.airAttempted || now - this.airStartedAt > AIR_DELAY_NANOS);
    }

    public boolean admitAirUse(final long now, final InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return !this.airActive && !this.blockActive;
        }
        if (this.blockActive) {
            return false;
        }
        if (!this.canAttempt(now)) {
            if (!this.airActive) {
                this.blockActive = true;
            }
            return false;
        }
        this.recordAirUse(now);
        return true;
    }

    public boolean admitOffhandFood(final long now, final boolean emptyMainHand) {
        if (emptyMainHand && !this.blockActive && (!this.airActive || this.offhandFood) && this.canAttempt(now)) {
            this.recordAirUse(now);
            this.offhandFood = true;
            this.airActive = true;
            return true;
        }
        return !emptyMainHand && this.offhandFood;
    }

    public void airResult(final boolean activeUse, final boolean retainedItem, final boolean retainsAirUse) {
        this.airResult(activeUse, retainedItem, retainsAirUse, false);
    }

    public void airResult(final boolean activeUse, final boolean retainedItem, final boolean retainsAirUse, final boolean canEatFromOffhand) {
        if (!this.airActive) {
            this.airActive = activeUse || retainedItem && retainsAirUse;
            // An ordinary item such as a stick passes use to food in the other hand.
            this.offhandFood = !this.airActive && canEatFromOffhand;
            this.airActive |= this.offhandFood;
            this.blockActive = !this.airActive;
        }
    }

    /** Older proxy cores do not provide native item predicates. Preserve their prior route selection. */
    public boolean admitLegacyAirUse(final long now, final InteractionHand hand, final boolean food, final boolean blockItem, final boolean canConsume) {
        if (hand != InteractionHand.MAIN_HAND) {
            return !this.airActive && !this.blockActive;
        }
        if (this.blockActive) {
            return false;
        }
        if (!this.canAttempt(now)) {
            if (!this.airActive && (food || blockItem)) {
                this.blockActive = true;
            }
            return false;
        }
        if (!this.airActive && !food && !blockItem) {
            return true;
        }
        if (this.airActive || food && canConsume) {
            this.airActive = true;
        } else {
            this.blockActive = true;
        }
        this.recordAirUse(now);
        return true;
    }

    public void placedBlock(final long now, final boolean hasRemainder) {
        if (!this.airActive && !this.blockActive && hasRemainder && this.canAttempt(now)) {
            this.recordAirUse(now);
        }
    }

    private void recordAirUse(final long now) {
        this.airAttempted = true;
        this.airStartedAt = now;
    }

    /** Native sends one actor interaction per press; a held button never repeats it. */
    public void beginAttempt(final boolean freshPress) {
        this.heldRepeat = !freshPress;
    }

    public HitResult.Type hitType(final long now, final HitResult.Type target, final InteractionHand hand) {
        if (target == HitResult.Type.ENTITY && this.heldRepeat) {
            return HitResult.Type.MISS;
        }
        if (!this.blockActive && target == HitResult.Type.ENTITY && !this.canAttempt(now)) {
            return HitResult.Type.MISS;
        }
        return this.airActive || this.blockActive && hand != InteractionHand.MAIN_HAND ? HitResult.Type.MISS : target;
    }

    public void retainBlockUse() {
        if (!this.airActive) {
            this.blockActive = true;
        }
    }

    /** A repeat records its attempt on success or outside the build height; other failures keep the deadline. */
    public void attemptedBlock(final long now, final boolean recorded) {
        if (!this.airActive && (!this.blockActive || recorded)) {
            long recordedAt = now;
            if (this.blockActive && this.blockDelayed && this.moving) {
                // A moving repeat keeps its previous deadline, falling at most 180 ms behind the clock.
                final long deadline = this.blockStartedAt + this.blockDelay;
                recordedAt = deadline - (now - MOVING_ANCHOR_NANOS) > 0 ? deadline : now - MOVING_ANCHOR_NANOS;
            }
            this.blockStartedAt = recordedAt;
            this.blockDelayed = true;
            this.blockActive = true;
        }
    }

    public boolean blockActive() {
        return this.blockActive;
    }

    public boolean repeatsFromFrames() {
        return this.airActive || this.blockActive;
    }

    /**
     * Native continueBuildBlock derives each repeat delay from sneaking, the build line and post-tick speed.
     * Sneaking keeps 300 ms. A moving line waits 900 ms divided by its speed in blocks per second, at most 180 ms.
     * Only Creative skips the 100 ms floor.
     */
    public void pace(final boolean placementLine, final boolean sneaking, final float speedSquared, final boolean creative) {
        float delay = sneaking || !placementLine ? BLOCK_DELAY_MILLIS : LINE_DELAY_MILLIS;
        if (!sneaking && placementLine && speedSquared > 0F) {
            delay = Math.min(MOVING_DELAY_MILLIS / (float) Math.sqrt(speedSquared), MAX_MOVING_DELAY_MILLIS);
        }
        if (!creative) {
            delay = Math.max(MIN_DELAY_MILLIS, delay);
        }
        this.blockDelay = (int) delay * 1_000_000L;
        this.moving = speedSquared > 0F;
    }

    public void denyBucketPickup() {
        this.deniedBucketPickup = true;
    }

    public boolean frameReady(final long now) {
        if (this.deniedBucketPickup) {
            return false;
        }
        return this.blockActive
            ? !this.blockDelayed || now - this.blockStartedAt > this.blockDelay
            : this.canAttempt(now) && this.airActive;
    }

    public void cancelPlacement() {
        this.deniedBucketPickup = false;
        this.blockActive = false;
        this.blockDelayed = false;
    }

    /** A Java carrier may not start a use cycle. Shooters wait for release, timed uses can finish first. */
    public void armRelease(final int slot, final String definition, final Integer durationTicks) {
        this.releaseSlot = slot;
        this.releaseDefinition = durationTicks != null && durationTicks <= 0 ? null : definition;
        this.remainingUseTicks = durationTicks == null ? 0 : Math.max(0, durationTicks);
    }

    public boolean timedUseActive() {
        return this.remainingUseTicks > 0;
    }

    public void tickUse(final int slot, final String definition) {
        if (this.remainingUseTicks > 0 && (--this.remainingUseTicks == 0 || !this.matchesRelease(slot, definition))) {
            this.clearRelease();
        }
    }

    private boolean matchesRelease(final int slot, final String definition) {
        return this.releaseDefinition != null && this.releaseSlot == slot && this.releaseDefinition.equals(definition);
    }

    public boolean takeRelease(final int slot, final String definition) {
        final boolean matches = this.matchesRelease(slot, definition);
        this.clearRelease();
        return matches;
    }

    private void clearRelease() {
        this.releaseSlot = -1;
        this.releaseDefinition = null;
        this.remainingUseTicks = 0;
    }

    /**
     * Native needs a new press to fire a crossbow that the current hold loaded: a held 2 s use loads it and sends no
     * further use, while held food repeats. Java ends the use when the load completes and would repeat it into a shot.
     */
    public void observeCrossbowUse(final boolean loading) {
        if (this.loadingCrossbow && !loading) {
            this.finishCrossbowCharge();
        }
        this.loadingCrossbow = loading;
    }

    /** The server can finish the hold before the next local use-state sample. */
    public void finishCrossbowCharge() {
        this.loadedCrossbowHold = true;
    }

    public boolean admitsHeldUse(final boolean freshPress, final boolean holdingCrossbow) {
        return freshPress || !holdingCrossbow || !this.loadedCrossbowHold;
    }

    /** A component shooter finishes on release, so its completion can precede the next use. */
    public void finishComponentCharge(final int slot, final String definition, final boolean down) {
        this.chargeSlot = slot;
        this.chargeDefinition = definition;
        this.awaitingChargePress = !down;
    }

    public boolean hasComponentCharge() {
        return this.chargeDefinition != null;
    }

    public void checkComponentCharge(final int slot, final String definition) {
        if (this.chargeDefinition != null && (this.chargeSlot != slot || !this.chargeDefinition.equals(definition))) {
            this.chargeDefinition = null;
        }
    }

    public boolean consumeComponentCharge(final int slot, final String definition) {
        this.checkComponentCharge(slot, definition);
        this.awaitingChargePress = false;
        return this.hasComponentCharge();
    }

    public void release() {
        if (!this.awaitingChargePress) {
            this.chargeDefinition = null;
        }
        this.airActive = false;
        this.offhandFood = false;
        this.loadingCrossbow = false;
        this.loadedCrossbowHold = false;
        this.cancelPlacement();
    }

    public void clear() {
        this.awaitingChargePress = false;
        this.release();
        this.airAttempted = false;
        this.clearRelease();
    }

}
