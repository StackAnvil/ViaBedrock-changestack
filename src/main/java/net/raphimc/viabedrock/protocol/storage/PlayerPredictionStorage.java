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
import net.pistonmaster.stackanvil.movement.PlayerModeTiming;
import net.raphimc.viabedrock.api.model.PlayerPrediction;
import net.raphimc.viabedrock.api.model.PlayerPosture;
import net.raphimc.viabedrock.api.model.SneakingInputState;

import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PlayerAuthInputData;

import java.util.EnumSet;
import java.util.Set;

public final class PlayerPredictionStorage implements StorableObject {

    private static final int DEFAULT_HISTORY_SIZE = 512;
    private long[] inputTicks = new long[DEFAULT_HISTORY_SIZE];
    private long[] clientFrames = new long[DEFAULT_HISTORY_SIZE];
    private int movementSyncTicks;
    private int historyIndex;
    private int historyCount;
    private PlayerPrediction pending;
    private long lastFrame = -1;
    private long inputTick;
    private long inputFrame = -1;
    private PlayerPosture posture = PlayerPosture.STANDING;
    private boolean serverCrawling;
    private final Set<PlayerAuthInputData> unsentPostureTransitions = EnumSet.noneOf(PlayerAuthInputData.class);
    private final SneakingInputState sneakingInput = new SneakingInputState();

    public SneakingInputState sneakingInput() {
        return this.sneakingInput;
    }

    public void record(final PlayerPrediction prediction) {
        // Frame identities advance for the connection lifetime, including stationary ticks.
        // Keep the watermark after consumption or a position mismatch so a replay cannot
        // bind old physics to a later auth-input tick.
        if (prediction.frameId() <= this.lastFrame) {
            return;
        }
        this.lastFrame = prediction.frameId();
        this.pending = prediction;
        if (prediction.replayed()) {
            this.requestMovementSync();
        }
    }

    /** Discard unconsumed physics after an authoritative position change without reusing its frame identity. */
    public void discardPending() {
        this.pending = null;
    }

    /** Consume the shared physical frame before validating the player or controlled vehicle position. */
    public PlayerPrediction take() {
        final PlayerPrediction prediction = this.pending;
        this.pending = null;
        return prediction;
    }

    /** START_GAME supplies the native history limit; the client bounds it to 1..1000 frames. */
    public void configureHistory(final int capacity) {
        final int size = Math.clamp(capacity, 1, 1000);
        this.inputTicks = new long[size];
        this.clientFrames = new long[size];
        this.clearHistory();
    }

    /** Direct Java teleports discard the add-on's replay snapshots, but frame IDs keep advancing. */
    public void clearHistory() {
        this.movementSyncTicks = 0;
        this.historyIndex = 0;
        this.historyCount = 0;
        this.inputTick = 0;
        this.inputFrame = -1;
        this.discardPending();
    }

    public void requestMovementSync() {
        if (this.movementSyncTicks == 0) {
            this.movementSyncTicks = 200;
        }
    }

    /** The native countdown runs once per second. The snapshot precedes the next input after tick 20n + 2. */
    public boolean movementSyncDue(final int tick) {
        if (this.movementSyncTicks == 0 || tick % 20 != 3) {
            return false;
        }
        this.movementSyncTicks -= 20;
        return this.movementSyncTicks == 0;
    }

    /** Record an emitted input tick and invalidate its clock binding when no matching frame exists. */
    public void remember(final long inputTick, final PlayerPrediction prediction) {
        // Native capture starts a new history on a clock discontinuity. Unsigned wrap is contiguous.
        if (this.historyCount != 0 && inputTick != this.inputTick + 1) {
            this.historyIndex = 0;
            this.historyCount = 0;
        }
        this.inputTick = inputTick;
        this.inputFrame = prediction == null ? -1 : prediction.frameId();
        this.inputTicks[this.historyIndex] = inputTick;
        this.clientFrames[this.historyIndex] = this.inputFrame;
        this.historyIndex = (this.historyIndex + 1) % this.inputTicks.length;
        this.historyCount = Math.min(this.historyCount + 1, this.inputTicks.length);
    }

    /** Native lookup requires a retained input and rejects zero and older unsigned clocks. */
    public boolean acceptsCorrectionTick(final long tick) {
        if (tick == 0 || this.historyCount == 0) {
            return false;
        }
        final int oldest = (this.historyIndex - this.historyCount + this.inputTicks.length) % this.inputTicks.length;
        return Long.compareUnsigned(tick, this.inputTicks[oldest]) >= 0;
    }

    /** Bind a server tick to retained input frames, or return null when native history no longer holds it. */
    public PlayerModeTiming timing(final long tick) {
        if (this.inputFrame < 0 || !this.acceptsCorrectionTick(tick)) {
            return null;
        }
        return new PlayerModeTiming(tick, this.inputTick, this.inputFrame, this.oldestInputTick(), this.clientFrame(tick), this.clientFrame(tick + 1));
    }

    /** SetActorData clamps expired clocks but only rewinds across two retained, ordered inputs. */
    public PlayerModeTiming metadataTiming(final long tick) {
        if (tick == 0 || this.historyCount < 2 || Long.compareUnsigned(tick, this.inputTick) >= 0) {
            return null;
        }
        final long oldest = this.oldestInputTick();
        final var timing = this.timing(Long.compareUnsigned(tick, oldest) < 0 ? oldest : tick);
        return timing != null && timing.sourceFrame() >= 0 && timing.followingFrame() > timing.sourceFrame() ? timing : null;
    }

    public long inputTick() {
        return this.inputTick;
    }

    public long oldestInputTick() {
        return this.historyCount == 0 ? 0 : this.inputTicks[(this.historyIndex - this.historyCount + this.inputTicks.length) % this.inputTicks.length];
    }

    public long inputFrame() {
        return this.inputFrame;
    }

    public long clientFrame(final long inputTick) {
        for (int offset = 1; offset <= this.historyCount; offset++) {
            final int index = (this.historyIndex - offset + this.inputTicks.length) % this.inputTicks.length;
            if (this.inputTicks[index] == inputTick) {
                return this.clientFrames[index];
            }
        }
        return -1;
    }

    public PlayerPosture posture() {
        return this.posture;
    }

    /** Returns this sent tick's posture edges together with the edges of earlier ticks that sent no input. */
    public Set<PlayerAuthInputData> postureTransitions(final PlayerPrediction prediction) {
        this.deferPostureTransitions(prediction);
        final Set<PlayerAuthInputData> transitions = EnumSet.copyOf(this.unsentPostureTransitions);
        this.unsentPostureTransitions.clear();
        return transitions;
    }

    /**
     * Native posture evaluation ORs its edges into a pending set and keeps running for the dead player, which sends no
     * PlayerAuthInput. The first input after respawn reports every edge since the last sent input.
     * <p>
     * The native posture callback (0x14b313690) compares against the actor's CRAWLING flag, which a server SetActorData
     * also writes. When the frame reports a changed server flag, it replaces the previous crawling state, so a crawl that
     * the server applied first sends no StartCrawling.
     */
    public void deferPostureTransitions(final PlayerPrediction prediction) {
        if (prediction.serverCrawling() != this.serverCrawling) {
            this.serverCrawling = prediction.serverCrawling();
            this.posture = new PlayerPosture(this.posture.swimming(), this.serverCrawling, this.posture.sneaking());
        }
        final PlayerPosture posture = prediction.posture();
        if (this.posture.swimming() != posture.swimming()) {
            this.unsentPostureTransitions.add(posture.swimming() ? PlayerAuthInputData.StartSwimming : PlayerAuthInputData.StopSwimming);
        }
        if (this.posture.crawling() != posture.crawling()) {
            this.unsentPostureTransitions.add(posture.crawling() ? PlayerAuthInputData.StartCrawling : PlayerAuthInputData.StopCrawling);
        }
        this.posture = posture;
    }

}
