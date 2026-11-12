/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model;

import net.raphimc.viabedrock.api.model.CustomBlockCulling.Direction;

/** Native terrain neighborhood selection, independent of the client renderer and world storage. */
public final class CustomBlockFaceLighting {

    // Side order follows the native corner winding, including the face's orientation.
    private static final Direction[][] SIDES = {
            {Direction.NORTH, Direction.WEST, Direction.SOUTH, Direction.EAST},
            {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST},
            {Direction.UP, Direction.WEST, Direction.DOWN, Direction.EAST},
            {Direction.UP, Direction.EAST, Direction.DOWN, Direction.WEST},
            {Direction.UP, Direction.SOUTH, Direction.DOWN, Direction.NORTH},
            {Direction.UP, Direction.NORTH, Direction.DOWN, Direction.SOUTH}
    };

    private CustomBlockFaceLighting() {
    }

    /** Native bounds use a half-thousandth tolerance, independently of source block solidity. */
    public static boolean outerPlane(final Direction direction, final float bound) {
        return direction.positive() ? bound >= 0.9995F : bound <= 0.0005F;
    }

    /** Apply authored emission only to block light. Emission does not create skylight. */
    public static int withBlockEmission(final int light, final int emission) {
        return (light & 0xFF0000) | Math.max(light & 0xFF, Math.clamp(emission, 0, 15) << 4);
    }

    public static Face sample(final Direction direction, final boolean outer, final boolean sourceOpaque,
                              final int sourceLight, final CustomBlockLighting material, final float directional,
                              final Neighborhood neighborhood) {
        final int nx = step(direction, 0);
        final int ny = step(direction, 1);
        final int nz = step(direction, 2);
        final Sample normal = neighborhood.sample(nx, ny, nz);
        final int baseLight = outer && sourceOpaque ? normal.light() : sourceLight;
        final int px = outer ? nx : 0;
        final int py = outer ? ny : 0;
        final int pz = outer ? nz : 0;
        final Direction[] directions = SIDES[direction.ordinal()];
        final Sample[] sides = new Sample[4];
        for (int i = 0; i < 4; i++) {
            sides[i] = neighborhood.sample(px + step(directions[i], 0), py + step(directions[i], 1), pz + step(directions[i], 2));
        }
        final Corner[] corners = new Corner[4];
        for (int i = 0; i < 4; i++) {
            final int next = (i + 1) & 3;
            final int x = step(directions[i], 0) + step(directions[next], 0);
            final int y = step(directions[i], 1) + step(directions[next], 1);
            final int z = step(directions[i], 2) + step(directions[next], 2);
            // Native diagonal blockers are the sampled sides, without an additional outward step.
            final Sample diagonal = sides[i].opaque() && sides[next].opaque() ? sides[next] : neighborhood.sample(px + x, py + y, pz + z);
            final float ambient = (normal.ambient() + sides[i].ambient() + sides[next].ambient() + diagonal.ambient()) * 0.25F;
            final int inner = direction.axis() == 0 ? z : x;
            final int outerAxis = direction.axis() == 1 ? z : y;
            final int index = (inner > 0 ? 1 : 0) | (outerAxis > 0 ? 2 : 0);
            corners[index] = new Corner(CustomBlockLighting.maximumLight(sides[i].light(), sides[next].light(), diagonal.light(), baseLight),
                    material.shade(ambient, directional));
        }
        return new Face(corners[0], corners[1], corners[2], corners[3]);
    }

    /**
     * Native classic terrain uses the per-vertex sampler of callback 0x146acea60 when the material has an AO
     * exponent and the first/third vertex diagonal squared is at most 3.515625. Other faces use the per-face path.
     */
    public static boolean perVertex(final CustomBlockLighting material, final float[][] positions) {
        final float x = positions[0][0] - positions[2][0];
        final float y = positions[0][1] - positions[2][1];
        final float z = positions[0][2] - positions[2][2];
        return material.ambientOcclusion() != 0F && x * x + y * y + z * z <= 3.515625F;
    }

    /**
     * Sample each actual vertex like the native per-vertex callback. The cache cell is the floor of the
     * centroid biased 0.01 along the normal. Its 3x3x3 neighborhood records AO, light and two masks: cells
     * without light (opaque or unreachable) and cells skipped entirely. Each vertex then weights the cache
     * center and the reachable neighbors within radius 1.5 on the normal's side of the vertex by
     * 1 / (distance^2 + 0.001) and keeps the per-channel light maximum.
     */
    public static Vertex[] sampleVertices(final float[][] positions, final float[] normal, final Neighborhood neighborhood) {
        final float bias = 0.01F;
        final int ox = (int) Math.floor(((positions[0][0] + positions[1][0] + positions[2][0] + positions[3][0]) * 0.25F) + normal[0] * bias);
        final int oy = (int) Math.floor(((positions[0][1] + positions[1][1] + positions[2][1] + positions[3][1]) * 0.25F) + normal[1] * bias);
        final int oz = (int) Math.floor(((positions[0][2] + positions[1][2] + positions[2][2] + positions[3][2]) * 0.25F) + normal[2] * bias);
        final Cache cache = Cache.build(ox, oy, oz, neighborhood);
        final Vertex[] vertices = new Vertex[4];
        for (int i = 0; i < 4; i++) {
            vertices[i] = cache.vertex(ox, oy, oz, positions[i], normal);
        }
        return vertices;
    }

    private static int step(final Direction direction, final int axis) {
        return direction.axis() == axis ? (direction.positive() ? 1 : -1) : 0;
    }

    /** One sampled vertex: Java-packed light and the AO value before the material exponent. */
    public record Vertex(int light, float ambient) {
    }

    private record Cache(int lightMask, int skipMask, int[] lights, float[] ambient) {

        // Neighbor offsets from cache origin - 1 and the faces/edges each one is reached through.
        private static final int[][] OFFSETS = {
            {0, 1, 1}, {1, 1, 0}, {1, 0, 1}, {1, 2, 1}, {1, 1, 2}, {2, 1, 1}, {0, 1, 0}, {0, 0, 1}, {0, 2, 1},
            {0, 1, 2}, {1, 0, 0}, {1, 2, 0}, {1, 0, 2}, {1, 2, 2}, {2, 1, 0}, {2, 0, 1}, {2, 2, 1}, {2, 1, 2},
            {0, 0, 0}, {0, 2, 0}, {0, 0, 2}, {0, 2, 2}, {2, 0, 0}, {2, 2, 0}, {2, 0, 2}, {2, 2, 2}
        };
        private static final int[] DEPENDENCIES = {
            0x1, 0x1, 0x1, 0x1, 0x1, 0x1, 0x6, 0xA, 0x12, 0x22, 0xC, 0x14, 0x28, 0x30, 0x44, 0x48, 0x50, 0x60,
            0x980, 0x1280, 0x2500, 0x4600, 0x188, 0x290, 0x520, 0x640
        };
        private static final float NORMAL_BIAS = 0.45F;
        private static final float CENTER_WEIGHT = Float.intBitsToFloat(0x3FAA707E);
        private static final float RADIUS_SQUARED = 2.25F;
        private static final float WEIGHT_EPSILON = 0.001F;

        /** Cache builder 0x146acfe0d: neighbors behind opaque cells on every path are skipped. */
        private static Cache build(final int ox, final int oy, final int oz, final Neighborhood neighborhood) {
            final int[] lights = new int[27];
            final float[] ambient = new float[27];
            final Sample center = neighborhood.sample(ox, oy, oz);
            ambient[0] = center.ambient();
            if (center.opaque()) {
                return new Cache(0xFFFFFFFF, 0xFFFFFFFE, lights, ambient);
            }
            lights[0] = center.light();
            int lightMask = 0;
            int skipMask = 0;
            for (int i = 0; i < OFFSETS.length; i++) {
                final int bit = 1 << (i + 1);
                if ((DEPENDENCIES[i] & ~lightMask) == 0) {
                    skipMask |= bit;
                    lightMask |= bit;
                    continue;
                }
                final Sample sample = neighborhood.sample(ox - 1 + OFFSETS[i][0], oy - 1 + OFFSETS[i][1], oz - 1 + OFFSETS[i][2]);
                ambient[i + 1] = sample.ambient();
                if (sample.opaque()) {
                    lightMask |= bit;
                } else {
                    lights[i + 1] = sample.light();
                }
            }
            return new Cache(lightMask, skipMask, lights, ambient);
        }

        /** Vertex loop 0x146ad01a5..0x146ad0384, with its float operation order. */
        private Vertex vertex(final int ox, final int oy, final int oz, final float[] position, final float[] normal) {
            final float px = position[0];
            final float py = position[1];
            final float pz = position[2];
            final float nx = normal[0];
            final float ny = normal[1];
            final float nz = normal[2];
            final float bx = nx * NORMAL_BIAS;
            final float by = ny * NORMAL_BIAS;
            final float bz = nz * NORMAL_BIAS;
            int skip = this.skipMask;
            int light = 0;
            float total = 0F;
            float weights = 0F;
            if ((skip & 1) == 0 && 0F <= ((((oz + 0.5F) - pz) + bz) * nz + (((ox + 0.5F) - px) + bx) * nx) + (((oy + 0.5F) - py) + by) * ny) {
                if ((this.lightMask & 1) == 0) {
                    light = this.lights[0];
                }
                total = this.ambient[0] * CENTER_WEIGHT + 0F;
                weights = CENTER_WEIGHT;
            }
            for (int i = 0; i < OFFSETS.length; i++) {
                final int bit = 1 << (i + 1);
                if ((skip & bit) != 0) {
                    continue;
                }
                if ((DEPENDENCIES[i] & ~skip) != 0) {
                    final float dy = ((float) (OFFSETS[i][1] + oy - 1) + 0.5F) - py;
                    final float dz = ((float) (OFFSETS[i][2] + oz - 1) + 0.5F) - pz;
                    final float dx = ((float) (OFFSETS[i][0] + ox - 1) + 0.5F) - px;
                    final float distance = dz * dz + dx * dx + dy * dy;
                    if (distance <= RADIUS_SQUARED) {
                        if (0F <= ((dz + bz) * nz + (dx + bx) * nx) + (dy + by) * ny) {
                            if ((this.lightMask & bit) == 0) {
                                light = CustomBlockLighting.maximumLight(light, this.lights[i + 1], 0, 0);
                            }
                            final float weight = 1F / (distance + WEIGHT_EPSILON);
                            weights += weight;
                            total += weight * this.ambient[i + 1];
                        }
                        continue;
                    }
                }
                skip |= bit;
            }
            final float ambient = weights != 0F ? total / weights : 0F;
            return new Vertex(light, Math.min(Math.max(ambient, 0F), 1F));
        }
    }

    @FunctionalInterface
    public interface Neighborhood {
        Sample sample(int x, int y, int z);
    }

    /** Opacity controls the diagonal fallback; ambient brightness is a separate native property. */
    public record Sample(int light, float ambient, boolean opaque) {
    }

    public record Corner(int light, float shade) {
    }

    /** Inner axis is X for horizontal/North/South faces and Z for West/East faces. */
    public record Face(Corner lowerLower, Corner upperLower, Corner lowerUpper, Corner upperUpper) {

        public Corner corner(final boolean upperInner, final boolean upperOuter) {
            return upperOuter ? (upperInner ? this.upperUpper : this.lowerUpper) : (upperInner ? this.upperLower : this.lowerLower);
        }

        public float shade(final float inner, final float outer) {
            return CustomBlockLighting.interpolate(this.lowerLower.shade(), this.upperLower.shade(), this.lowerUpper.shade(), this.upperUpper.shade(), inner, outer);
        }
    }

}
