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
package com.viaversion.viafabricplus.bedrock.appearance;

import com.google.gson.JsonObject;
import com.viaversion.viafabricplus.bedrock.json.GsonTrees;
import net.pistonmaster.cubeconverter.particle.ParticleEvents;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** Emitter lifecycle and distance events use the same cached world position and velocity. */
record BedrockEmitterEvents(BedrockParticleLifetimeEvents lifetime, ParticleEvents.Emitter events) {

    static BedrockEmitterEvents read(final JsonObject value) throws IOException {
        BedrockParticleLifetimeEvents.validate(value, Set.of("creation_event", "expiration_event", "timeline",
                "travel_distance_events", "looping_travel_distance_events"));
        try {
            final var events = ParticleEvents.EMITTER.decode(GsonTrees.toViaVersion(value), "emitter_lifetime_events");
            return new BedrockEmitterEvents(BedrockParticleLifetimeEvents.from(events.lifetime()), events);
        } catch (final RuntimeException invalid) {
            throw new IOException("Invalid emitter lifetime events", invalid);
        }
    }

    void travel(final float previous, final float current, final boolean expired, final Consumer<List<String>> sink) {
        this.events.travel(previous, current, expired, sink);
    }

}
