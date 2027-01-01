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
package com.viaversion.viafabricplus.bedrock.inventory;

import com.viaversion.viafabricplus.bedrock.screen.BedrockCartographyScreen;
import com.viaversion.viafabricplus.bedrock.screen.container.BedrockNativeContainerScreen;
import net.minecraft.client.Minecraft;
import net.raphimc.viabedrock.api.model.CartographyState;

/** Initial state precedes OPEN_SCREEN, including an empty table on a ViaProxy connection. */
public final class BedrockCartographyContext {

    private static CartographyState pending;

    private BedrockCartographyContext() {
    }

    public static void accept(final CartographyState state) {
        final var current = Minecraft.getInstance().gui.screen();
        final var screen = current instanceof BedrockNativeContainerScreen nativeScreen ? nativeScreen.cartography() : current;
        if (screen instanceof BedrockCartographyScreen cartography
            && cartography.getMenu().containerId == state.windowId()) {
            cartography.accept(state);
        } else {
            pending = state;
        }
    }

    public static CartographyState take(final int windowId) {
        final CartographyState state = pending;
        pending = null;
        return state != null && state.windowId() == windowId ? state : null;
    }

    public static void clear() {
        pending = null;
    }

}
