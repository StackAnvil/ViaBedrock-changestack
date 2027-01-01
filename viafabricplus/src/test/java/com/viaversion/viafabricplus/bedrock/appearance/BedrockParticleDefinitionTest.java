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

import com.google.gson.JsonElement;
import com.viaversion.viafabricplus.bedrock.json.GsonTrees;
import net.pistonmaster.cubeconverter.particle.ParticleDocument;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.file.Files;
import java.nio.file.Path;

final class BedrockParticleDefinitionTest {

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_REFERENCE", matches = ".+")
    void matchesReferenceDefinitionsThroughTheLicensedAssetLoader() throws Exception {
        final Path root = Path.of(System.getenv("STACKANVIL_PARTICLE_REFERENCE"));
        final var library =
                BedrockBuiltinAssets.index(
                        "1.26.51.1", NativeAssetFixture.read(root.resolve("package-assets")));
        int count = 0;
        try (var files = Files.list(root.resolve("decoded-particles"))) {
            for (final Path expected
                    : files.filter(path -> path.toString().endsWith(".json")).toList()) {
                equivalent(
                        JsonParser.parseString(Files.readString(expected)),
                        library.particle("particles/" + expected.getFileName()));
                count++;
            }
        }
        assertEquals(115, count);
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PARTICLE_REFERENCE", matches = ".+")
    void matchesLicensedVersionedOverlayDefinitions() throws Exception {
        final Path root = Path.of(System.getenv("STACKANVIL_PARTICLE_REFERENCE"));
        final var paths =
                JsonParser.parseString(
                                Files.readString(root.resolve("overlay-particle-reference.json")))
                        .getAsJsonArray();
        for (final var path : paths) {
            final String relative = path.getAsString();
            equivalent(
                    JsonParser.parseString(
                            Files.readString(
                                    root.resolve("decoded-overlay-particles").resolve(relative))),
                    GsonTrees.toMinecraft(ParticleDocument.read(
                            Files.readAllBytes(
                                    root.resolve("overlay-package-unpacked").resolve(relative)))));
        }
        assertEquals(108, paths.size());
    }

    private static void equivalent(final JsonElement expected, final JsonElement actual) {
        if (expected.isJsonObject()) {
            assertTrue(actual.isJsonObject());
            assertEquals(expected.getAsJsonObject().keySet(), actual.getAsJsonObject().keySet());
            for (final var entry : expected.getAsJsonObject().entrySet()) {
                equivalent(entry.getValue(), actual.getAsJsonObject().get(entry.getKey()));
            }
        } else if (expected.isJsonArray()) {
            assertTrue(actual.isJsonArray());
            assertEquals(expected.getAsJsonArray().size(), actual.getAsJsonArray().size());
            for (int i = 0; i < expected.getAsJsonArray().size(); i++) {
                equivalent(expected.getAsJsonArray().get(i), actual.getAsJsonArray().get(i));
            }
        } else if (expected.isJsonPrimitive() && expected.getAsJsonPrimitive().isNumber()) {
            assertTrue(actual.isJsonPrimitive() && actual.getAsJsonPrimitive().isNumber());
            final double value = expected.getAsDouble();
            // The reference exporter prints float32 values with seven significant digits.
            assertEquals(value, actual.getAsDouble(), Math.max(1E-7, Math.abs(value) * 6E-7));
        } else {
            assertEquals(expected, actual);
        }
    }

}
