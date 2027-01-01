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

import net.pistonmaster.stackanvil.particles.ParticleTimeline;

import net.pistonmaster.stackanvil.particles.ParticleTimeline.Timed;

import net.pistonmaster.stackanvil.particles.EmitterClock;

import com.google.gson.JsonObject;
import com.viaversion.viafabricplus.bedrock.json.GsonTrees;
import net.pistonmaster.cubeconverter.particle.ParticleEvents;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** Event times retain native float-to-nanosecond conversion and half-open update intervals. */
record BedrockParticleLifetimeEvents(List<String> creation, List<String> expiration, List<Timed> timeline) {

    static void validate(final JsonObject value, final Set<String> fields) throws IOException {
        for (final String field : value.keySet()) {
            if (!fields.contains(field)) {
                throw new IOException("Unsupported particle lifetime event field: " + field);
            }
        }
        if (value.has("timeline") && !value.get("timeline").isJsonObject()) {
            throw new IOException("Invalid particle event timeline");
        }
    }

    static BedrockParticleLifetimeEvents read(final JsonObject value) throws IOException {
        validate(value, Set.of("creation_event", "expiration_event", "timeline"));
        try {
            final var events = ParticleEvents.LIFETIME.decode(GsonTrees.toViaVersion(value), "particle_lifetime_events");
            // Only particle timelines use lexical key order. Emitters use ordered float keys.
            final var ordered = new ArrayList<>(events.timeline());
            ordered.sort(Comparator.comparing(ParticleEvents.Timed::key));
            return from(new ParticleEvents.Lifetime(events.creation(), events.expiration(), ordered));
        } catch (final RuntimeException invalid) {
            throw new IOException("Invalid particle lifetime events", invalid);
        }
    }

    static BedrockParticleLifetimeEvents from(final ParticleEvents.Lifetime events) {
        final var times = events.timeline().stream()
                .map(event -> new Timed(EmitterClock.duration(event.seconds()), event.names()))
                .toList();
        return new BedrockParticleLifetimeEvents(events.creation(), events.expiration(), times);
    }

    void advance(final long previous, final long current, final Consumer<List<String>> sink) {
        new ParticleTimeline(this.timeline).advance(previous, current, sink);
    }

}
