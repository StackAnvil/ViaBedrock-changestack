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

import net.pistonmaster.stackanvil.molang.BedrockQueryLayer;

import net.pistonmaster.stackanvil.particles.BedrockParticleFacing;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

import java.util.Map;

/** An actor and its optional world locator sampled together for an emitter update. */
public final class BedrockParticleAttachment {

    private final Matrix rotating;
    private final Matrix fixed;
    private final Matrix locator;
    private final AABB bounds;
    private final Map<String, Object> queries;
    private final Vec3 offset;
    private final boolean actor;

    public BedrockParticleAttachment(final Vec3 position, final float yaw, final Matrix4fc locator, final AABB bounds,
                                    final Map<String, Object> queries) {
        this(Matrix.actor(position, yaw), Matrix.actor(position, 0), locator, bounds, queries, true);
    }

    private BedrockParticleAttachment(final Matrix rotating, final Matrix fixed, final Matrix4fc locator,
                                     final AABB bounds, final Map<String, Object> queries, final boolean actor) {
        this.rotating = rotating;
        this.fixed = fixed;
        this.locator = locator == null ? null : new Matrix(locator.get(new float[16]));
        this.bounds = bounds;
        this.queries = BedrockQueryLayer.frozen(queries) ? queries : Map.copyOf(queries);
        this.offset = Vec3.ZERO;
        this.actor = actor;
    }

    private BedrockParticleAttachment(final BedrockParticleAttachment attachment, final Vec3 offset) {
        this.rotating = attachment.rotating;
        this.fixed = attachment.fixed;
        this.locator = attachment.locator;
        this.bounds = attachment.bounds;
        this.queries = attachment.queries;
        this.offset = offset;
        this.actor = attachment.actor;
    }

    /** Retained registry components can outlive their actor object. */
    public static BedrockParticleAttachment registry(final Vec3 previousPosition, final Vec3 currentPosition,
                                                    final float previousYaw, final float currentYaw, final float partialTick,
                                                    final Matrix4fc locator) {
        final Matrix rotating = Matrix.registry(previousPosition, currentPosition, previousYaw, currentYaw, partialTick, true);
        final Matrix fixed = Matrix.registry(previousPosition, currentPosition, previousYaw, currentYaw, partialTick, false);
        return new BedrockParticleAttachment(rotating, fixed, locator, null, Map.of(), false);
    }

    boolean hasActor() {
        return this.actor;
    }

    Vec3 childOffset(final Vec3 parentOrigin) {
        return this.actor ? parentOrigin : this.offset;
    }

    /** Replaces the native binding offset; a resolved locator ignores it. */
    BedrockParticleAttachment withOffset(final Vec3 offset) {
        return new BedrockParticleAttachment(this, offset);
    }

    AABB bounds() {
        return this.bounds;
    }

    Map<String, Object> queries() {
        return this.queries;
    }

    boolean hasLocator(final boolean position) {
        return position && this.locator != null;
    }

    Matrix matrix(final boolean position, final boolean rotation) {
        // The native locator branch retains all axes regardless of the rotation flag.
        if (this.hasLocator(position)) {
            return this.locator;
        }
        final Matrix actor = rotation ? this.rotating : this.fixed;
        if (!position) {
            return actor.withoutTranslation();
        }
        return this.actor ? actor.offset(this.offset) : actor;
    }

    /** Column-major float products retain the target's scalar operation order. */
    static final class Matrix implements BedrockParticleFacing.Transform {
        static final Matrix IDENTITY = translation(Vec3.ZERO);
        private final float[] values;

        Matrix(final float[] values) {
            if (values.length != 16) {
                throw new IllegalArgumentException("Invalid particle matrix");
            }
            for (final float value : values) {
                if (!Float.isFinite(value)) {
                    throw new IllegalArgumentException("Non-finite particle matrix");
                }
            }
            this.values = values.clone();
        }

        static Matrix translation(final Vec3 position) {
            return new Matrix(new float[] {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0,
                (float) position.x, (float) position.y, (float) position.z, 1});
        }

        Matrix offset(final Vec3 offset) {
            final float[] translated = this.values.clone();
            translated[12] += (float) offset.x;
            translated[13] += (float) offset.y;
            translated[14] += (float) offset.z;
            return new Matrix(translated);
        }

        static Matrix registry(final Vec3 previous, final Vec3 current, final float previousYaw,
                               final float currentYaw, final float partialTick, final boolean rotation) {
            float angle = 0;
            if (rotation) {
                float delta = ((currentYaw - previousYaw) + 180F) % 360F;
                if (delta < 0) {
                    delta += 360F;
                }
                float yaw = (((delta - 180F) * partialTick + previousYaw) + 180F) % 360F;
                if (yaw < 0) {
                    yaw += 360F;
                }
                angle = (yaw - 180F) * 0.017453292F;
            }
            final float cosine = (float) Math.cos(angle);
            final float sine = (float) Math.sin(angle);
            final float x = ((float) current.x - (float) previous.x) * partialTick + (float) previous.x;
            final float y = ((float) current.y - (float) previous.y) * partialTick + (float) previous.y;
            final float z = ((float) current.z - (float) previous.z) * partialTick + (float) previous.z;
            return new Matrix(new float[] {cosine, 0, 0F - sine, 0, 0, (1F - cosine) + cosine, 0, 0,
                sine, 0, cosine, 0, x, y, z, 1});
        }

        static Matrix actor(final Vec3 position, final float yaw) {
            float angle = ((180F - yaw) + 180F) % 360F;
            if (angle < 0) {
                angle += 360F;
            }
            angle = (angle - 180F) * 0.017453292F;
            final float cosine = (float) Math.cos(angle);
            final float sine = (float) Math.sin(angle);
            return new Matrix(new float[] {cosine, 0, 0F - sine, 0, 0, (1F - cosine) + cosine, 0, 0,
                sine, 0, cosine, 0, (float) position.x, (float) position.y, (float) position.z, 1});
        }

        Vec3 origin() {
            return new Vec3(this.values[12], this.values[13], this.values[14]);
        }

        Matrix withoutTranslation() {
            final float[] copy = this.values.clone();
            copy[12] = copy[13] = copy[14] = 0;
            return new Matrix(copy);
        }

        Matrix multiply(final Matrix right) {
            final float[] result = new float[16];
            for (int column = 0; column < 4; column++) {
                for (int row = 0; row < 4; row++) {
                    final int offset = column * 4;
                    result[offset + row] = ((this.values[row] * right.values[offset]
                        + this.values[4 + row] * right.values[offset + 1])
                        + this.values[8 + row] * right.values[offset + 2])
                        + this.values[12 + row] * right.values[offset + 3];
                }
            }
            return new Matrix(result);
        }

        Vector3f position(final Vector3f value) {
            final float x = value.x;
            final float y = value.y;
            final float z = value.z;
            return value.set((this.values[8] * z + this.values[12]) + (this.values[4] * y + this.values[0] * x),
                    (this.values[9] * z + this.values[13]) + (this.values[5] * y + this.values[1] * x),
                    (this.values[10] * z + this.values[14]) + (this.values[6] * y + this.values[2] * x));
        }

        @Override
        public Vector3f direction(final Vector3f value) {
            final float x = value.x;
            final float y = value.y;
            final float z = value.z;
            return value.set(this.values[8] * z + (this.values[4] * y + this.values[0] * x),
                    this.values[9] * z + (this.values[5] * y + this.values[1] * x),
                    this.values[10] * z + (this.values[6] * y + this.values[2] * x));
        }

        @Override
        public float[] values() {
            return this.values.clone();
        }
    }

}
