/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StorableObject;
import net.raphimc.viabedrock.api.model.PlayerPrediction;
import net.raphimc.viabedrock.api.model.PlayerPosture;
import net.raphimc.viabedrock.api.model.SneakingInputState;

import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PlayerAuthInputData;
import net.raphimc.viabedrock.protocol.model.Position3f;

import java.util.EnumSet;
import java.util.Set;

public final class PlayerPredictionStorage implements StorableObject {

    private static final int HISTORY_SIZE = 512;
    private final long[] inputTicks = new long[HISTORY_SIZE];
    private final long[] clientFrames = new long[HISTORY_SIZE];
    private int historyIndex;
    private int historyCount;
    private PlayerPrediction pending;
    private long lastFrame = -1;
    private long inputTick;
    private long inputFrame = -1;
    private PlayerPosture posture = PlayerPosture.STANDING;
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
    }

    /** Discard unconsumed physics after an authoritative position change without reusing its frame identity. */
    public void discardPending() {
        this.pending = null;
    }

    public PlayerPrediction take(final Position3f position) {
        final PlayerPrediction prediction = this.pending;
        this.pending = null;
        return prediction != null && prediction.matches(position) ? prediction : null;
    }

    /** Record an emitted input tick and invalidate its clock binding when no matching frame exists. */
    public void remember(final long inputTick, final PlayerPrediction prediction) {
        this.inputTick = inputTick;
        this.inputFrame = prediction == null ? -1 : prediction.frameId();
        if (prediction == null) {
            return;
        }
        this.inputTicks[this.historyIndex] = inputTick;
        this.clientFrames[this.historyIndex] = prediction.frameId();
        this.historyIndex = (this.historyIndex + 1) % HISTORY_SIZE;
        this.historyCount = Math.min(this.historyCount + 1, HISTORY_SIZE);
    }

    public long inputTick() {
        return this.inputTick;
    }

    public long inputFrame() {
        return this.inputFrame;
    }

    public long clientFrame(final long inputTick) {
        for (int offset = 1; offset <= this.historyCount; offset++) {
            final int index = (this.historyIndex - offset + HISTORY_SIZE) % HISTORY_SIZE;
            if (this.inputTicks[index] == inputTick) {
                return this.clientFrames[index];
            }
        }
        return -1;
    }

    public PlayerPosture posture() {
        return this.posture;
    }

    public Set<PlayerAuthInputData> postureTransitions(final PlayerPosture posture) {
        final Set<PlayerAuthInputData> transitions = EnumSet.noneOf(PlayerAuthInputData.class);
        if (this.posture.swimming() != posture.swimming()) {
            transitions.add(posture.swimming() ? PlayerAuthInputData.StartSwimming : PlayerAuthInputData.StopSwimming);
        }
        if (this.posture.crawling() != posture.crawling()) {
            transitions.add(posture.crawling() ? PlayerAuthInputData.StartCrawling : PlayerAuthInputData.StopCrawling);
        }
        this.posture = posture;
        return transitions;
    }

}
