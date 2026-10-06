/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StorableObject;
import net.raphimc.viabedrock.api.model.PlayerPrediction;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PlayerAuthInputData;
import net.raphimc.viabedrock.protocol.model.Position3f;

public final class PlayerPredictionStorage implements StorableObject {

    private PlayerPrediction pending;
    private boolean swimming;

    public void record(final PlayerPrediction prediction) {
        this.pending = prediction;
    }

    public PlayerPrediction take(final Position3f position) {
        final PlayerPrediction prediction = this.pending;
        this.pending = null;
        return prediction != null && prediction.matches(position) ? prediction : null;
    }

    public PlayerAuthInputData swimmingTransition(final boolean swimming) {
        if (this.swimming == swimming) {
            return null;
        }
        this.swimming = swimming;
        return swimming ? PlayerAuthInputData.StartSwimming : PlayerAuthInputData.StopSwimming;
    }

}
