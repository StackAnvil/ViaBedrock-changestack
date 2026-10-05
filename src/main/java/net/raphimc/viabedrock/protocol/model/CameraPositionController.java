/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.model;

import net.raphimc.viabedrock.api.model.CameraEase;
import net.raphimc.viabedrock.api.model.CameraPose;
import net.raphimc.viabedrock.api.model.CameraPositionState;
import net.raphimc.viabedrock.api.model.CameraPositionState.Mode;

import java.util.HashMap;
import java.util.Map;

/** Preset instances retain instruction overrides independently of the active camera. */
public final class CameraPositionController {

    private final Map<Long, Overrides> overrides = new HashMap<>();
    private CameraPositionState state = CameraPositionState.EMPTY;

    public CameraPositionState state() {
        return this.state;
    }

    public void resetPresets() {
        this.overrides.clear();
    }

    public boolean apply(final CameraInstruction instruction, final CameraPresetRegistry registry) {
        if (instruction.set() != null) {
            final CameraInstruction.SetCamera set = instruction.set();
            final CameraPresetRegistry.Resolved resolved = registry.get(set.preset());
            if (resolved == null) {
                throw new IllegalArgumentException(
                        "Unresolved camera preset index " + set.preset());
            }
            final Mode mode =
                switch (resolved.base()) {
                    case FIRST_PERSON -> Mode.FIRST_PERSON;
                    case THIRD_PERSON -> Mode.THIRD_PERSON;
                    case THIRD_PERSON_FRONT -> Mode.THIRD_PERSON_FRONT;
                    case FREE -> Mode.FREE;
                    default ->
                            throw new IllegalArgumentException(
                                    "Unsupported camera base " + resolved.base());
                };
            final CameraPreset preset = resolved.preset();
            Overrides values = this.overrides.getOrDefault(set.preset(), Overrides.EMPTY);
            if (set.position() != null) {
                values = new Overrides(vector(set.position()), values.rotation);
            }
            if (set.rotation() != null) {
                values = new Overrides(values.position, set.rotation());
            }
            final CameraPose.Vector defaultPosition =
                    new CameraPose.Vector(
                            value(preset.posX()), value(preset.posY()), value(preset.posZ()));
            final CameraInstruction.Vec2 defaultRotation =
                    new CameraInstruction.Vec2(value(preset.rotX()), value(preset.rotY()));
            if (set.facing() != null) {
                final CameraPose.Vector from =
                        values.position != null ? values.position : defaultPosition;
                final CameraInstruction.Vec2 previous =
                        values.rotation != null ? values.rotation : defaultRotation;
                final CameraPose.Vector delta = vector(set.facing()).subtract(from);
                final float horizontalSquared = delta.x() * delta.x() + delta.z() * delta.z();
                final float horizontal = (float) Math.sqrt(horizontalSquared);
                final float yaw =
                        horizontal >= .01F
                                ? -(float) Math.atan2(delta.x(), delta.z()) * 57.295776F
                                : previous.y();
                final float pitch =
                        horizontalSquared + delta.y() * delta.y() >= .0001F
                                ? -(float) Math.atan2(delta.y(), horizontal) * 57.295776F
                                : previous.x();
                values = new Overrides(values.position, new CameraInstruction.Vec2(pitch, yaw));
            }
            if (Boolean.TRUE.equals(set.defaults())) {
                values = Overrides.EMPTY;
            }
            final CameraPose.Vector position =
                    values.position != null ? values.position : defaultPosition;
            final CameraInstruction.Vec2 rotation =
                    values.rotation != null ? values.rotation : defaultRotation;
            final float duration = set.ease() != null ? set.ease().duration() : 0;
            final int easing = set.ease() != null ? set.ease().type() : 0;
            if (easing < 0 || easing >= CameraEase.values().length) {
                throw new IllegalArgumentException("Unsupported camera ease " + easing);
            }
            final CameraPositionState next =
                    new CameraPositionState(
                            this.state.sequence() + 1,
                            0,
                            true,
                            mode,
                            position,
                            rotation.x(),
                            rotation.y(),
                            duration,
                            CameraEase.values()[easing],
                            preset.playerEffects() != null
                                    ? preset.playerEffects()
                                    : mode != Mode.FREE,
                            preset.audioListener() != null
                                    ? preset.audioListener() == 1
                                    : mode != Mode.FREE);
            this.overrides.put(set.preset(), values);
            this.state = next;
            return true;
        }
        if (Boolean.TRUE.equals(instruction.clear())) {
            this.state =
                    new CameraPositionState(
                            this.state.sequence() + 1,
                            0,
                            true,
                            Mode.LOCAL,
                            CameraPose.Vector.ZERO,
                            0,
                            0,
                            0,
                            CameraEase.LINEAR,
                            true,
                            true);
            return true;
        }
        return false;
    }

    private static float value(final Float value) {
        return value == null ? 0 : value;
    }

    private static CameraPose.Vector vector(final CameraInstruction.Vec3 v) {
        return new CameraPose.Vector(v.x(), v.y(), v.z());
    }

    private record Overrides(CameraPose.Vector position, CameraInstruction.Vec2 rotation) {

        private static final Overrides EMPTY = new Overrides(null, null);
    }

}
