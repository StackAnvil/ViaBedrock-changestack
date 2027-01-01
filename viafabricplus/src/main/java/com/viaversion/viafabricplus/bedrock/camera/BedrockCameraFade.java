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
package com.viaversion.viafabricplus.bedrock.camera;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.pistonmaster.stackanvil.camera.CameraFadeState;

public final class BedrockCameraFade {

    private static CameraFadeState state = CameraFadeState.EMPTY;
    private static long receivedAt;

    private BedrockCameraFade() {
    }

    public static void accept(final CameraFadeState snapshot) {
        state = snapshot;
        receivedAt = System.nanoTime();
    }

    public static CameraFadeState current() {
        return state;
    }

    public static void clear() {
        state = CameraFadeState.EMPTY;
        receivedAt = 0;
    }

    public static void extract(final GuiGraphicsExtractor graphics) {
        if (state.points().isEmpty()) {
            return;
        }
        final float elapsed = state.elapsed() + Math.max(0, (System.nanoTime() - receivedAt) / 1_000_000_000F);
        final float alpha = state.alpha(elapsed);
        if (alpha <= 0) {
            return;
        }
        final int color = channel(alpha) << 24 | channel(state.red()) << 16 | channel(state.green()) << 8 | channel(state.blue());
        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), color);
        graphics.nextStratum();
    }

    private static int channel(final float value) {
        return Math.round(Math.clamp(value, 0, 1) * 255);
    }

}
