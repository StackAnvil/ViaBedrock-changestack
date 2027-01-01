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
package net.raphimc.viabedrock.api.model;

/**
 * A resolved HUD scene and its native lifetime. Frontends resolve it from {@link NativeHudInputs}; an empty scene
 * clears its kind.
 */
public record NativeHudMessage(String scene, boolean restart, int ticks) {

    /** Keep a factory instance until an authored animation destroys its controls. */
    public static final int ANIMATION_LIFETIME = -1;
    public static final int MAX_BYTES = 16 << 20;

    public NativeHudMessage {
        if (scene == null || scene.length() > MAX_BYTES || ticks < ANIMATION_LIFETIME || ticks > 216000) {
            throw new IllegalArgumentException("Invalid native HUD scene");
        }
    }

}
