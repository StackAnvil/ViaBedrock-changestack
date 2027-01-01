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
package com.viaversion.viafabricplus.bedrock.render;

import java.awt.image.BufferedImage;
import java.util.Locale;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.RandomSource;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import net.pistonmaster.cubeconverter.util.element.Direction;
import net.pistonmaster.cubeconverter.util.element.Vec3;
import net.pistonmaster.cubeconverter.util.element.UVMap;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BedrockFaceUvsTest {

    @Test
    void rotatesTextureCoordinatesWithoutMovingVerticesOrChangingNormals() {
        for (final Direction face : Direction.values()) {
            for (final boolean mirror : new boolean[]{false, true}) {
                for (final int sign : new int[]{-1, 1}) {
                    final var original = polygon(geometry(face, 0, mirror, sign));
                    for (int turns = 0; turns < 4; turns++) {
                        final var rotated = polygon(geometry(face, turns * 90, mirror, sign));
                        assertEquals(original.normal(), rotated.normal());
                        assertEquals(4, rotated.vertices().length);
                        for (int i = 0; i < 4; i++) {
                            final var before = original.vertices()[i];
                            final var after = rotated.vertices()[i];
                            assertEquals(before.x(), after.x());
                            assertEquals(before.y(), after.y());
                            assertEquals(before.z(), after.z());
                            final float u = (before.u() * 64 - 24) / (sign * 8);
                            final float v = (before.v() * 64 - 24) / 8;
                            final float[] expected = rotated(u, v, turns);
                            assertEquals((24 + expected[0] * sign * 8) / 64, after.u());
                            assertEquals((24 + expected[1] * 8) / 64, after.v());
                        }
                    }
                }
            }
        }
    }

    @Test
    void projectsRotatedHeadFacesIntoJavaIconsWithoutChangingTheSkin() {
        final var source = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                source.setRGB(x, y, 0xFF000000 | y << 8 | x);
            }
        }
        for (final Direction face : Direction.values()) {
            for (final int sign : new int[]{-1, 1}) {
                final Float[] destination = UVMap.fromBoxUV(new Vec3(8, 8, 8), new Float[]{0F, 0F}, false)
                    .getUvMap().get(face);
                final int left = Math.round(Math.min(destination[0], destination[2]));
                final int top = Math.round(Math.min(destination[1], destination[3]));
                for (int turns = 0; turns < 4; turns++) {
                    final var atlas = BedrockSkinImages.javaHeadTexture(source, geometry(face, turns * 90, false, sign));
                    assertNotSame(source, atlas);
                    for (int y = top; y < top + 8; y++) {
                        for (int x = left; x < left + 8; x++) {
                            float u = (x + .5F - destination[0]) / (destination[2] - destination[0]);
                            float v = (y + .5F - destination[1]) / (destination[3] - destination[1]);
                            if (face == Direction.UP || face == Direction.DOWN) {
                                u = 1 - u;
                                v = 1 - v;
                            }
                            final float[] sample = rotated(u, v, turns);
                            assertEquals(source.getRGB((int) Math.floor(24 + sample[0] * sign * 8),
                                (int) Math.floor(24 + sample[1] * 8)), atlas.getRGB(x, y));
                        }
                    }
                    assertEquals(0, atlas.getRGB(0, 32));
                }
            }
        }
        assertEquals(0xFF001818, source.getRGB(24, 24));
    }

    private static float[] rotated(final float u, final float v, final int turns) {
        return switch (turns) {
            case 0 -> new float[]{u, v};
            case 1 -> new float[]{v, 1 - u};
            case 2 -> new float[]{1 - u, 1 - v};
            case 3 -> new float[]{1 - v, u};
            default -> throw new IllegalArgumentException();
        };
    }

    private static ModelPart.Polygon polygon(final BedrockGeometryModel geometry) {
        final var cube = BedrockGeometry.entityModel(geometry).root().getChild("head").getChild("cube_0")
                .getRandomCube(RandomSource.create());
        assertEquals(1, cube.polygons.length);
        return cube.polygons[0];
    }

    private static BedrockGeometryModel geometry(final Direction face, final int rotation, final boolean mirror, final int sign) {
        return BedrockGeometryModel.fromJson("""
                {"format_version":"1.21.0","minecraft:geometry":[{
                  "description":{"identifier":"geometry.head","texture_width":64,"texture_height":64},
                  "bones":[{"name":"head","pivot":[0,24,0],"cubes":[{
                    "origin":[-4,24,-4],"size":[8,8,8],"mirror":%s,"uv":{
                      "%s":{"uv":[24,24],"uv_size":[%d,8],"uv_rotation":%d}}}]}]}]}
                """.formatted(mirror, face.name().toLowerCase(Locale.ROOT), sign * 8, rotation)).getFirst();
    }

}
