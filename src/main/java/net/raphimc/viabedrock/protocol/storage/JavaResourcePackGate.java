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

import java.util.UUID;

/** Keeps Java in configuration until it reported the result for the converted base and its block supplement. */
public final class JavaResourcePackGate implements StorableObject {

    private final Completion completion;
    private UUID base;
    private UUID supplement;
    private Boolean baseLoaded;
    private Boolean supplementLoaded;
    private boolean completed;

    public JavaResourcePackGate(final Completion completion) {
        this.completion = completion;
    }

    /** A null supplement means the join has no custom block models to wait for. */
    public void expect(final UUID base, final UUID supplement) {
        this.base = base;
        this.supplement = supplement;
    }

    /** Records Java's final result for one expected pack. Returns false for any other pack or a repeated report. */
    public boolean complete(final UUID id, final boolean loaded) {
        if (this.completed || this.base == null) {
            return false;
        }
        if (id.equals(this.base) && this.baseLoaded == null) {
            this.baseLoaded = loaded;
        } else if (id.equals(this.supplement) && this.supplementLoaded == null) {
            this.supplementLoaded = loaded;
        } else {
            return false;
        }
        if (this.baseLoaded != null && (this.supplement == null || this.supplementLoaded != null)) {
            this.completed = true;
            this.completion.complete(this.baseLoaded, this.baseLoaded && (this.supplement == null || this.supplementLoaded));
        }
        return true;
    }

    @FunctionalInterface
    public interface Completion {

        void complete(boolean baseLoaded, boolean blocksLoaded);

    }

}
