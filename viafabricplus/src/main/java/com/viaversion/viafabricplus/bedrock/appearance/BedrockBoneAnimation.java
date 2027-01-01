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

import net.pistonmaster.stackanvil.animation.AnimationLayers;

import net.pistonmaster.stackanvil.animation.PlaybackClock;

import net.pistonmaster.cubeconverter.animation.BonePose;
import com.google.gson.JsonPrimitive;
import net.pistonmaster.cubeconverter.animation.AnimationClip;
import net.pistonmaster.cubeconverter.animation.AnimationTiming;
import net.pistonmaster.cubeconverter.animation.BoneTrack;
import net.pistonmaster.cubeconverter.animation.ChannelSampler;
import net.pistonmaster.cubeconverter.animation.Expression;
import net.pistonmaster.cubeconverter.codec.JsonDecoder;
import com.google.gson.JsonObject;

import java.io.IOException;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.pistonmaster.cubeconverter.molang.MoLangEngine;
import net.pistonmaster.cubeconverter.molang.parser.ParseException;

/** Immutable animation tracks with a separate Molang environment for each playback. */
public final class BedrockBoneAnimation {

    private static final JsonDecoder<AnimationClip> CLIP = AnimationClip.decoder(new AnimationClip.Limits(256, 4096, 4096, 600));
    private static final Vector ZERO = new Vector(0, 0, 0);
    private static final Vector ONE = new Vector(1, 1, 1);

    private final float length;
    private final boolean loop;
    private final boolean holdLastFrame;
    private final boolean overridePose;
    private final Map<String, Bone> bones;
    private final BedrockMolang.Program blendWeight;
    private final BedrockMolang.Program timeUpdate;
    private final BedrockMolang.Program startDelay;
    private final BedrockMolang.Program loopDelay;
    private final List<TimelineEntry> timeline;
    private final List<BedrockAnimationSound> sounds;
    private final List<BedrockAnimationParticle> particles;

    private BedrockBoneAnimation(
            final float length,
            final boolean loop,
            final boolean holdLastFrame,
            final boolean overridePose,
            final Map<String, Bone> bones,
            final BedrockMolang.Program blendWeight,
            final BedrockMolang.Program timeUpdate,
            final BedrockMolang.Program startDelay,
            final BedrockMolang.Program loopDelay,
            final List<TimelineEntry> timeline,
            final List<BedrockAnimationSound> sounds,
            final List<BedrockAnimationParticle> particles) {
        this.length = length;
        this.loop = loop;
        this.holdLastFrame = holdLastFrame;
        this.overridePose = overridePose;
        this.bones = bones;
        this.blendWeight = blendWeight;
        this.timeUpdate = timeUpdate;
        this.startDelay = startDelay;
        this.loopDelay = loopDelay;
        this.timeline = timeline;
        this.sounds = sounds;
        this.particles = particles;
    }

    public float length() {
        return this.length;
    }

    public boolean loop() {
        return this.loop;
    }

    public boolean holdLastFrame() {
        return this.holdLastFrame;
    }

    public boolean overridePose() {
        return this.overridePose;
    }

    public static BedrockBoneAnimation parse(final JsonObject animation) throws IOException {
        try {
            final var clip = CLIP.decode(AnimationInput.document(animation), "animation");
            final var timing = clip.timing();
            final float length = timing.duration() == null && clip.length() == 0 ? 1 : clip.length();
            if (length <= 0) {
                throw new IOException("Invalid animation length");
            }
            final Map<String, Bone> bones = new LinkedHashMap<>();
            for (final var entry : clip.bones().entrySet()) {
                final var bone = entry.getValue();
                bones.put(entry.getKey(), new Bone(new Channel(bone.position()), new Channel(bone.rotation()),
                        new Channel(bone.scale()), bone.entityRelative()));
            }
            final List<TimelineEntry> timeline = new ArrayList<>();
            for (final var script : clip.events().scripts()) {
                TimelineEntry.add(timeline, script.time(), new JsonPrimitive(script.source()));
            }
            return new BedrockBoneAnimation(length, timing.loop() == AnimationTiming.Loop.REPEAT,
                    timing.loop() == AnimationTiming.Loop.HOLD, timing.overridePrevious(), Map.copyOf(bones),
                    AnimationInput.compile(timing.weight()),
                    timing.timeUpdate() == null ? null : AnimationInput.compile(timing.timeUpdate()),
                    AnimationInput.compile(timing.startDelay()), AnimationInput.compile(timing.loopDelay()),
                    List.copyOf(timeline), BedrockAnimationSound.from(clip.events()), BedrockAnimationParticle.from(clip.events()));
        } catch (final RuntimeException e) {
            throw new IOException("Invalid Bedrock bone animation", e);
        }
    }

    public Playback playback() {
        return new Playback(new BedrockMolang());
    }

    Playback playback(final BedrockMolang molang) {
        return new Playback(molang);
    }

    void compose(
            final Map<String, Transform> pose,
            final Map<String, Transform> sampled,
            final float weight) {
        sampled.forEach(
                (name, transform) -> {
                    final Transform previous =
                            pose.getOrDefault(name, new Transform(ZERO, ZERO, ONE, false));
                    final Transform base =
                            this.overridePose ? new Transform(ZERO, ZERO, ONE, false) : previous;
                    pose.put(name, Transform.from(base.pose().compose(
                            transform.position.joml(), transform.rotation.joml(), transform.scale.joml(),
                            transform.entityRelativeRotation, weight)));
                });
    }

    static void blendStates(
            final Map<String, Transform> pose,
            final Map<String, Transform> before,
            final Map<String, Transform> after,
            final float fraction) {
        AnimationLayers.blend(pose, before, after, new Transform(ZERO, ZERO, ONE, false), fraction,
                (base, old, next, amount) -> Transform.from(base.pose().blend(old.pose(), next.pose(), ZERO.joml(), amount)));
    }

    private record TimelineEntry(float time, BedrockMolang.Program script) {
        private static void add(final List<TimelineEntry> entries, final float time, final JsonPrimitive script)
                throws IOException {
            final BedrockMolang.Program program;
            try {
                program = BedrockMolang.Program.parse(script, 0);
            } catch (final ParseException _) {
                // Native keeps the animation and other timeline scripts after a syntax error.
                entries.add(new TimelineEntry(time, new BedrockMolang.Program(0, null)));
                return;
            }
            entries.add(new TimelineEntry(time, program));
        }
    }

    // Preserve the client delay boundaries captured by BedrockBoneAnimationTest.
    // Its persistent completion flag changes when loop_delay runs after the first wrap.
    public final class Playback {
        private final BedrockMolang molang;
        private final PlaybackClock playbackClock = new PlaybackClock(BedrockBoneAnimation.this.length, BedrockBoneAnimation.this.loop, BedrockBoneAnimation.this.holdLastFrame);
        private Map<String, Transform> pose = Map.of();

        private Playback(final BedrockMolang molang) {
            this.molang = molang;
        }

        /** Creates independent clocks and variables for another render perspective. */
        public Playback fork() {
            return BedrockBoneAnimation.this.playback();
        }

        /** Whether this playback has reached its end at least once, including a loop. */
        public boolean completed() {
            return this.playbackClock.completed();
        }

        /** A stopped track contributes no pose; held tracks retain their final frame. */
        public boolean stopped() {
            return this.playbackClock.stopped();
        }

        public Map<String, Transform> sample(final float elapsed, final Map<String, ?> queries) {
            return this.sample(elapsed, queries, Map.of());
        }

        public Map<String, Transform> sample(
                final float elapsed, final Map<String, ?> queries,
                final boolean eventsEnabled, final Consumer<BedrockAnimationSound> sounds) {
            return this.sample(elapsed, queries, Map.of(), eventsEnabled, sounds);
        }

        Map<String, Transform> sample(
                final float elapsed,
                final Map<String, ?> queries,
                final Map<String, Transform> currentPose) {
            return this.sample(elapsed, queries, currentPose, true, null);
        }

        public Map<String, Transform> sample(
                final float elapsed, final Map<String, ?> queries, final boolean eventsEnabled,
                final Consumer<BedrockAnimationSound> soundOutput,
                final Consumer<BedrockAnimationParticle.Cue> particleOutput) {
            return this.sample(elapsed, queries, Map.of(), eventsEnabled, soundOutput, particleOutput);
        }

        Map<String, Transform> sample(
                final float elapsed, final Map<String, ?> queries,
                final Map<String, Transform> currentPose, final boolean eventsEnabled,
                final Consumer<BedrockAnimationSound> soundOutput) {
            return this.sample(elapsed, queries, currentPose, eventsEnabled, soundOutput, null);
        }

        Map<String, Transform> sample(
                final float elapsed, final Map<String, ?> queries,
                final Map<String, Transform> currentPose, final boolean eventsEnabled,
                final Consumer<BedrockAnimationSound> soundOutput,
                final Consumer<BedrockAnimationParticle.Cue> particleOutput) {
            if (!Float.isFinite(elapsed)) {
                return Map.of();
            }
            final float time = Math.max(0, elapsed);
            float delta = this.playbackClock.begin(time);
            if (Float.isNaN(delta)) {
                return this.pose;
            }
            this.pose = Map.of();
            this.molang.queries(queries, this.playbackClock.time(), time, delta);
            final float weight = Math.clamp(this.molang.evaluate(BedrockBoneAnimation.this.blendWeight, 1), 0, 1);
            if (weight < Math.ulp(1F)) {
                return this.pose;
            }
            delta = this.playbackClock.activeDelta(delta, () -> this.molang.evaluate(BedrockBoneAnimation.this.startDelay, 0));
            if (Float.isNaN(delta)) {
                return this.pose;
            }
            this.molang.queries(queries, this.playbackClock.time(), time, delta);
            this.playbackClock.advance(this.molang.evaluate(BedrockBoneAnimation.this.timeUpdate, this.playbackClock.time() + delta), () -> this.molang.evaluate(BedrockBoneAnimation.this.loopDelay, 0));
            if (this.stopped()) {
                return this.pose;
            }
            this.molang.queries(queries, this.playbackClock.time(), time, delta);
            final Map<String, Transform> result = new LinkedHashMap<>();
            BedrockBoneAnimation.this.bones.forEach(
                    (name, bone) -> {
                        final Transform current =
                                BedrockBoneAnimation.this.overridePose
                                        ? new Transform(ZERO, ZERO, ONE, false)
                                        : currentPose.getOrDefault(
                                                name, new Transform(ZERO, ZERO, ONE, false));
                        result.put(
                                name,
                                new Transform(
                                        bone.position()
                                                .sample(this.playbackClock.time(), this.molang, current.position())
                                                .blend(ZERO, weight),
                                        bone.rotation()
                                                .sample(this.playbackClock.time(), this.molang, current.rotation())
                                                .blend(ZERO, weight),
                                        bone.scale()
                                                .sample(this.playbackClock.time(), this.molang, current.scale())
                                                .blend(ONE, weight),
                                        bone.entityRelativeRotation));
                    });
            this.pose = Collections.unmodifiableMap(result);
            if (eventsEnabled) {
                if (particleOutput != null) {
                    for (final BedrockAnimationParticle particle : BedrockBoneAnimation.this.particles) {
                        if (this.playbackClock.crosses(particle.time())) {
                            particleOutput.accept(new BedrockAnimationParticle.Cue(particle, this.molang.copy()));
                        }
                    }
                }
                if (soundOutput != null) {
                    for (final BedrockAnimationSound sound : BedrockBoneAnimation.this.sounds) {
                        if (this.playbackClock.crosses(sound.time())) {
                            soundOutput.accept(sound);
                        }
                    }
                }
                for (final TimelineEntry entry : BedrockBoneAnimation.this.timeline) {
                    if (this.playbackClock.crosses(entry.time)) {
                        this.molang.evaluate(entry.script, 0);
                    }
                }
            }
            this.playbackClock.finishEvents();
            return this.pose;
        }
    }

    public record Transform(Vector position, Vector rotation, Vector scale, boolean entityRelativeRotation) {
        private BonePose pose() {
            return new BonePose().set(this.position.joml(), this.rotation.joml(), this.scale.joml(), this.entityRelativeRotation);
        }

        private static Transform from(final BonePose pose) {
            return new Transform(Vector.from(pose.position()), Vector.from(pose.rotation()),
                    Vector.from(pose.scale()), pose.entityRelative());
        }
    }

    public record Vector(float x, float y, float z) {
        private Vector3f joml() {
            return new Vector3f(this.x, this.y, this.z);
        }

        private static Vector from(final Vector3fc value) {
            return new Vector(value.x(), value.y(), value.z());
        }

        private Vector blend(final Vector base, final float weight) {
            return new Vector(
                    base.x + (this.x - base.x) * weight,
                    base.y + (this.y - base.y) * weight,
                    base.z + (this.z - base.z) * weight);
        }

    }

    private record Bone(Channel position, Channel rotation, Channel scale, boolean entityRelativeRotation) {
    }

    private static final class Channel {
        private final BoneTrack.Channel track;
        private final Map<Expression, BedrockMolang.Program> programs = new HashMap<>();

        private Channel(final BoneTrack.Channel track) throws IOException {
            this.track = track;
            for (final var frame : track.frames()) {
                this.compile(frame.pre());
                if (frame.pre() != frame.post()) {
                    this.compile(frame.post());
                }
            }
        }

        private void compile(final BoneTrack.Value value) throws IOException {
            if (value instanceof BoneTrack.Components vector) {
                this.compile(vector.x());
                this.compile(vector.y());
                this.compile(vector.z());
            } else if (value instanceof BoneTrack.Rotations rotations) {
                for (final var step : rotations.steps()) {
                    this.compile(step.angle());
                }
            }
        }

        private void compile(final Expression value) throws IOException {
            if (value instanceof Expression.Script && !this.programs.containsKey(value)) {
                this.programs.put(value, AnimationInput.compile(value));
            }
        }

        private Vector sample(final float time, final BedrockMolang molang, final Vector current) {
            final var result = ChannelSampler.sample(this.track, time, new Vector3f(current.x, current.y, current.z),
                    (expression, component, fraction) -> {
                        molang.keyFrameLerpTime(fraction);
                        return expression instanceof Expression.Constant constant ? constant.value()
                                : molang.evaluate(this.programs.get(expression), component);
                    },
                    script -> {
                        final var program = this.programs.get(script);
                        return program.expressions() == null || MoLangEngine.isConstantNumber(program.expressions())
                                ? molang.evaluate(program, 0)
                                : Float.NaN;
                    });
            return new Vector(result.x, result.y, result.z);
        }
    }

}
