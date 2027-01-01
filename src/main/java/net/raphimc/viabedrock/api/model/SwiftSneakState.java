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

/** Native SwiftSneakEnchantComponent retains its initial level until unequipped or replaced by an unenchanted item. */
public final class SwiftSneakState {

    private int level;

    public void update(final int equippedLevel) {
        if (equippedLevel <= 0) {
            this.level = 0;
        } else if (this.level == 0) {
            this.level = equippedLevel;
        }
    }

    public void restore(final int level) {
        if (level < 0) {
            throw new IllegalArgumentException("Negative Swift Sneak level");
        }
        this.level = level;
    }

    public int level() {
        return this.level;
    }

}
