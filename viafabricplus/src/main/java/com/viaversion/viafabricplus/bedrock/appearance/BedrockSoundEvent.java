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

import net.pistonmaster.cubeconverter.resource.WeightedSelection;

import net.pistonmaster.cubeconverter.resource.SoundDefinition;
import com.viaversion.viafabricplus.bedrock.json.GsonTrees;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.function.IntUnaryOperator;

/** Authored sound parameters and sample selection for Bedrock 1.26.51.1. */
record BedrockSoundEvent(
        String category,
        String subtitle,
        float minimumDistance,
        float maximumDistance,
        boolean legacyMaximumDistance,
        List<Sample> samples) {

    BedrockSoundEvent {
        samples = List.copyOf(samples);
    }

    static BedrockSoundEvent read(final JsonObject definition) throws IOException {
        try {
            return from(SoundDefinition.DECODER.decode(GsonTrees.toViaVersion(definition)));
        } catch (final RuntimeException invalid) {
            throw new IOException("Invalid sound definition", invalid);
        }
    }

    static BedrockSoundEvent from(final SoundDefinition sound) {
        return new BedrockSoundEvent(sound.category() == null ? "" : sound.category(),
                sound.subtitle() == null ? "" : sound.subtitle(),
                sound.minDistance() == null ? 0 : sound.minDistance(),
                sound.maxDistance() == null ? 0 : sound.maxDistance(), sound.legacyMaxDistance(),
                sound.samples().stream().map(sample -> new Sample(sample.name(), sample.volume(), sample.pitch(),
                        sample.weight(), sample.stream(), sample.positional(), sample.interruptible(), sample.concurrent())).toList());
    }

    /** Draw once from integer weights; an empty or zero-weight event has no request. */
    Selection select(
            final IntUnaryOperator random,
            final float volume,
            final float pitch,
            final boolean forceNonpositional) throws IOException {
        if (!Float.isFinite(volume) || !Float.isFinite(pitch)) {
            throw new IOException("Invalid Bedrock sound playback parameters");
        }
        final Sample sample;
        try {
            sample = WeightedSelection.select(this.samples, Sample::weight, random);
        } catch (final IllegalArgumentException invalid) {
            throw new IOException("Invalid Bedrock sound sample weights", invalid);
        }
        if (sample == null) {
            return null;
        }
        final float gain = volume * sample.volume;
        final float rate = pitch * sample.pitch;
        if (!Float.isFinite(gain) || !Float.isFinite(rate)) {
            throw new IOException("Bedrock sound playback parameters exceed the limit");
        }
        return new Selection(sample, gain, rate, sample.positional && !forceNonpositional);
    }

    /** Attached animation sounds look up their category exactly, then fall back to Effects. */
    <T> T group(final Map<String, T> categories, final T effects) {
        return categories.containsKey(this.category) ? categories.get(this.category) : effects;
    }

    /** Distance requests preserve positive-minimum rolloff and the legacy parent-only path. */
    Attenuation attenuation(final Rolloff current) {
        if (this.minimumDistance < 0 || this.maximumDistance < 0
                || this.minimumDistance == 0 && this.maximumDistance == 0) {
            return new Attenuation(Rolloff.INVERSE, 1, 10000, false);
        }
        if (this.minimumDistance > 0) {
            return new Attenuation(current, this.minimumDistance,
                    this.maximumDistance > 0 ? this.maximumDistance : 10000, false);
        }
        return new Attenuation(Rolloff.LINEAR, 0, this.maximumDistance, this.legacyMaximumDistance);
    }

    record Sample(
            String name, float volume, float pitch, int weight, boolean stream,
            boolean positional, boolean interruptible, boolean concurrent) {
    }

    record Selection(Sample sample, float volume, float pitch, boolean positional) {
    }

    enum Rolloff {

        INVERSE, LINEAR

    }

    record Attenuation(Rolloff rolloff, float minimum, float maximum, boolean parentOnly) {
    }

}
