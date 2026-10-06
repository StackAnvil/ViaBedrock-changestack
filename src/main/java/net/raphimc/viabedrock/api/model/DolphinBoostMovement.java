/*
 * This file is part of ViaBedrock - https://github.com/ViaVersionAddons/ViaBedrock
 * Copyright (C) 2026 ViaVersion and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model;

import net.raphimc.viabedrock.api.util.MathUtil;
import net.raphimc.viabedrock.protocol.model.Position3f;

/** Native 1.26.51 dolphin boost acceleration and water damping. */
public final class DolphinBoostMovement {

    public static float acceleration(final float underwaterSpeed, final int depthStrider) {
        final float efficiency = MathUtil.clamp(depthStrider, 0, 3) / 3F;
        // Boosted travel uses full enchantment efficiency even when airborne.
        return underwaterSpeed * (efficiency * 0.3F + 0.7F) * 2F;
    }

    public static Position3f damp(final Position3f motion, final boolean sprinting, final float waterSlowdown) {
        // An active boost bypasses the ordinary Depth Strider drag interpolation.
        final float drag = sprinting ? 0.9F : waterSlowdown;
        return new Position3f(motion.x() * drag, motion.y() * 0.8F, motion.z() * drag);
    }

    private DolphinBoostMovement() {
    }

}
