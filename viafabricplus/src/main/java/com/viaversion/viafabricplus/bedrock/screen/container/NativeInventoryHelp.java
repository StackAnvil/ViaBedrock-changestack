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

import com.viaversion.viaversion.libs.gson.JsonObject;
import java.util.function.IntFunction;

/** A Help view retains its inventory owner while navigating authored topics. */
final class NativeInventoryHelp {

    private final IntFunction<JsonObject> resolver;
    private int topic = -1;
    private long revision;

    NativeInventoryHelp(final IntFunction<JsonObject> resolver) {
        this.resolver = resolver;
    }

    boolean active() {
        return this.topic >= 0;
    }

    long revision() {
        return this.revision;
    }

    void open(final int topic) {
        if (this.active()) {
            return;
        }
        this.resolver.apply(topic);
        this.topic = topic;
        this.revision++;
    }

    boolean close() {
        if (!this.active()) {
            return false;
        }
        this.topic = -1;
        this.revision++;
        return true;
    }

    void select(final int topic) {
        if (!this.active() || this.topic == topic) {
            return;
        }
        this.resolver.apply(topic);
        this.topic = topic;
        this.revision++;
    }

    JsonObject resolve() {
        if (!this.active()) {
            throw new IllegalStateException("Native Help is closed");
        }
        return this.resolver.apply(this.topic);
    }

}
