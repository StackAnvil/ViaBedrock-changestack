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

import java.util.EnumSet;
import java.util.Set;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PlayerAuthInputData;
import net.raphimc.viabedrock.protocol.model.Position3f;

public final class PlayerPredictionStorage implements StorableObject {

    private PlayerPrediction pending;
    private PlayerPosture posture = PlayerPosture.STANDING;
    private final SneakingInputState sneakingInput = new SneakingInputState();

    public SneakingInputState sneakingInput() {
        return this.sneakingInput;
    }

    public void record(final PlayerPrediction prediction) {
        this.pending = prediction;
    }

    public PlayerPrediction take(final Position3f position) {
        final PlayerPrediction prediction = this.pending;
        this.pending = null;
        return prediction != null && prediction.matches(position) ? prediction : null;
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
