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
package com.viaversion.viafabricplus.bedrock.hud;

import net.raphimc.viabedrock.api.model.LocatorBarSnapshot;

/** A queued snapshot belongs to one connection generation, including same-object reconnects. */
final class LocatorBarSession {

    final LocatorBarMotion motion = new LocatorBarMotion();
    private volatile long generation;
    private LocatorBarSnapshot snapshot;

    long generation() {
        return this.generation;
    }

    boolean accept(final long receivedGeneration, final LocatorBarSnapshot snapshot) {
        if (receivedGeneration != this.generation) {
            return false;
        }
        this.motion.retain(snapshot.waypoints().keySet());
        this.snapshot = snapshot;
        return true;
    }

    LocatorBarSnapshot snapshot() {
        return this.snapshot;
    }

    void clear() {
        this.generation++;
        this.snapshot = null;
        this.motion.clear();
    }

}
