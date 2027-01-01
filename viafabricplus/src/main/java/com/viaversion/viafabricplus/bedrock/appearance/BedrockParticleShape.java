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

import net.pistonmaster.stackanvil.particles.ParticleShapes;

import net.pistonmaster.cubeconverter.particle.ParticleComponents;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.List;
import java.util.random.RandomGenerator;

import static com.viaversion.viafabricplus.bedrock.appearance.BedrockParticleEffect.evaluated;

/** Target float32 sampling, including evaluation order and random stream consumption. */
record BedrockParticleShape(Kind kind, List<BedrockMolang.Program> offset,
                            List<BedrockMolang.Program> dimensions, BedrockMolang.Program radius,
                            List<BedrockMolang.Program> normal, Direction mode,
                            List<BedrockMolang.Program> direction, boolean surface) {

    static BedrockParticleShape read(final ParticleComponents components) throws IOException {
        final ParticleComponents.Shape shape;
        try {
            shape = components.shape();
        } catch (final RuntimeException invalid) {
            throw new IOException("Invalid particle shape", invalid);
        }
        final Kind kind = Kind.valueOf(shape.kind().name());
        final Direction mode = Direction.valueOf(shape.direction().name());
        final var plane = shape.planeNormal() == null ? axis(1) : AnimationInput.vector(shape.planeNormal(), 3, 0);
        return new BedrockParticleShape(kind, AnimationInput.vector(shape.offset(), 3, 0),
                AnimationInput.vector(shape.halfDimensions(), 3, 0),
                AnimationInput.compile(shape.radius(), 1),
                plane, mode, AnimationInput.vector(shape.vector(), 3, 0), shape.surfaceOnly());
    }

    private static List<BedrockMolang.Program> axis(final int axis) {
        return List.of(new BedrockMolang.Program(axis == 0 ? 1 : 0, null),
                new BedrockMolang.Program(axis == 1 ? 1 : 0, null), new BedrockMolang.Program(axis == 2 ? 1 : 0, null));
    }

    Sample sample(final BedrockMolang environment, final RandomGenerator random, final AABB bounds) {
        return switch (this.kind) {
            case POINT, CUSTOM -> this.point(environment);
            case BOX -> {
                final Vector3f offset = evaluated(this.offset, environment);
                final Vector3f half = evaluated(this.dimensions, environment);
                yield this.box(new Vector3f(offset).sub(half), new Vector3f(offset).add(half), half, environment, random);
            }
            case ENTITY_AABB -> this.entity(environment, random, bounds);
            case SPHERE, DISC -> this.rounded(environment, random);
        };
    }

    private Sample point(final BedrockMolang environment) {
        final Vector3f position = new Vector3f();
        final Vector3f direction = new Vector3f();
        // Point/custom expressions interleave offset and direction for each axis.
        for (int axis = 0; axis < 3; axis++) {
            position.setComponent(axis, environment.evaluate(this.offset.get(axis), 0));
            direction.setComponent(axis, environment.evaluate(this.direction.get(axis), 0));
        }
        return new Sample(position, normalize(direction));
    }

    private Sample entity(final BedrockMolang environment, final RandomGenerator random, final AABB bounds) {
        if (bounds == null || bounds.minX == 0 && bounds.minY == 0 && bounds.minZ == 0
                && bounds.maxX == 0 && bounds.maxY == 0 && bounds.maxZ == 0) {
            return new Sample(new Vector3f(), normalize(this.mode == Direction.CUSTOM
                    ? evaluated(this.direction, environment) : new Vector3f()));
        }
        final float x = (float) bounds.maxX - (float) bounds.minX;
        final float y = (float) bounds.maxY - (float) bounds.minY;
        final float z = (float) bounds.maxZ - (float) bounds.minZ;
        return this.box(new Vector3f(Math.min(-x * .5F, x * .5F), Math.min(0, y), Math.min(-z * .5F, z * .5F)),
                new Vector3f(Math.max(-x * .5F, x * .5F), Math.max(0, y), Math.max(-z * .5F, z * .5F)),
                new Vector3f(x, y, z), environment, random);
    }

    private Sample box(final Vector3f min, final Vector3f max, final Vector3f dimensions,
                                    final BedrockMolang environment, final RandomGenerator random) {
        final var sample = ParticleShapes.box(min, max, dimensions, this.surface,
                ParticleShapes.Direction.valueOf(this.mode.name()), () -> evaluated(this.direction, environment), random);
        return new Sample(sample.position(), sample.direction());
    }

    private Sample rounded(final BedrockMolang environment, final RandomGenerator random) {
        final var sample = ParticleShapes.rounded(evaluated(this.offset, environment),
                this.kind == Kind.DISC ? () -> evaluated(this.normal, environment) : null,
                () -> environment.evaluate(this.radius, 1), this.surface, ParticleShapes.Direction.valueOf(this.mode.name()),
                () -> evaluated(this.direction, environment), random);
        return new Sample(sample.position(), sample.direction());
    }

    static Vector3f normalize(final Vector3f value) {
        return ParticleShapes.normalize(value);
    }

    enum Kind {

        POINT, CUSTOM, BOX, SPHERE, DISC, ENTITY_AABB

    }

    enum Direction {

        CUSTOM, INWARDS, OUTWARDS

    }

    record Sample(Vector3f position, Vector3f direction) {
    }

}
