/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model;

/** Retains the native SneakingComponent between input calculation and posture application. */
public final class SneakingInputState {

    private final SwiftSneakState swiftSneak = new SwiftSneakState();
    private float scale = 0.3F;

    public float advance(final PlayerPosture posture, final int equippedLevel) {
        this.swiftSneak.update(equippedLevel);
        final float inputScale = this.scale;
        this.scale = posture.sneakingInputScale(this.swiftSneak.level());
        return inputScale;
    }

}
