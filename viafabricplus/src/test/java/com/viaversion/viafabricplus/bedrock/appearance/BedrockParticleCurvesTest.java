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

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.viaversion.viafabricplus.bedrock.json.GsonTrees;
import net.minecraft.world.phys.Vec3;
import net.pistonmaster.cubeconverter.particle.ParticleCurves;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;

final class BedrockParticleCurvesTest {

    @Test
    void linearNodesInterpolateInsideTheAuthoredRange() throws IOException {
        final var environment = new BedrockMolang();
        curves(json("""
                {"variable.size":{"type":"linear","nodes":[1,3],"input":0.5,"horizontal_range":2}}
                """)).apply(environment);
        assertEquals(1.5F, evaluate(environment, "v.size"));
    }

    @Test
    void samplesPastTheFirst256CurveNodes() throws IOException {
        final var definition = json("""
                {"variable.size":{"type":"linear","nodes":[],"input":1}}
                """);
        final var nodes = definition.getAsJsonObject("variable.size").getAsJsonArray("nodes");
        for (int i = 0; i <= 256; i++) {
            nodes.add(i);
        }
        final var environment = new BedrockMolang();
        curves(definition).apply(environment);
        assertEquals(256, evaluate(environment, "v.size"));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_REFERENCE", matches = ".+")
    void matchesCurvesExecutedFromTheTargetClient() throws Exception {
        final var fixture = json(Files.readString(Path.of(System.getenv("STACKANVIL_PARTICLE_REFERENCE"))
                .resolve("native-particle-curves-result.json")));
        for (final var element : fixture.getAsJsonArray("cases")) {
            final var row = element.getAsJsonObject();
            final var curve = new JsonObject();
            curve.add("type", row.get("type"));
            curve.add("nodes", row.get("nodes"));
            curve.add("input", row.get("input"));
            if (row.has("range")) {
                curve.add("horizontal_range", row.get("range"));
            }
            final var curves = new JsonObject();
            curves.add("variable.native", curve);
            final var environment = new BedrockMolang();
            environment.variable("native", 7);
            curves(curves).apply(environment);
            final float expected = row.get("value").isJsonNull() ? 7 : row.get("value").getAsFloat();
            assertEquals(expected, evaluate(environment, "v.native"), row.toString());
        }
    }

    @Test
    void evaluatesCurvesBeforeRenderScriptsInTheSharedEmitterState() throws Exception {
        final var document = BedrockParticleEffectTest.burst();
        final var effect = document.getAsJsonObject("particle_effect");
        effect.add("curves", json("""
                {"variable.size":{"type":"linear","nodes":[0,2],"input":"v.particle_age"}}
                """));
        final var components = effect.getAsJsonObject("components");
        components.add("minecraft:particle_initialization", json("""
                {"creation_expression":"v.renders=0;","per_render_expression":"v.renders=v.renders+1;v.size=v.size+v.renders;"}
                """));
        components.add("minecraft:particle_appearance_billboard", json("""
                {"size":["v.size",0.25]}
                """));
        final var environment = new BedrockMolang();
        environment.variable("size", 99);
        final var emitter = BedrockParticleEffect.read(document).emitter(environment, new Random(1), Vec3.ZERO);
        emitter.advance(100_000_000, 10, null, (_, _, _) -> List.of());
        // The curve resets v.size for each particle, while v.renders accumulates in the emitter's variables.
        assertEquals(List.of(1.2F, 2.2F), widths(BedrockParticleEffectTest.sample(emitter)));
        assertEquals(List.of(3.2F, 4.2F), widths(BedrockParticleEffectTest.sample(emitter)));
        emitter.advance(100_000_000, 10, null, (_, _, _) -> List.of());
        assertEquals(List.of(5.4F, 6.4F), widths(BedrockParticleEffectTest.sample(emitter)));
        assertEquals(6.4F, evaluate(environment, "v.size"));
    }

    @Test
    void preservesNativeNodeEvaluationOrderAndCurveDependencies() throws Exception {
        final var environment = new BedrockMolang();
        environment.variable("order", 0);
        final var curves = curves(json("""
                {"variable.z":{"type":"linear","nodes":["v.order=v.order*10+1;return 3;","v.order=v.order*10+2;return 9;"],"input":"v.a"},
                 "variable.a":{"type":"linear","nodes":[0,1],"input":0.5}}
                """));
        curves.apply(environment);
        assertEquals(6, evaluate(environment, "v.z"));
        assertEquals(21, evaluate(environment, "v.order"));
        environment.variable("order", 0);
        curves(json("""
                {"v.b":{"type":"bezier","nodes":["v.order=v.order*10+1;return 1;","v.order=v.order*10+2;return 2;",
                "v.order=v.order*10+3;return 3;","v.order=v.order*10+4;return 4;"],"input":-1}}
                """)).apply(environment);
        assertEquals(1, evaluate(environment, "v.b"));
        assertEquals(4321, evaluate(environment, "v.order"));
    }

    @Test
    void appliesDynamicRangesAndLeavesEmptyChainsUnchanged() throws Exception {
        final var curves = curves(json("""
                {"v.size":{"type":"linear","nodes":[2,10],"input":1,"horizontal_range":"v.range"},
                 "v.empty":{"type":"bezier_chain","nodes":{"0":{"value":3}},"input":0.5}}
                """));
        final var environment = new BedrockMolang();
        environment.variable("empty", 9);
        environment.variable("range", 2);
        curves.apply(environment);
        assertEquals(6, evaluate(environment, "v.size"));
        assertEquals(9, evaluate(environment, "v.empty"));
        environment.variable("range", -1);
        curves.apply(environment);
        assertEquals(10, evaluate(environment, "v.size"));
    }

    @Test
    void rejectsMalformedCurvesBeforeStartingPlayback() {
        for (final String value : List.of(
                "[]", "{\"v.a\":null}", "{\"a\":{\"type\":\"linear\",\"nodes\":[1]}}",
                "{\"v.a\":{\"type\":\"unknown\",\"nodes\":[]}}",
                "{\"v.a\":{\"type\":\"bezier\",\"nodes\":[1,2]}}",
                "{\"v.a\":{\"type\":\"bezier_chain\",\"nodes\":{\"nan\":{\"value\":1}}}}",
                "{\"v.a\":{\"type\":\"bezier_chain\",\"nodes\":{\"0\":{\"slope\":\"v.slope\"}}}}")) {
            final var document = BedrockParticleEffectTest.burst();
            document.getAsJsonObject("particle_effect").add("curves", JsonParser.parseString(value));
            assertThrows(IOException.class, () -> BedrockParticleEffect.read(document));
        }
    }

    @Test
    void samplesTheBezierNodesOfEachParticleFormatWhenDrawing() throws Exception {
        final var document = BedrockParticleEffectTest.burst();
        final var effect = document.getAsJsonObject("particle_effect");
        effect.add("curves", json("""
                {"variable.width":{"type":"bezier_chain","input":0.5,
                 "nodes":{"0":{"value":7,"left_value":0,"right_value":2,"slope":0},
                          "1":{"value":7,"left_value":4,"right_value":9,"slope":0}}}}
                """));
        effect.getAsJsonObject("components").add("minecraft:particle_appearance_billboard",
                json("""
                        {"size":["v.width",0.25]}
                        """));
        document.addProperty("format_version", "1.20.79");
        final var old = BedrockParticleEffect.read(document).emitter(new BedrockMolang(), new Random(1), Vec3.ZERO);
        old.advance(100_000_000, 10, null, (_, _, _) -> List.of());
        assertEquals(List.of(3F, 3F), widths(BedrockParticleEffectTest.sample(old)));

        document.addProperty("format_version", "1.20.80");
        final var current = BedrockParticleEffect.read(document).emitter(new BedrockMolang(), new Random(1), Vec3.ZERO);
        current.advance(100_000_000, 10, null, (_, _, _) -> List.of());
        assertEquals(List.of(7F, 7F), widths(BedrockParticleEffectTest.sample(current)));
    }

    private static BedrockParticleCurves curves(final JsonObject source) throws IOException {
        return BedrockParticleCurves.compile(ParticleCurves.DECODER.decode(GsonTrees.toViaVersion(source)));
    }

    private static float evaluate(final BedrockMolang environment, final String expression) throws IOException {
        return environment.evaluate(BedrockMolang.Program.parse(new JsonPrimitive(expression), 0), 0);
    }

    private static JsonObject json(final String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static List<Float> widths(final List<BedrockParticleEffect.Visual> visuals) {
        return visuals.stream().map(BedrockParticleEffect.Visual::width).toList();
    }

}
