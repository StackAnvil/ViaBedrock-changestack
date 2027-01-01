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

import net.pistonmaster.stackanvil.camera.CameraTargetTracker;

import net.pistonmaster.stackanvil.camera.CameraPose;
import net.pistonmaster.stackanvil.camera.CameraSplinePlayback;
import net.pistonmaster.stackanvil.camera.CameraPose.Quaternion;
import net.pistonmaster.stackanvil.camera.CameraPose.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongFunction;

/** Maintains all free-camera instances independently of the active rendered perspective. */
public final class CameraTrackingRuntime {

    private final Map<Long, Instance> instances = new HashMap<>();
    private CameraTrackingState state;
    private CameraSplineState pendingSpline;
    private long appliedSpline = -1;
    private UUID lifetime;

    public void accept(final CameraSplineState next) {
        if (next.sequence() <= this.appliedSpline || this.pendingSpline != null && next.sequence() <= this.pendingSpline.sequence()
                || this.state != null && next.epoch() < this.state.epoch()) {
            return;
        }
        this.pendingSpline = next;
        this.applySpline();
    }

    private void applySpline() {
        if (this.state == null || this.pendingSpline == null || this.pendingSpline.epoch() != this.state.epoch() || this.pendingSpline.sequence() <= this.appliedSpline) {
            return;
        }
        final var program = this.pendingSpline.program();
        final var curve = program == null ? null : new CameraSplinePlayback.Curve(program.linear(), program.points());
        final Map<Instance, CameraSplinePlayback> replacements = new HashMap<>();
        try {
            for (final Instance instance : this.instances.values()) {
                replacements.put(instance, program == null ? null
                        : this.pendingSpline.live() && instance.spline != null ? instance.spline.replace(program, curve, this.pendingSpline.elapsed())
                        : new CameraSplinePlayback(program, curve, this.pendingSpline.elapsed()));
            }
        } catch (final IllegalArgumentException exception) {
            // Reject an incomplete or oversized composition without partially changing instances.
            this.appliedSpline = this.pendingSpline.sequence();
            this.pendingSpline = null;
            return;
        }
        replacements.forEach((instance, playback) -> {
            instance.spline = playback;
            if (playback == null) {
                instance.splineFrame = null;
            }
        });
        this.appliedSpline = this.pendingSpline.sequence();
        this.pendingSpline = null;
    }

    public void accept(final CameraTrackingState next) {
        if (this.state != null && next.sequence() <= this.state.sequence()) {
            return;
        }
        if (this.state == null || this.state.epoch() != next.epoch()) {
            this.instances.clear();
            if (this.pendingSpline != null && this.pendingSpline.epoch() < next.epoch()) {
                this.pendingSpline = null;
            }
        }
        final boolean newTarget = this.state == null || this.state.targetSequence() != next.targetSequence();
        if (newTarget) {
            this.lifetime = null;
        }
        final var ids = new HashSet<Long>();
        next.presets().forEach(p -> ids.add(p.id()));
        this.instances.keySet().retainAll(ids);
        for (final var preset : next.presets()) {
            final Instance instance = this.instances.computeIfAbsent(preset.id(), id -> new Instance(preset));
            if (!instance.preset.equals(preset)) {
                if (instance.tracker == null && (instance.preset.rotationSequence() != preset.rotationSequence()
                        || instance.preset.pitch() != preset.pitch() || instance.preset.yaw() != preset.yaw())) {
                    instance.orientation = orientation(preset);
                }
                instance.preset = preset;
            }
            if (newTarget) {
                if (next.target() == null) {
                    if (instance.tracker != null) {
                        instance.orientation = instance.tracker.stoppedOrientation();
                    }
                    instance.tracker = null;
                } else {
                    instance.tracker = new CameraTargetTracker(preset.settings(), instance.orientation);
                }
            }
        }
        this.state = next;
        this.applySpline();
    }

    public void advance(final float delta, final LongFunction<Actor> actors) {
        if (this.state == null) {
            return;
        }
        final Actor actor = this.state.target() == null ? null : actors.apply(this.state.target().actorUniqueId());
        if (actor != null && this.lifetime == null) {
            this.lifetime = actor.lifetime;
        }
        final var sample = actor != null && actor.lifetime.equals(this.lifetime) ? actor.sample : null;
        for (final Instance instance : this.instances.values()) {
            if (instance.tracker != null) {
                instance.orientation = instance.tracker.advance(delta, instance.position(), sample, this.state.target().offset());
            }
            if (instance.spline != null) {
                // A path temporarily overrides the free camera. Keep the underlying preset and tracker intact.
                instance.splineFrame = instance.spline.advance(delta);
                if (instance.splineFrame == null) {
                    instance.spline = null;
                }
            }
        }
    }

    public CameraPose active(final long positionSequence, final float fov, final int renderingMode) {
        if (this.state == null || this.state.positionSequence() != positionSequence) {
            return null;
        }
        final Instance instance = this.instances.get(this.state.activePreset());
        return instance == null ? null : new CameraPose(instance.position(), instance.orientation(), fov, renderingMode);
    }

    public void clear() {
        this.instances.clear();
        this.state = null;
        this.pendingSpline = null;
        this.appliedSpline = -1;
        this.lifetime = null;
    }

    private static Quaternion orientation(final CameraTrackingState.Preset preset) {
        return CameraPose.fromDegrees(Vector.ZERO, preset.pitch(), preset.yaw(), 0, 0).orientation();
    }

    public record Actor(UUID lifetime, CameraTargetTracker.Sample sample) {
        public Actor {
            if (lifetime == null || sample == null) {
                throw new IllegalArgumentException("Invalid camera target actor");
            }
        }
    }

    private static final class Instance {
        private CameraTrackingState.Preset preset;
        private Quaternion orientation;
        private CameraTargetTracker tracker;
        private CameraSplinePlayback spline;
        private CameraSplinePlayback.Sample splineFrame;

        private Instance(final CameraTrackingState.Preset preset) {
            this.preset = preset;
            this.orientation = CameraTrackingRuntime.orientation(preset);
        }

        private Vector position() {
            return this.splineFrame == null ? this.preset.position() : this.splineFrame.position();
        }

        private Quaternion orientation() {
            return this.splineFrame == null ? this.orientation : this.splineFrame.orientation();
        }
    }

}
