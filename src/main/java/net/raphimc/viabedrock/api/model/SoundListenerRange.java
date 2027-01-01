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

import net.raphimc.viabedrock.protocol.model.Position3f;

/** Native float listener admission shared by server requests and local sound emitters. */
public final class SoundListenerRange {

    private SoundListenerRange() {
    }

    public static boolean passes(final Position3f source, final Position3f listener, final float volume) {
        final float x = source.x() - listener.x();
        final float y = source.y() - listener.y();
        final float z = source.z() - listener.z();
        final float radius = 16F * (volume > 1F ? volume : 1F);
        return radius * radius > z * z + (y * y + x * x);
    }

}
