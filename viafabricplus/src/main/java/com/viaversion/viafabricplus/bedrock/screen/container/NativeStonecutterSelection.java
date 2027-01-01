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
package com.viaversion.viafabricplus.bedrock.screen.container;

/**
 * The native stonecutter's recipe selection. A native 1.26.60.5 stonecutter selects the first recipe whenever its input
 * changes, shows that recipe's result, and reports index 0 to the server with {@code StonecutterSetRecipePacket}. Java's
 * stonecutter clears its selection on a new input, so the screen chooses the first option again through Java's button.
 */
public final class NativeStonecutterSelection {

    private NativeStonecutterSelection() {
    }

    /** The Java button that restores the native selection, or -1 when Java already holds one or nothing is offered. */
    public static int button(final int javaSelected, final int options) {
        return javaSelected < 0 && options > 0 ? 0 : -1;
    }

}
