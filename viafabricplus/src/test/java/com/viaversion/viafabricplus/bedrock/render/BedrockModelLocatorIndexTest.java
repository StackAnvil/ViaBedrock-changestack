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

import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockModelLocatorIndexTest {

    @Test
    void waitsForNamedEffectsAndParsesEachFileOnceForAllGeometries() {
        final AtomicInteger listings = new AtomicInteger();
        final AtomicInteger parses = new AtomicInteger();
        final JsonObject document = modern(model("geometry.first", 1), model("geometry.second", 2));
        final var index = new BedrockModelLocatorIndex(() -> {
            listings.incrementAndGet();
            return List.of(new BedrockModelLocatorIndex.Document("models/two.json", () -> {
                parses.incrementAndGet();
                return document;
            }));
        }, (_, _) -> fail("Valid model rejected"));

        assertNull(index.get("geometry.first", null));
        assertNull(index.get("geometry.first", "  "));
        assertEquals(0, listings.get());
        for (int frame = 0; frame < 144; frame++) {
            assertEquals(-9F, index.get("geometry.first", "touch").x());
            assertEquals(-8F, index.get("geometry.second", "touch").x());
            assertNull(index.get("geometry.missing", "touch"));
            assertNull(index.get("geometry.first", "missing"));
        }
        assertEquals(1, listings.get());
        assertEquals(1, parses.get());
    }

    @Test
    void clearRetriesMissingLocatorsAndLoadsReplacementGeneration() {
        final AtomicInteger parses = new AtomicInteger();
        final AtomicReference<JsonObject> document = new AtomicReference<>(modern());
        final var index = new BedrockModelLocatorIndex(() -> List.of(
                new BedrockModelLocatorIndex.Document("models/replaced.json", () -> {
                    parses.incrementAndGet();
                    return document.get();
                })), (_, _) -> fail("Valid model rejected"));
        assertNull(index.get("geometry.actor", "touch"));
        document.set(modern(model("geometry.actor", 4)));
        assertNull(index.get("geometry.actor", "touch"));
        assertEquals(1, parses.get());
        index.clear();
        assertEquals(-6F, index.get("geometry.actor", "touch").x());
        assertEquals(2, parses.get());
    }

    @Test
    void preservesFormerScanResultsAcrossOverridesDuplicatesAndMalformedModels() {
        final List<JsonObject> documents = new ArrayList<>();
        documents.add(modern(model("geometry.override", 1), model("geometry.clear", 2),
                model("geometry.mixed", 3), model("geometry.invalid_identity", 4)));
        final JsonObject legacy = new JsonObject();
        legacy.add("geometry.legacy", model("geometry.legacy", 5));
        documents.add(legacy);
        documents.add(modern(model("geometry.override", 6), model("geometry.duplicate", 7), model("geometry.duplicate", 8)));
        documents.add(modern(empty("geometry.clear")));
        final JsonObject malformed = model("geometry.override", 9);
        malformed.getAsJsonArray("bones").get(0).getAsJsonObject().getAsJsonObject("locators")
                .getAsJsonObject("touch").add("offset", vector(1, 2));
        documents.add(modern(malformed, model("geometry.sibling", 10)));
        final JsonObject invalidIdentity = modern(model("geometry.invalid_identity", 11), new JsonObject());
        documents.add(invalidIdentity);
        final JsonObject mixed = modern(model("geometry.unrelated", 12));
        mixed.add("geometry.mixed", model("geometry.mixed", 13));
        documents.add(mixed);

        final List<String> diagnostics = new ArrayList<>();
        final var index = index(documents, diagnostics);
        for (final String geometry : List.of("geometry.override", "geometry.clear", "geometry.mixed", "geometry.legacy",
                "geometry.duplicate", "geometry.sibling", "geometry.invalid_identity", "geometry.unrelated", "geometry.missing")) {
            for (final String locator : List.of("touch", "missing")) {
                assertEquals(previousScan(documents, geometry).get(locator), index.get(geometry, locator), geometry);
            }
        }
        assertEquals(-3F, index.get("geometry.duplicate", "touch").x());
        assertEquals(0F, index.get("geometry.legacy", "touch").rotationX());
        assertNull(index.get("geometry.clear", "touch"));
        assertNull(index.get("geometry.mixed", "touch"));
        assertEquals(2, diagnostics.size());
    }

    @Test
    void matchesFormerScanAcrossManyOrderedPackDefinitions() {
        final Random random = new Random(934872);
        final List<JsonObject> documents = new ArrayList<>();
        for (int file = 0; file < 24; file++) {
            final List<JsonObject> models = new ArrayList<>();
            for (int entry = 0; entry < 16; entry++) {
                final String identifier = "geometry.actor_" + random.nextInt(40);
                models.add(random.nextInt(4) == 0 ? empty(identifier) : model(identifier, random.nextInt(80)));
            }
            documents.add(modern(models.toArray(JsonObject[]::new)));
        }
        final var index = index(documents, new ArrayList<>());
        for (int geometry = 0; geometry < 48; geometry++) {
            final String identifier = "geometry.actor_" + geometry;
            assertEquals(previousScan(documents, identifier).get("touch"), index.get(identifier, "touch"), identifier);
        }
    }

    @Test
    void skipsUnreadableFilesOnceWhileRetainingEarlierLocators() {
        final AtomicInteger failedReads = new AtomicInteger();
        final List<String> diagnostics = new ArrayList<>();
        final var index = new BedrockModelLocatorIndex(() -> List.of(
                new BedrockModelLocatorIndex.Document("models/base.json", () -> modern(model("geometry.actor", 1))),
                new BedrockModelLocatorIndex.Document("models/broken.json", () -> {
                    failedReads.incrementAndGet();
                    throw new IllegalArgumentException("Malformed JSON");
                })), (file, _) -> diagnostics.add(file));
        assertEquals(-9F, index.get("geometry.actor", "touch").x());
        assertEquals(-9F, index.get("geometry.actor", "touch").x());
        assertNull(index.get("geometry.missing", "touch"));
        assertEquals(1, failedReads.get());
        assertEquals(List.of("models/broken.json"), diagnostics);
    }

    private static BedrockModelLocatorIndex index(final List<JsonObject> documents, final List<String> diagnostics) {
        return new BedrockModelLocatorIndex(() -> {
            final List<BedrockModelLocatorIndex.Document> resources = new ArrayList<>();
            for (int file = 0; file < documents.size(); file++) {
                final JsonObject document = documents.get(file);
                resources.add(new BedrockModelLocatorIndex.Document("models/" + file + ".json", () -> document));
            }
            return resources;
        }, (file, _) -> diagnostics.add(file));
    }

    /** The pre-index renderer algorithm, retained as the differential behavior reference. */
    private static Map<String, BedrockModelLocators.Locator> previousScan(final List<JsonObject> documents,
                                                                        final String geometry) {
        Map<String, BedrockModelLocators.Locator> locators = Map.of();
        for (final JsonObject document : documents) {
            try {
                boolean defines = document.has(geometry);
                if (document.has("minecraft:geometry")) {
                    for (final var entry : document.getAsJsonArray("minecraft:geometry")) {
                        if (geometry.equals(entry.getAsJsonObject().getAsJsonObject("description").get("identifier").getAsString())) {
                            defines = true;
                        }
                    }
                }
                if (defines) {
                    locators = BedrockModelLocatorsTest.read(document, geometry);
                }
            } catch (final RuntimeException _) {
            }
        }
        return locators;
    }

    private static JsonObject modern(final JsonObject... models) {
        final JsonObject document = new JsonObject();
        document.addProperty("format_version", "1.12.0");
        final JsonArray geometries = new JsonArray();
        for (final JsonObject model : models) {
            geometries.add(model);
        }
        document.add("minecraft:geometry", geometries);
        return document;
    }

    private static JsonObject empty(final String identifier) {
        final JsonObject model = new JsonObject();
        final JsonObject description = new JsonObject();
        description.addProperty("identifier", identifier);
        model.add("description", description);
        return model;
    }

    private static JsonObject model(final String identifier, final int offsetX) {
        final JsonObject model = empty(identifier);
        final JsonObject bone = new JsonObject();
        bone.addProperty("name", "root");
        bone.add("pivot", vector(10, 20, 30));
        final JsonObject locator = new JsonObject();
        locator.add("offset", vector(offsetX, 42, -4));
        locator.add("rotation", vector(11, 22, 33));
        locator.addProperty("ignore_inherited_scale", true);
        final JsonObject locators = new JsonObject();
        locators.add("touch", locator);
        bone.add("locators", locators);
        final JsonArray bones = new JsonArray();
        bones.add(bone);
        model.add("bones", bones);
        return model;
    }

    private static JsonArray vector(final int... values) {
        final JsonArray vector = new JsonArray();
        for (final int value : values) {
            vector.add(value);
        }
        return vector;
    }

}
