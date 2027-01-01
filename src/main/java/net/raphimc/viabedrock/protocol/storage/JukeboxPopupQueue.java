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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StorableObject;

import java.util.ArrayDeque;
import java.util.Deque;

public final class JukeboxPopupQueue implements StorableObject {

    // Bound a server-controlled backlog independently of the notification history.
    private static final int MAX_PENDING = 1024;
    private final Deque<String> pending = new ArrayDeque<>();
    private float elapsed = 3F;

    public void reset() {
        this.pending.clear();
        this.elapsed = 0;
    }

    public void enqueue(final String text) {
        if (this.pending.size() < MAX_PENDING && text.length() <= 65536) {
            this.pending.addLast(text);
        }
    }

    public String tick() {
        // Match the native float accumulation. It first reaches 3 seconds on the 61st tick.
        if (this.elapsed < 3F) {
            this.elapsed += 0.05F;
        }
        if (this.elapsed < 3F || this.pending.isEmpty()) {
            return null;
        }
        this.elapsed = 0;
        return this.pending.removeFirst();
    }

}
