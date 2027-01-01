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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.LongSupplier;

/** The connected client's advertised wheel and local playback state. */
public final class EmoteStorage implements StorableObject {

    private final LongSupplier clock;
    private final Set<UUID> advertised = new HashSet<>();
    private Set<UUID> available = Set.of();
    private boolean active;
    private long started;
    private long duration;

    public EmoteStorage() {
        this(System::nanoTime);
    }

    EmoteStorage(final LongSupplier clock) {
        this.clock = clock;
    }

    public void available(final List<UUID> emotes) {
        this.available = Set.copyOf(emotes);
    }

    public boolean advertised(final UUID emote) {
        return this.advertised.contains(emote);
    }

    public void markAdvertised(final List<UUID> emotes) {
        this.advertised.addAll(emotes);
    }

    public boolean contains(final UUID emote) {
        return this.available.contains(emote);
    }

    public void play(final long ticks) {
        this.active = true;
        this.started = this.clock.getAsLong();
        this.duration = ticks * 50_000_000L;
    }

    public void stop() {
        this.active = false;
    }

    public boolean isEmoting() {
        return this.active && (this.duration == 0 || this.clock.getAsLong() - this.started < this.duration);
    }

}
