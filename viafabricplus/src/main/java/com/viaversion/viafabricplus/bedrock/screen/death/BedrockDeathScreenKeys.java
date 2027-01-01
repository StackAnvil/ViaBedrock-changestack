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
package com.viaversion.viafabricplus.bedrock.screen.death;

/**
 * Native 1.26.60.5 releases held buttons for the death screen, and a key held through respawn does not act until it is
 * pressed again. Java restores physically held keys when the game takes the mouse back after a screen.
 */
public final class BedrockDeathScreenKeys {

    private static boolean released;

    private BedrockDeathScreenKeys() {
    }

    /** Records that a Bedrock death screen left the foreground. */
    public static void closed() {
        released = true;
    }

    /** True if this mouse grab may restore physically held keys. Only the grab after a death screen skips it. */
    public static boolean restoresHeldKeys() {
        final boolean restore = !released;
        released = false;
        return restore;
    }

}
