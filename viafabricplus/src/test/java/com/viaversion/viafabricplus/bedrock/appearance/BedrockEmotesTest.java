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

import net.pistonmaster.stackanvil.emotes.EmotePack;
import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

final class BedrockEmotesTest {

    @Test
    void resolvesRemotePackIdentityAndRejectsAmbiguousOrMismatchedSearches() throws Exception {
        final UUID pack = UUID.randomUUID();
        final String product = UUID.randomUUID().toString();
        final var item = new JsonObject();
        item.addProperty("Id", product);
        item.addProperty("ContentType", "PersonaDurable");
        final var properties = new JsonObject();
        properties.addProperty("pieceType", "persona_emote");
        final var identity = new JsonObject();
        identity.addProperty("type", "persona_piece");
        identity.addProperty("uuid", pack.toString());
        final var identities = new JsonArray();
        identities.add(identity);
        properties.add("packIdentity", identities);
        item.add("DisplayProperties", properties);
        final var items = new JsonArray();
        final var data = new JsonObject();
        data.add("Items", items);
        final var response = new JsonObject();
        response.add("data", data);
        assertThrows(IOException.class, () -> EmotePack.catalogProduct(response, pack));
        items.add(item);
        assertEquals(
                UUID.fromString(product),
                UUID.fromString(EmotePack.catalogProduct(response, pack)));
        assertThrows(
                IOException.class, () -> EmotePack.catalogProduct(response, UUID.randomUUID()));
        items.add(item.deepCopy());
        assertEquals(
                UUID.fromString(product),
                UUID.fromString(EmotePack.catalogProduct(response, pack)));
        items.get(1).getAsJsonObject().addProperty("Id", UUID.randomUUID().toString());
        assertThrows(IOException.class, () -> EmotePack.catalogProduct(response, pack));
        items.remove(1);
        properties.addProperty("pieceType", "persona_skin");
        assertThrows(IOException.class, () -> EmotePack.catalogProduct(response, pack));
        properties.addProperty("pieceType", "persona_emote");
        items.add(item.deepCopy());
        items.add(item.deepCopy());
        assertThrows(IOException.class, () -> EmotePack.catalogProduct(response, pack));
        response.remove("data");
        assertThrows(IOException.class, () -> EmotePack.catalogProduct(response, pack));
    }

    @Test
    void validatesPreviewIdentityAndTypeWithoutRequiringPurchase() throws Exception {
        final String product = UUID.randomUUID().toString();
        final String pack = UUID.randomUUID().toString();
        final var item = new JsonObject();
        item.addProperty("Id", product);
        item.addProperty("ContentType", "PersonaDurable");
        final var properties = new JsonObject();
        properties.addProperty("pieceType", "persona_emote");
        final var identity = new JsonObject();
        identity.addProperty("type", "persona_piece");
        identity.addProperty("uuid", pack);
        final var identities = new JsonArray();
        identities.add(identity);
        properties.add("packIdentity", identities);
        item.add("DisplayProperties", properties);
        for (final int price : new int[] {0, 660}) {
            properties.addProperty("price", price);
            EmotePack.validateCatalog(item, product, pack);
        }
        assertThrows(
                IOException.class,
                () -> EmotePack.validateCatalog(item, UUID.randomUUID().toString(), pack));
        assertThrows(
                IOException.class,
                () -> EmotePack.validateCatalog(item, product, UUID.randomUUID().toString()));
        properties.addProperty("pieceType", "persona_skin");
        assertThrows(IOException.class, () -> EmotePack.validateCatalog(item, product, pack));
        properties.addProperty("pieceType", "persona_emote");
        identity.addProperty("type", "skin_pack");
        assertThrows(IOException.class, () -> EmotePack.validateCatalog(item, product, pack));
        identity.addProperty("type", "persona_piece");
        item.addProperty("ContentType", "MarketplaceDurableCatalog_V1.2");
        assertThrows(IOException.class, () -> EmotePack.validateCatalog(item, product, pack));
        item.remove("DisplayProperties");
        assertThrows(IOException.class, () -> EmotePack.validateCatalog(item, product, pack));
    }

    @Test
    void resolvesTheReferencedAnimationAndPreservesTheWireIdentity() throws Exception {
        final UUID id = UUID.randomUUID();
        final var files = new HashMap<String, byte[]>();
        files.put(
                "wave.meta.json",
                ("""
                {"piece_type":"persona_emote","piece_id":"%s","animation_sources":[
                  {"name":"animation.wave","animationFile":"wave.animation.json"}]}
                """)
                        .formatted(id)
                        .getBytes(StandardCharsets.UTF_8));
        files.put(
                "wave.animation.json",
                """
                {"animations":{"animation.unused":{"bones":{}},"animation.wave":{
                  "animation_length":4.75,"bones":{"rightArm":{"rotation":[90,0,0]}}
                }}}
                """
                        .getBytes(StandardCharsets.UTF_8));
        final UUID packId = UUID.randomUUID();
        final var pack = new BedrockMarketplaceAssets.Pack(packId.toString(), files);
        final var emote = BedrockEmotes.read(pack);
        assertEquals(packId, emote.id());
        assertEquals(4.75F, emote.animation().length());
        assertEquals(
                90,
                emote.animation().playback().sample(1, Map.of()).get("rightArm").rotation().x());
        files.remove("wave.animation.json");
        assertThrows(IOException.class, () -> BedrockEmotes.read(pack));
    }

    @Test
    void selectsTheFirstSourceWithoutFallingBackToLaterDeclarations() throws Exception {
        final var metadata =
                JsonParser.parseString(
                                """
                                {"piece_type":"persona_emote","animation_sources":[
                                  {"name":"animation.first","animationFile":"first.animation.json"},
                                  {"name":"animation.second","animationFile":"second.animation.json"}]}
                                """)
                        .getAsJsonObject();
        final var files = new HashMap<String, byte[]>();
        files.put(
                "first.animation.json",
                """
                {"animations":{"animation.first":{"animation_length":2,
                  "bones":{"rightarm":{"rotation":[30,0,0]}}}}}
                """
                        .getBytes(StandardCharsets.UTF_8));
        files.put(
                "second.animation.json",
                """
                {"animations":{"animation.second":{"animation_length":5,
                  "bones":{"rightarm":{"rotation":[80,0,0]}}}}}
                """
                        .getBytes(StandardCharsets.UTF_8));
        files.put("emote.meta.json", metadata.toString().getBytes(StandardCharsets.UTF_8));
        final var pack = new BedrockMarketplaceAssets.Pack(UUID.randomUUID().toString(), files);
        final var first = BedrockEmotes.read(pack);
        assertEquals(2, first.animation().length());
        assertEquals(
                30,
                first.animation().playback().sample(1, Map.of()).get("rightarm").rotation().x());

        final var sources = metadata.getAsJsonArray("animation_sources");
        sources.add(sources.remove(0));
        files.put("emote.meta.json", metadata.toString().getBytes(StandardCharsets.UTF_8));
        final var second = BedrockEmotes.read(pack);
        assertEquals(5, second.animation().length());
        assertEquals(
                80,
                second.animation().playback().sample(1, Map.of()).get("rightarm").rotation().x());

        files.remove("first.animation.json");
        assertEquals(5, BedrockEmotes.read(pack).animation().length());
        files.remove("second.animation.json");
        assertThrows(IOException.class, () -> BedrockEmotes.read(pack));
        sources.add(sources.remove(0));
        files.put("emote.meta.json", metadata.toString().getBytes(StandardCharsets.UTF_8));
        files.put(
                "second.animation.json",
                """
                {"animations":{"animation.second":{"bones":{}}}}
                """
                        .getBytes(StandardCharsets.UTF_8));
        assertThrows(IOException.class, () -> BedrockEmotes.read(pack));
        sources.remove(0);
        sources.remove(0);
        files.put("emote.meta.json", metadata.toString().getBytes(StandardCharsets.UTF_8));
        assertThrows(IOException.class, () -> BedrockEmotes.read(pack));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_CATALOG_EMOTE_ASSETS", matches = ".+")
    void samplesHoverWithActorLifetimeIndependentOfEmoteElapsedTime() throws Exception {
        final String packId = "a203a0d3-be55-2832-1a53-6012e4dc3ec2";
        final Path directory = Path.of(System.getenv("STACKANVIL_CATALOG_EMOTE_ASSETS"), packId);
        final Map<String, byte[]> files = new HashMap<>();
        try (var paths = Files.list(directory)) {
            for (final Path path : paths.filter(Files::isRegularFile).toList()) {
                files.put(path.getFileName().toString(), Files.readAllBytes(path));
            }
        }
        final var emote = BedrockEmotes.read(new BedrockMarketplaceAssets.Pack(packId, files));
        assertEquals(7, emote.animation().length());
        for (final float lifetime : new float[] {1, 1.075F, 3, 60.5F}) {
            final var playback = emote.animation().playback();
            for (float elapsed = 1; elapsed < 5; elapsed += 1F / 60) {
                final var root = playback.sample(elapsed, Map.of("life_time", lifetime)).get("root");
                assertEquals(12 - Math.cos(Math.toRadians(lifetime * 180)) * 2,
                        root.position().y(), 0.0001);
                assertEquals(392.5 + Math.cos(Math.toRadians(lifetime * 90 - 45)) * 4,
                        root.rotation().y(), 0.0001);
            }
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_EMOTE_ASSETS", matches = ".+")
    void samplesEveryFrameOfTheTwoOwnedNativeAnimations() throws Exception {
        final Path directory = Path.of(System.getenv("STACKANVIL_EMOTE_ASSETS"));
        for (final var entry
                : Map.of(
                                "5bf11df3-97a9-e4aa-2276-291b92e7c012",
                                6.5F,
                                "238c8de3-766a-a419-a3dc-c23063ce680e",
                                4.75F)
                        .entrySet()) {
            final Map<String, byte[]> files = new HashMap<>();
            try (var paths = Files.list(directory.resolve(entry.getKey()))) {
                for (final Path path : paths.filter(Files::isRegularFile).toList()) {
                    files.put(path.getFileName().toString(), Files.readAllBytes(path));
                }
            }
            final var emote =
                    BedrockEmotes.read(new BedrockMarketplaceAssets.Pack(entry.getKey(), files));
            assertEquals(entry.getValue(), emote.animation().length());
            final var playback = emote.animation().playback();
            for (float time = 0; time <= emote.animation().length(); time += 1F / 60) {
                final var pose = playback.sample(time, Map.of());
                assertTrue(pose.size() >= 6);
                for (final var transform : pose.values()) {
                    assertTrue(Float.isFinite(transform.rotation().x()));
                    assertTrue(Float.isFinite(transform.position().y()));
                    assertEquals(new BedrockBoneAnimation.Vector(1, 1, 1), transform.scale());
                }
            }
        }
    }

}
