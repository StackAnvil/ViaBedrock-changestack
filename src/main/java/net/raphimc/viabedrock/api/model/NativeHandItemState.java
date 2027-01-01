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

/** Native equip height and retained-item update for one simulation tick. */
public record NativeHandItemState(float previousHeight, float height, boolean replaceItem) {

    public static NativeHandItemState advance(final float height, final Replacement replacement) {
        final float delta = (replacement == Replacement.ANIMATE ? 0F : 1F) - height;
        // Native MAXSS selects the lower bound for an unordered delta.
        final float step = delta > 0.4F ? 0.4F : delta > -0.4F ? delta : -0.4F;
        final float nextHeight = height + step;
        return new NativeHandItemState(height, nextHeight, replaces(nextHeight, replacement));
    }

    public static boolean replaces(final float height, final Replacement replacement) {
        return replacement == Replacement.UPDATE || height <= 0.1F;
    }

    public enum Replacement {
        RETAIN,
        UPDATE,
        ANIMATE
    }

}
