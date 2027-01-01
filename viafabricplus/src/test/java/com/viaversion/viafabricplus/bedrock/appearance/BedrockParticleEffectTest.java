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

import net.pistonmaster.stackanvil.particles.BedrockParticleInterpolation;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.viaversion.viafabricplus.bedrock.json.GsonTrees;
import net.pistonmaster.cubeconverter.particle.ParticleComponents;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import javax.imageio.ImageIO;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;

final class BedrockParticleEffectTest {

    static BedrockParticleEffect.ParametricMotion parametric(final JsonObject value) throws IOException {
        final var tree = GsonTrees.toViaVersion(value).getAsJsonObject();
        return BedrockParticleEffect.ParametricMotion.read(ParticleComponents.Parametric.read(tree));
    }

    @Test
    void composesDynamicMotionWithOptionalParametricOverrides() throws Exception {
        final var document = burst();
        components(document).add("minecraft:particle_motion_dynamic", json("""
                {"linear_acceleration":[2,0,0],"rotation_acceleration":20}
                """));
        components(document).add("minecraft:particle_motion_parametric", json("""
                {"rotation":45}
                """));
        final var emitter = BedrockParticleEffect.read(document).emitter(new BedrockMolang(), new Random(1), Vec3.ZERO);
        emitter.advance(50_000_000, 10, null, (_, _, _) -> List.of());
        final var first = sample(emitter).getFirst();
        emitter.advance(50_000_000, 10, null, (_, _, _) -> List.of());
        final var second = sample(emitter).getFirst();
        assertTrue(second.position().x > first.position().x);
        assertEquals(45, second.rotation());
    }

    @Test
    void preservesOmittedParametricFieldsAndNativeSpeedThresholds() throws Exception {
        final var position = new Vector3f(7, 8, 9);
        final var velocity = new Vector3f(1, 2, 2);
        final var environment = new BedrockMolang();
        final var empty = parametric(new JsonObject());
        assertEquals(13, empty.advance(position, velocity, 13, environment));
        assertEquals(new Vector3f(7, 8, 9), position);
        assertEquals(new Vector3f(1, 2, 2), velocity);
        final var redirected = parametric(json("""
                {"relative_position":[4,5,6],"direction":[3,4,0]}
                """));
        redirected.advance(position, velocity, 13, environment);
        assertEquals(new Vector3f(4, 5, 6), position);
        assertEquals(1.8F, velocity.x, .00001F);
        assertEquals(2.4F, velocity.y, .00001F);
        velocity.zero();
        redirected.advance(position, velocity, 13, environment);
        assertEquals(new Vector3f(3, 4, 0), velocity);
        final var tiny = parametric(json("{\"direction\":[0.000001,0,0]}"));
        tiny.advance(position, velocity, 13, environment);
        assertEquals(new Vector3f(), velocity);
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARAMETRIC_REFERENCE", matches = ".+")
    void matchesExecutedNativeParametricOverrides() throws Exception {
        final var reference = json(Files.readString(Path.of(System.getenv("STACKANVIL_PARAMETRIC_REFERENCE"))));
        for (final var element : reference.getAsJsonArray("cases")) {
            final var row = element.getAsJsonObject();
            final JsonObject definition = new JsonObject();
            for (final String field : List.of("position", "direction", "rotation")) {
                if (!row.get(field).isJsonNull()) {
                    definition.add(field.equals("position") ? "relative_position" : field, row.get(field));
                }
            }
            final var position = new Vector3f(7, 8, 9);
            final var velocity = vector(row, "velocity");
            final float rotation = parametric(definition).advance(position, velocity, 13, new BedrockMolang());
            final var expected = row.getAsJsonObject("result");
            compare(vector(expected, "position"), position);
            for (int axis = 0; axis < 3; axis++) {
                assertEquals(vector(expected, "velocity").get(axis), velocity.get(axis), .000001F);
            }
            assertEquals(expected.get("rotation").getAsFloat(), rotation);
        }
    }

    @Test
    void evaluatesFlipbookFramesBeforeBaseVerticalThenBaseHorizontal() throws Exception {
        final var declaration = json("""
                {"size":["t.a=1;return 1;","t.a=t.a+1;return 1;"],
                 "uv":{"texture_width":8,"texture_height":16,"flipbook":{
                   "base_UV":["t.a=t.a+1;return t.a;","t.a=t.a+1;return t.a;"],
                   "max_frame":"t.a=t.a+1;return 8;","size_UV":[4,5],"step_UV":[1,2]}},
                 "direction":{"mode":"custom","custom_direction":["t.a",0,1]}}
                """);
        final var billboard = BedrockParticleEffect.Billboard.read(declaration);
        final var environment = new BedrockMolang();
        for (int sample = 0; sample < 2; sample++) {
            final var facing = new Vector3f();
            final var view = billboard.sample(environment, 2, 1, new Vector3f(), facing);
            assertEquals(new BedrockParticleEffect.View(1, 1, .625F, .25F, 1.125F, .5625F), view);
            assertEquals(new Vector3f(5, 0, 1), facing);
        }
    }

    @Test
    void recoversTypedFlipbookFieldsWithoutEvaluatingTheirStrings() throws Exception {
        final var declaration = json("""
                {"uv":{"texture_width":8,"texture_height":16,"flipbook":{
                   "base_UV":[2,3],"max_frame":8,"frames_per_second":4,
                   "size_UV":[2,"t.a=7;return 2;"],"step_UV":[1,"t.a=7;return 2;"],"loop":1}},
                 "direction":{"mode":"custom","custom_direction":["t.a??9",0,1]}}
                """);
        final var billboard = BedrockParticleEffect.Billboard.read(declaration);
        final var facing = new Vector3f();
        final var view = billboard.sample(new BedrockMolang(), .25F, 1, new Vector3f(), facing);
        assertEquals(new BedrockParticleEffect.View(1, 1, .375F, .1875F, .625F, .25F), view);
        assertEquals(new Vector3f(9, 0, 1), facing);
        assertEquals(3, billboard.diagnostics().size());
        assertFalse(billboard.flipbook().loop());
    }

    @Test
    void ignoresOrdinaryUvWhenAnInvalidFlipbookSectionIsPresent() throws Exception {
        final var declaration = json("""
                {"uv":{"texture_width":8,"texture_height":16,"flipbook":[],
                   "uv":["t.a=7;return 2;",3],"uv_size":[4,5]},
                 "direction":{"mode":"custom","custom_direction":["t.a??9",0,1]}}
                """);
        final var billboard = BedrockParticleEffect.Billboard.read(declaration);
        final var facing = new Vector3f();
        assertNull(billboard.flipbook());
        assertEquals(new BedrockParticleEffect.View(1, 1, 0, 0, .125F, .0625F),
                billboard.sample(new BedrockMolang(), 2, 1, new Vector3f(), facing));
        assertEquals(new Vector3f(9, 0, 1), facing);
    }

    @Test
    void preservesExpressionBoundsWhileRecoveringFlipbookSyntax() throws Exception {
        final var declaration = json("""
                {"uv":{"flipbook":{"base_UV":["(",0],"max_frame":"("}}}
                """);
        final var billboard = BedrockParticleEffect.Billboard.read(declaration);
        assertEquals(new BedrockParticleEffect.View(1, 1, 0, 0, 1, 1),
                billboard.sample(new BedrockMolang(), 1, 1, new Vector3f(), new Vector3f()));
        final var flipbook = declaration.getAsJsonObject("uv").getAsJsonObject("flipbook");
        flipbook.addProperty("max_frame", "0".repeat(4097));
        assertThrows(IOException.class, () -> BedrockParticleEffect.Billboard.read(declaration));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_FLIPBOOK_REFERENCE", matches = ".+")
    void matchesNativeFlipbookReaderAndSharedComponentUpdates() throws Exception {
        final var reference = json(Files.readString(Path.of(System.getenv("STACKANVIL_PARTICLE_FLIPBOOK_REFERENCE"))));
        for (final var value : reference.getAsJsonArray("cases")) {
            final var row = value.getAsJsonObject();
            final var declared = BedrockParticleEffect.Billboard.read(row.getAsJsonObject("input"));
            assertEquals(row.get("flipbook").getAsBoolean(), declared.flipbook() != null, row.toString());
            int diagnostics = row.getAsJsonArray("logs").size();
            // Compiler admission failures do not always emit a native SDK log.
            for (final var rejected : row.getAsJsonArray("rejected")) {
                diagnostics += rejected.getAsInt();
            }
            assertEquals(diagnostics, declared.diagnostics().size(), row.toString());
            assertEquals(row.getAsJsonArray("inverseTextureSize").get(0).getAsFloat(), declared.inverseWidth());
            assertEquals(row.getAsJsonArray("inverseTextureSize").get(1).getAsFloat(), declared.inverseHeight());
            if (declared.flipbook() != null) {
                final var flipbook = declared.flipbook();
                assertEquals(row.getAsJsonArray("sizeUV").get(0).getAsFloat(), flipbook.sizeU());
                assertEquals(row.getAsJsonArray("sizeUV").get(1).getAsFloat(), flipbook.sizeV());
                assertEquals(row.getAsJsonArray("stepUV").get(0).getAsFloat(), flipbook.stepU());
                assertEquals(row.getAsJsonArray("stepUV").get(1).getAsFloat(), flipbook.stepV());
                assertEquals(row.get("fps").getAsFloat(), flipbook.fps());
                assertEquals(row.get("stretch").getAsBoolean(), flipbook.stretch());
                assertEquals(row.get("loop").getAsBoolean(), flipbook.loop());
            }
            for (final var point : row.getAsJsonArray("samples")) {
                final var sample = point.getAsJsonObject();
                final var environment = new BedrockMolang();
                environment.variable("particle_age", sample.get("age").getAsFloat());
                environment.variable("particle_lifetime", sample.get("lifetime").getAsFloat());
                final var facing = new Vector3f(0, 1, 0);
                final var actual = declared.sample(environment, sample.get("age").getAsFloat(),
                        sample.get("lifetime").getAsFloat(), vector(sample, "velocity"), facing);
                assertEquals(sample.getAsJsonArray("size").get(0).getAsFloat(), actual.width());
                assertEquals(sample.getAsJsonArray("size").get(1).getAsFloat(), actual.height());
                final var uv = sample.getAsJsonArray("uv");
                assertEquals(uv.get(0).getAsFloat(), actual.u0(), row.toString());
                assertEquals(uv.get(1).getAsFloat(), actual.v0(), row.toString());
                assertEquals(uv.get(2).getAsFloat(), actual.u1(), row.toString());
                assertEquals(uv.get(3).getAsFloat(), actual.v1(), row.toString());
                compare(vector(sample, "direction"), facing);
            }
        }
    }

    @Test
    void sharesBillboardTemporariesInNativeOrderWithoutLeakingAcrossSamples() throws Exception {
        final var declaration = new JsonObject();
        declaration.add("size", JsonParser.parseString("[\"t.a=(t.a??0)+2;return t.a;\",\"t.a=t.a+1;return t.a;\"]"));
        final var uv = new JsonObject();
        uv.addProperty("texture_width", 8);
        uv.addProperty("texture_height", 16);
        for (final String field : List.of("uv", "uv_size")) {
            uv.add(field, JsonParser.parseString("[\"t.a=t.a+1;return t.a;\",\"t.a=t.a+1;return t.a;\"]"));
        }
        declaration.add("uv", uv);
        final var direction = new JsonObject();
        direction.addProperty("mode", "custom");
        direction.add("custom_direction", JsonParser.parseString("[\"t.a=t.a+1;return t.a;\",\"t.a=t.a+1;return t.a;\",\"t.a\"]"));
        declaration.add("direction", direction);
        final var billboard = BedrockParticleEffect.Billboard.read(declaration);
        final var environment = new BedrockMolang();
        final var facing = new Vector3f(0, 1, 0);
        for (int sample = 0; sample < 2; sample++) {
            final var view = billboard.sample(environment, 0, 1, new Vector3f(), facing);
            assertEquals(2, view.width());
            assertEquals(3, view.height());
            assertEquals(.5F, view.u0());
            assertEquals(.3125F, view.v0());
            assertEquals(1.25F, view.u1());
            assertEquals(.75F, view.v1());
            assertEquals(new Vector3f(8, 9, 9), facing);
        }
    }

    @Test
    void simulatesInvisibleCarriersWithoutTexturesAndDispatchesTheirChildren() throws Exception {
        final var document = burst();
        final var definition = document.getAsJsonObject("particle_effect");
        final var render = definition.getAsJsonObject("description").getAsJsonObject("basic_render_parameters");
        render.addProperty("texture", "unused");
        render.addProperty("material", "particles_opaque");
        final var components = components(document);
        components.add("minecraft:emitter_rate_instant", json("{\"num_particles\":1}"));
        components.add("minecraft:particle_appearance_billboard", json("{\"size\":[0,0]}"));
        components.add("minecraft:particle_initialization", json("{\"per_render_expression\":\"v.renders=(v.renders??0)+1;\"}"));
        components.add("minecraft:particle_lifetime_expression", json("{\"max_lifetime\":1,\"expiration_expression\":\"v.renders>=3\"}"));
        components.add("minecraft:particle_lifetime_events", json("{\"timeline\":{\"0.13\":\"child\"}}"));
        components.add("minecraft:particle_expire_if_in_blocks", JsonParser.parseString("[\"minecraft:air\"]"));
        definition.add("events", json("{\"child\":{\"particle_effect\":{\"effect\":\"test:child\",\"type\":\"emitter\"}}}"));
        final var effect = BedrockParticleEffect.read(document);
        assertFalse(effect.renderable());
        assertTrue(BedrockParticleTexture.read(effect, BedrockResourceLibrary.read(Map.of())).isEmpty());
        assertEquals(1, effect.childEffects().size());
        final var actions = new ArrayList<BedrockParticleEvents.Action>();
        final var transform = BedrockParticleAttachment.Matrix.translation(new Vec3(2, 3, 4));
        final var emitter = effect.emitter(new BedrockMolang(), new Random(1), transform, (_, _, _) -> "minecraft:stone");
        emitter.dispatcher(actions::add);
        emitter.advance(0, 10, null, (_, _, _) -> List.of());
        assertEquals(1, emitter.size());
        assertEquals(0, BedrockParticleEffectTest.sample(emitter).getFirst().width());
        emitter.advance(100_000_000, 10, null, (_, _, _) -> List.of());
        assertTrue(actions.isEmpty());
        assertEquals(0, BedrockParticleEffectTest.sample(emitter).getFirst().height());
        emitter.advance(40_000_000, 10, null, (_, _, _) -> List.of());
        assertEquals(1, actions.size());
        final var child = assertInstanceOf(BedrockParticleEvents.Request.class, actions.getFirst());
        assertEquals(new Vector3f(2, 3, 4), child.position());
        BedrockParticleEffectTest.sample(emitter);
        emitter.advance(0, 10, null, (_, _, _) -> List.of());
        assertEquals(0, emitter.size());

        final var expired = effect.emitter(new BedrockMolang(), new Random(1), transform, (_, _, _) -> "minecraft:air");
        expired.dispatcher(_ -> fail());
        expired.advance(0, 10, null, (_, _, _) -> List.of());
        expired.advance(140_000_000, 10, null, (_, _, _) -> List.of());
        assertEquals(0, expired.size());
    }

    @Test
    void onlyOmitsTextureLoadingForTheStaticallyZeroArea() throws Exception {
        final var document = burst();
        final var resources = BedrockResourceLibrary.read(Map.of());
        for (final String size : List.of("[0,1]", "[1,-1]", "[0,\"v.size=v.size+1;\"]")) {
            components(document).add("minecraft:particle_appearance_billboard", json("{\"size\":" + size + "}"));
            final var effect = BedrockParticleEffect.read(document);
            assertFalse(effect.renderable());
            assertTrue(BedrockParticleTexture.read(effect, resources).isEmpty());
        }
        for (final String size : List.of("[1,1]", "[\"0\",\"0\"]", "[\"v.size\",1]")) {
            components(document).add("minecraft:particle_appearance_billboard", json("{\"size\":" + size + "}"));
            final var effect = BedrockParticleEffect.read(document);
            assertTrue(effect.renderable());
            assertThrows(IOException.class, () -> BedrockParticleTexture.read(effect, resources));
        }
        components(document).add("minecraft:particle_appearance_billboard", json("{\"size\":[0,0]}"));
        document.getAsJsonObject("particle_effect").getAsJsonObject("description")
                .getAsJsonObject("basic_render_parameters").addProperty("texture", "../unused");
        assertThrows(IOException.class, () -> BedrockParticleEffect.read(document));
    }

    @Test
    void distinguishesAbsentAndExplicitDirectionThresholdsAtFloatBoundaries() throws Exception {
        final var absent = BedrockParticleEffect.Billboard.read(new JsonObject());
        final var empty = BedrockParticleEffect.Billboard.read(json("{\"direction\":{}}"));
        final var explicitNull = BedrockParticleEffect.Billboard.read(json("{\"direction\":null}"));
        final var declared = BedrockParticleEffect.Billboard.read(json("{\"direction\":{\"min_speed_threshold\":0.1}}"));
        final var previous = new Vector3f(0, 1, 0);
        absent.sample(new BedrockMolang(), 0, 1, new Vector3f(.05F, 0, 0), previous);
        assertEquals(new Vector3f(0, 1, 0), previous);
        for (final var billboard : List.of(empty, explicitNull)) {
            previous.set(0, 1, 0);
            billboard.sample(new BedrockMolang(), 0, 1, new Vector3f(.05F, 0, 0), previous);
            assertEquals(new Vector3f(1, 0, 0), previous);
        }
        previous.set(0, 1, 0);
        declared.sample(new BedrockMolang(), 0, 1, new Vector3f(.1F, 0, 0), previous);
        assertEquals(new Vector3f(0, 1, 0), previous);
        declared.sample(new BedrockMolang(), 0, 1, new Vector3f(Math.nextUp(.1F), 0, 0), previous);
        assertEquals(new Vector3f(1, 0, 0), previous);
        previous.set(0, 1, 0);
        absent.sample(new BedrockMolang(), 0, 1, new Vector3f(.1F, 0, 0), previous);
        assertEquals(new Vector3f(1, 0, 0), previous);
    }

    @Test
    void keepsDirectionDefaultsAndUvReadOrderAfterInvalidDeclarations() throws Exception {
        final var document = burst();
        for (final var declaration : List.of(
                json("{\"direction\":false}"), json("{\"direction\":{\"mode\":\"custom\"}}"),
                json("{\"direction\":{\"mode\":\"unknown\",\"min_speed_threshold\":2}}"),
                json("{\"direction\":{\"mode\":\"custom\",\"custom_direction\":[2,3]}}"))) {
            declaration.add("size", JsonParser.parseString("[1,1]"));
            declaration.add("uv", json("{\"texture_width\":8,\"texture_height\":16,\"uv\":[2,3],\"uv_size\":[4,5]}"));
            components(document).add("minecraft:particle_appearance_billboard", declaration);
            final var effect = BedrockParticleEffect.read(document);
            assertFalse(effect.diagnostics().isEmpty());
            final var billboard = BedrockParticleEffect.Billboard.read(declaration);
            final var previous = new Vector3f(0, 1, 0);
            final var view = billboard.sample(new BedrockMolang(), 0, 1, new Vector3f(.05F, 0, 0), previous);
            if (billboard.direction().readUv()) {
                assertEquals(.25F, view.u0());
                assertEquals(.1875F, view.v0());
                assertEquals(.75F, view.u1());
                assertEquals(.5F, view.v1());
            } else {
                assertEquals(0, view.u0());
                assertEquals(0, view.v0());
                assertEquals(1, view.u1());
                assertEquals(1, view.v1());
            }
            assertEquals(billboard.direction().custom() ? new Vector3f() : new Vector3f(0, 1, 0), previous);
            final var emitter = effect.emitter(new BedrockMolang(), new Random(1), Vec3.ZERO);
            emitter.advance(0, 10, null, (_, _, _) -> List.of());
            assertEquals(2, BedrockParticleEffectTest.sample(emitter).size());
        }
    }

    @Test
    void readsOnlyActiveDirectionFieldsAndRetainsValidCustomAxes() throws Exception {
        final var derived = BedrockParticleEffect.Direction.read(json("{\"mode\":false,\"min_speed_threshold\":-2,\"custom_direction\":{}}"));
        assertFalse(derived.custom());
        assertEquals(4, derived.thresholdSquared());
        assertTrue(derived.diagnostics().isEmpty());
        for (final var speed : List.of(JsonParser.parseString("\"2\""), new JsonObject())) {
            final var value = new JsonObject();
            value.add("min_speed_threshold", speed);
            final var direction = BedrockParticleEffect.Direction.read(value);
            assertEquals(0, direction.thresholdSquared());
            assertFalse(direction.diagnostics().isEmpty());
        }
        final var custom = BedrockParticleEffect.Direction.read(json("{\"mode\":\"custom\",\"custom_direction\":[2,{},true]}"));
        final var previous = new Vector3f(0, 1, 0);
        custom.sample(new BedrockMolang(), new Vector3f(8, 9, 10), previous);
        assertEquals(new Vector3f(2, 0, 1), previous);
        assertEquals(1, custom.diagnostics().size());
        final var booleanSpeed = BedrockParticleEffect.Direction.read(json("{\"min_speed_threshold\":true}"));
        assertEquals(1, booleanSpeed.thresholdSquared());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_DIRECTION_REFERENCE", matches = ".+")
    void matchesNativeDirectionReaderAndItsBillboardSamples() throws Exception {
        final var fixture = json(Files.readString(Path.of(System.getenv("STACKANVIL_PARTICLE_DIRECTION_REFERENCE"))));
        for (final var element : fixture.getAsJsonArray("cases")) {
            final var expected = element.getAsJsonObject();
            final var billboard = BedrockParticleEffect.Billboard.read(expected.getAsJsonObject("input"));
            assertEquals(expected.get("mode").getAsInt() == 1, billboard.direction().custom());
            assertEquals(expected.get("thresholdSquared").getAsFloat(), billboard.direction().thresholdSquared());
            // Reader diagnostics describe rejected declarations, not later VM errors.
            final boolean rejected = expected.has("rejected") && !expected.getAsJsonArray("rejected").isEmpty()
                    ? expected.getAsJsonArray("rejected").get(0).getAsInt() != 0
                    : !expected.getAsJsonArray("logs").isEmpty();
            assertEquals(!rejected, billboard.direction().diagnostics().isEmpty());
            for (final var sample : expected.getAsJsonArray("samples")) {
                final var nativeView = sample.getAsJsonObject();
                final var previous = new Vector3f(0, 1, 0);
                final var view = billboard.sample(new BedrockMolang(), .5F, 1, vector(nativeView, "velocity"), previous);
                compare(vector(nativeView, "direction"), previous);
                final var size = nativeView.getAsJsonArray("size");
                final var uv = nativeView.getAsJsonArray("uv");
                assertEquals(size.get(0).getAsFloat(), view.width());
                assertEquals(size.get(1).getAsFloat(), view.height());
                assertEquals(uv.get(0).getAsFloat(), view.u0());
                assertEquals(uv.get(1).getAsFloat(), view.v0());
                assertEquals(uv.get(2).getAsFloat(), view.u1());
                assertEquals(uv.get(3).getAsFloat(), view.v1());
            }
        }
        assertFalse(fixture.getAsJsonArray("cases").isEmpty());
    }

    @Test
    void recoversRejectedCustomExpressionsWithoutDiscardingTheirNeighborsOrEmitter() throws Exception {
        for (final String expression : List.of("(", "1+", "1;2", ";", "t.a=t.b=3;return t.a;")) {
            final var direction = json("{\"mode\":\"custom\",\"custom_direction\":[2,0,4]}");
            direction.getAsJsonArray("custom_direction").set(1, new JsonPrimitive(expression));
            final var document = burst();
            components(document).getAsJsonObject("minecraft:particle_appearance_billboard").add("direction", direction);
            final var effect = BedrockParticleEffect.read(document);
            assertEquals(1, effect.diagnostics().size());
            final var emitter = effect.emitter(new BedrockMolang(), new Random(1), Vec3.ZERO);
            emitter.advance(0, 10, null, (_, _, _) -> List.of());
            assertEquals(2, BedrockParticleEffectTest.sample(emitter).size());
            for (final var visual : BedrockParticleEffectTest.sample(emitter)) {
                assertEquals(new Vector3f(2, 0, 4).div((float) Math.sqrt(20)), visual.direction());
            }
        }
    }

    @Test
    void evaluatesNestedParticleDirectionWithoutReplacingItWithZero() throws IOException {
        final var direction = json("""
                {"mode":"custom","custom_direction":[2,0,4]}
                """);
        direction.getAsJsonArray("custom_direction").set(1, new JsonPrimitive("(".repeat(70) + "3" + ")".repeat(70)));
        final var result = new Vector3f();
        BedrockParticleEffect.Direction.read(direction).sample(new BedrockMolang(), new Vector3f(), result);
        assertEquals(new Vector3f(2, 3, 4), result);
    }

    @Test
    void keepsExpressionBoundsSeparateFromRecoverableSyntaxErrors() {
        for (final String expression : List.of("0+".repeat(3000) + "0", "(".repeat(1024) + "1" + ")".repeat(1024),
                "1+".repeat(1000) + "1")) {
            final var direction = json("{\"mode\":\"custom\",\"custom_direction\":[2,0,4]}");
            direction.getAsJsonArray("custom_direction").set(1, new JsonPrimitive(expression));
            assertThrows(IOException.class, () -> BedrockParticleEffect.Direction.read(direction));
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_EXPRESSION_REFERENCE", matches = ".+")
    void matchesNativeCustomExpressionRecoveryAndNumericOverflow() throws Exception {
        final var fixture = json(Files.readString(Path.of(System.getenv("STACKANVIL_PARTICLE_EXPRESSION_REFERENCE"))));
        for (final var element : fixture.getAsJsonArray("cases")) {
            final var expected = element.getAsJsonObject();
            final var billboard = BedrockParticleEffect.Billboard.read(expected.getAsJsonObject("input"));
            for (final var sample : expected.getAsJsonArray("samples")) {
                final var nativeView = sample.getAsJsonObject();
                final var direction = new Vector3f(0, 1, 0);
                final var view = billboard.sample(new BedrockMolang(), .5F, 1, vector(nativeView, "velocity"), direction);
                compare(vector(nativeView, "direction"), direction);
                final var uv = nativeView.getAsJsonArray("uv");
                assertEquals(uv.get(0).getAsFloat(), view.u0());
                assertEquals(uv.get(1).getAsFloat(), view.v0());
                assertEquals(uv.get(2).getAsFloat(), view.u1());
                assertEquals(uv.get(3).getAsFloat(), view.v1());
            }
        }
        assertFalse(fixture.getAsJsonArray("cases").isEmpty());
    }

    @Test
    void reevaluatesCustomDirectionInOrderBeforeRenderNormalization() throws Exception {
        final var component = json("""
                {"facing_camera_mode":"direction_x","direction":{"mode":"custom","custom_direction":[
                "v.samples=v.samples+1;return v.samples*2;","v.samples/4",-3]}}
                """);
        final var billboard = BedrockParticleEffect.Billboard.read(component);
        final var environment = new BedrockMolang();
        environment.variable("samples", 0);
        final var direction = new Vector3f(0, 1, 0);
        for (int sample = 1; sample <= 3; sample++) {
            billboard.sample(environment, sample * .1F, 1, new Vector3f(0, 20, 0), direction);
            assertEquals(new Vector3f(sample * 2, sample * .25F, -3), direction);
        }

        final var document = burst();
        component.getAsJsonObject("direction").add("custom_direction", JsonParser.parseString("[0,0,\"v.particle_age<0.2?-2:4\"]"));
        components(document).add("minecraft:particle_appearance_billboard", component);
        final var emitter = BedrockParticleEffect.read(document).emitter(new BedrockMolang(), new Random(1), Vec3.ZERO);
        emitter.advance(0, 10, null, (_, _, _) -> List.of());
        final var initial = BedrockParticleEffectTest.sample(emitter);
        assertEquals(2, initial.size());
        for (final var visual : initial) {
            assertEquals(new Vector3f(0, 0, -1), visual.direction());
        }
        for (int update = 0; update < 3; update++) {
            emitter.advance(100_000_000, 10, null, (_, _, _) -> List.of());
        }
        final var updated = BedrockParticleEffectTest.sample(emitter);
        assertEquals(2, updated.size());
        for (final var visual : updated) {
            assertEquals(new Vector3f(0, 0, 1), visual.direction());
        }
    }

    @Test
    void decodesTheSameParticlePixelsFromPngAndTga() throws Exception {
        final var image = new BufferedImage(3, 2, BufferedImage.TYPE_INT_ARGB);
        final byte[] tga = new byte[18 + 3 * 2 * 4];
        tga[2] = 2;
        tga[12] = 3;
        tga[14] = 2;
        tga[16] = 32;
        tga[17] = 0x28;
        final var pixels = ByteBuffer.wrap(tga).order(ByteOrder.LITTLE_ENDIAN);
        pixels.position(18);
        for (int y = 0; y < 2; y++) {
            for (int x = 0; x < 3; x++) {
                final int color = (127 + y * 127) << 24 | x * 100 << 16 | y * 120 << 8 | 99;
                image.setRGB(x, y, color);
                pixels.putInt(color);
            }
        }
        final var png = new ByteArrayOutputStream();
        ImageIO.write(image, "png", png);
        for (final byte[] bytes : List.of(tga, png.toByteArray())) {
            final var decoded = BedrockParticleTexture.read(bytes);
            assertEquals(image.getWidth(), decoded.getWidth());
            assertEquals(image.getHeight(), decoded.getHeight());
            for (int y = 0; y < 2; y++) {
                for (int x = 0; x < 3; x++) {
                    assertEquals(image.getRGB(x, y), decoded.getRGB(x, y));
                }
            }
        }
        assertThrows(IOException.class, () -> BedrockParticleTexture.read(Arrays.copyOf(tga, tga.length - 1)));
    }

    @Test
    void sharesParticleVariablesThroughTheEmitterAndPreservesActorQueries() throws Exception {
        final JsonObject document = burst();
        final var components = components(document);
        components.add("minecraft:particle_initialization", json("""
                {"creation_expression":"v.phase=0;", "per_render_expression":"v.phase=v.phase+1;"}
                """));
        components.add("minecraft:particle_appearance_billboard", json("""
                {"size":["v.phase+q.ground_speed",0.25],"facing_camera_mode":"rotate_xyz"}
                """));
        final var environment = new BedrockMolang();
        environment.variable("phase", 9);
        final var emitter = BedrockParticleEffect.read(document).emitter(environment.copy(), new Random(1), Vec3.ZERO);
        emitter.queryContext(new BedrockParticleAttachment(Vec3.ZERO, 180, null, null, Map.of("ground_speed", 2F)), Vec3.ZERO);
        emitter.advance(0, 10, null, (_, _, _) -> List.of());
        final var first = BedrockParticleEffectTest.sample(emitter);
        assertEquals(2, first.size());
        // Native particles bind into the emitter's variable map, so each render sees the previous particle's write.
        assertEquals(3, first.get(0).width());
        assertEquals(4, first.get(1).width());
        emitter.advance(50_000_000, 8, null, (_, _, _) -> List.of());
        assertEquals(5, BedrockParticleEffectTest.sample(emitter).getFirst().width());
        assertEquals(9, environment.evaluate(BedrockMolang.Program.parse(JsonParser.parseString("\"v.phase\""), 0), 0));
    }

    @Test
    void retainsBirthOriginAndWaitsForFreeCapacityOnTheNextUpdate() throws Exception {
        final var document = burst();
        final var components = components(document);
        components.remove("minecraft:emitter_rate_instant");
        components.add("minecraft:emitter_rate_steady", json("{\"spawn_rate\":10,\"max_particles\":1}"));
        components.add("minecraft:particle_lifetime_expression", json("{\"max_lifetime\":0.1}"));
        final var emitter = BedrockParticleEffect.read(document).emitter(new BedrockMolang(), new Random(2), Vec3.ZERO);
        final var first = new Vec3(1, 2, 3);
        final var second = new Vec3(4, 5, 6);
        emitter.advance(100_000_000, 1, new BedrockParticleAttachment(first, 180, null, null, Map.of()), (_, _, _) -> List.of());
        assertEquals(new Vector3f((float) first.x, (float) first.y, (float) first.z), BedrockParticleEffectTest.sample(emitter).getFirst().position());
        emitter.advance(50_000_000, 0, new BedrockParticleAttachment(second, 180, null, null, Map.of()), (_, _, _) -> List.of());
        assertEquals(0, emitter.size());
        emitter.advance(50_000_000, 1, new BedrockParticleAttachment(second, 180, null, null, Map.of()), (_, _, _) -> List.of());
        assertEquals(1, emitter.size());
        assertEquals(new Vector3f((float) second.x, (float) second.y, (float) second.z), BedrockParticleEffectTest.sample(emitter).getFirst().position());
        for (int index = 0; index < 3; index++) {
            emitter.advance(100_000_000, 0, new BedrockParticleAttachment(second, 180, null, null, Map.of()), (_, _, _) -> List.of());
        }
        assertEquals(0, emitter.size());
        assertFalse(emitter.alive());
    }

    @Test
    void retainsNativeSteadyRateUntilTheNextEmission() throws Exception {
        final var document = burst();
        final var components = components(document);
        components.remove("minecraft:emitter_rate_instant");
        components.add("minecraft:emitter_rate_steady", json("{\"spawn_rate\":\"v.rate\",\"max_particles\":50}"));
        components.add("minecraft:emitter_lifetime_once", json("{\"active_time\":10}"));
        components.add("minecraft:particle_lifetime_expression", json("{\"max_lifetime\":10}"));
        final var environment = new BedrockMolang();
        final var emitter = BedrockParticleEffect.read(document).emitter(environment, new Random(3), Vec3.ZERO);
        final long[] deltas = {62_500_000, 62_500_000, 62_500_000, 93_750_000, 50_000_000};
        final float[] rates = {8, 1, 16, 16, 2};
        final int[] counts = {0, 1, 1, 1, 1};
        for (int index = 0; index < deltas.length; index++) {
            environment.variable("rate", rates[index]);
            emitter.advance(deltas[index], 50, null, (_, _, _) -> List.of());
            assertEquals(counts[index], emitter.size());
        }
    }

    @Test
    void expiresPortalParticlesWhenTheyReachThePlaneFromThePositiveSide() throws Exception {
        final var document = burst();
        final var components = components(document);
        components.add("minecraft:particle_kill_plane", JsonParser.parseString("[1,0,0,0]"));
        components.add("minecraft:emitter_shape_point", json("{\"offset\":[0.5,0,0],\"direction\":[-1,0,0]}"));
        components.addProperty("minecraft:particle_initial_speed", 1);
        final var emitter = BedrockParticleEffect.read(document).emitter(new BedrockMolang(), new Random(2), new Vec3(8, 0, 0));
        emitter.advance(250_000_000L, 10, null, (_, _, _) -> List.of());
        assertEquals(2, emitter.size());
        emitter.advance(250_000_000L, 10, null, (_, _, _) -> List.of());
        assertEquals(0, emitter.size());
    }

    @Test
    void resolvesSharedParticleAtlasesWithoutTreatingThemAsPackImages() {
        assertEquals(TextureAtlas.LOCATION_ITEMS, BedrockParticlePlayback.sharedAtlas("atlas.items"));
        assertEquals(TextureAtlas.LOCATION_BLOCKS, BedrockParticlePlayback.sharedAtlas("atlas.terrain"));
        assertNull(BedrockParticlePlayback.sharedAtlas("textures/particle/particles"));
    }

    @Test
    void rejectsComponentsThatNeedAnotherRuntime() throws Exception {
        final var document = burst();
        components(document).add("minecraft:particle_appearance_billboard", json("{\"facing_camera_mode\":\"invalid\"}"));
        assertThrows(IOException.class, () -> BedrockParticleEffect.read(document));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_REFERENCE", matches = ".+")
    void matchesNativeDynamicMotionAndAngularUpdates() throws Exception {
        final var cases = fixture("native-particle-motion-result.json").getAsJsonArray("cases");
        for (final var row : cases) {
            final var config = row.getAsJsonObject().getAsJsonObject("config");
            final var expected = row.getAsJsonObject().getAsJsonObject("values");
            final var motion = new JsonObject();
            motion.add("linear_acceleration", config.get("acceleration"));
            motion.add("linear_drag_coefficient", config.get("drag"));
            motion.add("rotation_acceleration", config.get("rotation_acceleration"));
            motion.add("rotation_drag_coefficient", config.get("rotation_drag"));
            final var components = new JsonObject();
            components.add("minecraft:particle_motion_dynamic", motion);
            final var parsed = BedrockParticleEffect.Motion.read(new ParticleComponents(GsonTrees.toViaVersion(components).getAsJsonObject()).dynamic());
            final var environment = new BedrockMolang();
            final var position = vector(config, "position");
            final var velocity = vector(config, "velocity");
            final long nanos = config.get("nanos").getAsLong();
            parsed.advance(position, velocity, nanos, environment);
            compare(vector(expected, "position"), position);
            compare(vector(expected, "velocity"), velocity);
            final var spin = parsed.spin(config.get("rotation").getAsFloat(), config.get("rotation_speed").getAsFloat(), nanos, environment);
            assertEquals(expected.get("rotation").getAsFloat(), spin.angle());
            assertEquals(expected.get("rotation_speed").getAsFloat(), spin.speed());
        }
        assertEquals(200, cases.size());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_REFERENCE", matches = ".+")
    void matchesNativeRectanglesFlipbooksAndVelocityThresholds() throws Exception {
        final var cases = fixture("native-particle-billboard-result.json").getAsJsonArray("cases");
        for (final var row : cases) {
            final var config = row.getAsJsonObject().getAsJsonObject("config");
            final var expected = row.getAsJsonObject().getAsJsonObject("values");
            final var value = new JsonObject();
            value.add("size", config.has("size") ? config.get("size") : JsonParser.parseString("[-2,0.4]"));
            value.addProperty("facing_camera_mode", "rotate_xyz");
            final var direction = json("{\"mode\":\"derive_from_velocity\"}");
            // The native fixture's threshold is the reader's already squared runtime field.
            direction.addProperty("min_speed_threshold", Math.sqrt(config.has("threshold") ? config.get("threshold").getAsFloat() : .01F));
            if (config.has("mode") && config.get("mode").getAsInt() == 1) {
                direction.addProperty("mode", "custom");
                direction.add("custom_direction", JsonParser.parseString("[-0.5,0.25,2]"));
            }
            value.add("direction", direction);
            final var uv = json("{\"texture_width\":128,\"texture_height\":64,\"uv\":[16,24],\"uv_size\":[-8,4]}");
            if (!config.has("flipbook") || config.get("flipbook").getAsBoolean()) {
                final var flip = json("{\"base_UV\":[56,12],\"size_UV\":[8,4],\"step_UV\":[-8,2]}");
                flip.add("max_frame", config.get("max_frame"));
                flip.add("stretch_to_lifetime", config.get("stretch"));
                flip.add("loop", config.get("loop"));
                flip.addProperty("frames_per_second", config.has("fps") ? config.get("fps").getAsFloat() : 8);
                uv.add("flipbook", flip);
            }
            value.add("uv", uv);
            final var declared = BedrockParticleEffect.Billboard.read(value);
            final var parsed = new BedrockParticleEffect.Billboard(declared.size(), declared.uv(), declared.uvSize(),
                    declared.inverseWidth(), declared.inverseHeight(), declared.flipbook(), declared.mode(),
                    new BedrockParticleEffect.Direction(declared.direction().custom(), declared.direction().vector(),
                            config.has("threshold") ? config.get("threshold").getAsFloat() : .01F, true, List.of()), declared.diagnostics());
            final var velocity = config.has("velocity") ? vector(config, "velocity") : new Vector3f(2, -1, 3);
            final var previous = config.has("previous_direction") ? vector(config, "previous_direction") : new Vector3f(0, 1, 0);
            final var view = parsed.sample(new BedrockMolang(), config.get("age").getAsFloat(), config.get("lifetime").getAsFloat(), velocity, previous);
            final var size = expected.getAsJsonArray("size");
            final var coords = expected.getAsJsonArray("uv");
            assertEquals(size.get(0).getAsFloat(), view.width());
            assertEquals(size.get(1).getAsFloat(), view.height());
            assertEquals(coords.get(0).getAsFloat(), view.u0());
            assertEquals(coords.get(1).getAsFloat(), view.v0());
            assertEquals(coords.get(2).getAsFloat(), view.u1());
            assertEquals(coords.get(3).getAsFloat(), view.v1());
            compare(vector(expected, "direction"), previous);
        }
        assertEquals(492, cases.size());
    }

    private static void compare(final Vector3f expected, final Vector3f actual) {
        for (int index = 0; index < 3; index++) {
            assertEquals(expected.get(index), actual.get(index));
        }
    }

    private static Vector3f vector(final JsonObject value, final String name) {
        final var array = value.getAsJsonArray(name);
        return new Vector3f(array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat());
    }

    private static JsonObject fixture(final String name) throws IOException {
        return json(Files.readString(Path.of(System.getenv("STACKANVIL_PARTICLE_REFERENCE")).resolve(name)));
    }

    private static JsonObject json(final String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static JsonObject components(final JsonObject document) {
        return document.getAsJsonObject("particle_effect").getAsJsonObject("components");
    }
    /** Inspect a complete component sample independently of native render-frame scheduling. */

    static List<BedrockParticleEffect.Visual> sample(final BedrockParticleEffect.Emitter emitter) {
        return emitter.visuals(new BedrockParticleInterpolation.Frame(true, false, true, 1, 1));
    }

    static JsonObject burst() {
        return json("""
                {"particle_effect":{"description":{"identifier":"test:burst","basic_render_parameters":{
                "material":"particles_blend","texture":"textures/particles/test"}},"components":{
                "minecraft:emitter_lifetime_once":{"active_time":0.5},"minecraft:emitter_rate_instant":{"num_particles":2},
                "minecraft:emitter_shape_point":{"direction":[0,1,0]},"minecraft:particle_initial_speed":0,
                "minecraft:particle_lifetime_expression":{"max_lifetime":1},
                "minecraft:particle_motion_dynamic":{},"minecraft:particle_appearance_billboard":{"size":[0.5,0.25]}}}}
                """);
    }

}
