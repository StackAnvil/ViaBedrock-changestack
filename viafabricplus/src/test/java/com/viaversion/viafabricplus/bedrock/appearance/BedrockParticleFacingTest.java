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

import net.pistonmaster.stackanvil.particles.BedrockParticleFacing;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Random;

final class BedrockParticleFacingTest {

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_REFERENCE", matches = ".+")
    void matchesAllNativeFacingBranchesAndVerticalBoundaries() throws Exception {
        final var cases = fixture("native-particle-quad-basis-result.json");
        for (final var element : cases) {
            final var row = element.getAsJsonObject();
            final var mode = BedrockParticleFacing.Mode.values()[row.get("mode").getAsInt() - 1];
            final var actual = BedrockParticleFacing.basis(mode, vector(row.getAsJsonArray("relative")),
                    vector(row.getAsJsonArray("direction")), matrix(row.getAsJsonArray("camera")),
                    matrix(row.getAsJsonArray("emitter_matrix")));
            final var axes = row.getAsJsonArray("axes");
            assertVector(axes.get(0).getAsJsonArray(), actual.x(), mode.toString());
            assertVector(axes.get(1).getAsJsonArray(), actual.y(), mode.toString());
            assertVector(axes.get(2).getAsJsonArray(), actual.z(), mode.toString());
        }
        assertEquals(286, cases.size());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_REFERENCE", matches = ".+")
    void matchesNativeEmitterColumnNormalizationAndPlaneRotation() throws Exception {
        final var cases = fixture("native-particle-facing-basis-result.json");
        for (final var element : cases) {
            final var row = element.getAsJsonObject();
            final int mode = row.get("mode").getAsInt();
            final var actual = BedrockParticleFacing.emitter(mode == 1 ? BedrockParticleFacing.Mode.EMITTER_TRANSFORM_XY
                    : BedrockParticleFacing.Mode.values()[mode - 1], matrix(row.getAsJsonArray("matrix")));
            final var axes = row.getAsJsonArray("axes");
            if (axes.get(0).getAsJsonArray().get(0).getAsJsonPrimitive().isString()) {
                assertFalse(actual.finite());
            } else {
                assertVector(axes.get(0).getAsJsonArray(), actual.x(), "emitter x");
                assertVector(axes.get(1).getAsJsonArray(), actual.y(), "emitter y");
                assertVector(axes.get(2).getAsJsonArray(), actual.z(), "emitter z");
            }
        }
        assertEquals(32, cases.size());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_REFERENCE", matches = ".+")
    void matchesNativeWorldDirectionNormalizationAndThreshold() throws Exception {
        final var cases = fixture("native-particle-facing-direction-result.json");
        for (final var element : cases) {
            final var row = element.getAsJsonObject();
            final var previous = vector(row.getAsJsonArray("previous"));
            final var direction = vector(row.getAsJsonArray("current")).sub(previous)
                    .mul(row.get("alpha").getAsFloat()).add(previous);
            assertVector(row.getAsJsonArray("direction"),
                    BedrockParticleFacing.direction(matrix(row.getAsJsonArray("matrix")), direction), "world direction");
        }
        assertEquals(144, cases.size());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_REFERENCE", matches = ".+")
    void matchesNativeSpinAcrossEveryFacingMode() throws Exception {
        final var cases = fixture("native-particle-quad-spin-result.json");
        for (final var element : cases) {
            final var row = element.getAsJsonObject();
            final var mode = BedrockParticleFacing.Mode.values()[row.get("mode").getAsInt() - 1];
            final var actual = BedrockParticleFacing.basis(mode, vector(row.getAsJsonArray("relative")),
                    vector(row.getAsJsonArray("direction")), matrix(row.getAsJsonArray("camera")),
                    matrix(row.getAsJsonArray("emitter_matrix"))).rotate(row.get("spin").getAsFloat());
            final var axes = row.getAsJsonArray("axes");
            assertVector(axes.get(0).getAsJsonArray(), actual.x(), mode.toString());
            assertVector(axes.get(1).getAsJsonArray(), actual.y(), mode.toString());
            assertVector(axes.get(2).getAsJsonArray(), actual.z(), mode.toString());
        }
        assertEquals(440, cases.size());
    }

    @Test
    void snapshotsWorldDirectionAndPreservesScaledLocatorPlanes() throws Exception {
        final var document = BedrockParticleEffectTest.burst();
        final var components = document.getAsJsonObject("particle_effect").getAsJsonObject("components");
        components.add("minecraft:emitter_local_space", JsonParser.parseString("{\"position\":true,\"rotation\":true}"));
        components.add("minecraft:particle_appearance_billboard", JsonParser.parseString("""
                {"size":[2,0.5],"facing_camera_mode":"emitter_transform_xz",
                 "direction":{"mode":"custom","custom_direction":[1,2,3]}}
                """));
        final var emitter = BedrockParticleEffect.read(document).emitter(new BedrockMolang(), new Random(1), Vec3.ZERO);
        final var locator = new Matrix4f().translation(10, 20, 30).scale(2, 3, -4);
        emitter.advance(0, 10, new BedrockParticleAttachment(Vec3.ZERO, 180, locator, null, Map.of()), (_, _, _) -> List.of());
        final var visual = BedrockParticleEffectTest.sample(emitter).getFirst();
        final Vector3f expected = new Vector3f(2, 6, -12).normalize();
        assertEquals(expected.x, visual.direction().x, 1e-6F);
        assertEquals(expected.y, visual.direction().y, 1e-6F);
        assertEquals(expected.z, visual.direction().z, 1e-6F);
        locator.identity();
        visual.direction().zero();
        assertEquals(expected.x, BedrockParticleEffectTest.sample(emitter).getFirst().direction().x, 1e-6F);
        final var basis = BedrockParticleFacing.basis(visual.mode(), new Vector3f(0, 0, -1), expected,
                BedrockParticleAttachment.Matrix.IDENTITY, visual.matrix());
        assertEquals(1, basis.x().length(), 1e-6F);
        assertEquals(1, basis.y().length(), 1e-6F);
        final Vector3f corner = basis.rotate(90).point(visual.width(), -visual.height());
        assertEquals(.5F, corner.x, 1e-6F);
        assertEquals(2, corner.z, 1e-6F);
    }

    @Test
    void boundsShearedCornersAfterSpinWithoutMutatingTheFrame() {
        final var matrix = new BedrockParticleAttachment.Matrix(new float[] {1, 0, 0, 0,
            1, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1});
        final var initial = BedrockParticleFacing.emitter(BedrockParticleFacing.Mode.EMITTER_TRANSFORM_XY, matrix);
        for (final float angle : new float[] {0, 30, -90}) {
            final var rotated = initial.rotate(angle);
            final var extent = rotated.extent(2, .5F);
            for (final float x : new float[] {-2, 2}) {
                for (final float y : new float[] {-.5F, .5F}) {
                    final var corner = rotated.point(x, y);
                    assertTrue(Math.abs(corner.x) <= extent.x + 1e-6F);
                    assertTrue(Math.abs(corner.y) <= extent.y + 1e-6F);
                    assertTrue(Math.abs(corner.z) <= extent.z + 1e-6F);
                }
            }
        }
        assertTrue(initial.extent(2, .5F).x > Math.hypot(2, .5F));
        assertEquals(new Vector3f(1, 0, 0), initial.x());
    }

    private static JsonArray fixture(final String name) throws Exception {
        return JsonParser.parseString(Files.readString(Path.of(System.getenv("STACKANVIL_PARTICLE_REFERENCE")).resolve(name)))
                .getAsJsonObject().getAsJsonArray("cases");
    }

    private static BedrockParticleAttachment.Matrix matrix(final JsonArray array) {
        final float[] values = new float[array.size()];
        for (int index = 0; index < values.length; index++) {
            values[index] = array.get(index).getAsFloat();
        }
        return new BedrockParticleAttachment.Matrix(values);
    }

    private static Vector3f vector(final JsonArray array) {
        return new Vector3f(array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat());
    }

    private static void assertVector(final JsonArray expected, final Vector3f actual, final String context) {
        for (int axis = 0; axis < 3; axis++) {
            assertEquals(expected.get(axis).getAsFloat(), actual.get(axis), 1e-6F, context);
        }
    }

}
