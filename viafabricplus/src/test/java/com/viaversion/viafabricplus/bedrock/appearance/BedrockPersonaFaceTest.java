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

import net.pistonmaster.stackanvil.persona.PersonaAssembler;
import net.pistonmaster.stackanvil.persona.PersonaFace;
import net.pistonmaster.stackanvil.persona.PersonaModel;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.imageio.ImageIO;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class BedrockPersonaFaceTest {

    @Test
    void repeatsStaticLayersAndCompositesBlinkFramesInNativePieceOrder() throws Exception {
        final var starter =
                BedrockPersonaProfileTest.starterSlot(BedrockCharacterProfiles.Starter.STEVE);
        final Map<String, BedrockMarketplaceAssets.Pack> packs = new LinkedHashMap<>();
        final BufferedImage skin = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 32; x++) {
                skin.setRGB(x, y, 0xFFBB9966);
            }
        }
        final BufferedImage eyes = new BufferedImage(32, 64, BufferedImage.TYPE_INT_ARGB);
        eyes.setRGB(10, 12, 0xFF102040);
        eyes.setRGB(10, 44, 0xFF406010);
        final BufferedImage hair = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        hair.setRGB(11, 12, 0xFF101010);
        for (final var entry
                : new Object[][] {
                    {"persona_hair", hair}, {"persona_eyes", eyes}, {"persona_skin", skin}
                }) {
            final String type = (String) entry[0];
            final String id =
                    starter.pieceIds().stream()
                            .map(recipe -> recipe.split("/", 2)[0])
                            .filter(
                                    candidate ->
                                            type.equals(
                                                    BedrockPersonaProfile.defaultType(candidate)))
                            .findFirst()
                            .orElseThrow();
            final BufferedImage image = (BufferedImage) entry[1];
            final JsonObject metadata = new JsonObject();
            final JsonObject source = new JsonObject();
            metadata.addProperty("piece_type", type);
            source.addProperty("texture", "source.png");
            source.addProperty("use_face_uv", true);
            source.addProperty("animated", image.getHeight() > 32);
            source.addProperty("frames", image.getHeight() / 32);
            final JsonArray sources = new JsonArray();
            sources.add(source);
            metadata.add("texture_sources", sources);
            final var png = new ByteArrayOutputStream();
            ImageIO.write(image, "png", png);
            packs.put(
                    id,
                    new BedrockMarketplaceAssets.Pack(
                            id,
                            Map.of(
                                    "piece.meta.json",
                                    metadata.toString()
                                            .getBytes(StandardCharsets.UTF_8),
                                    "source.png",
                                    png.toByteArray())));
        }
        final String bodyId =
                starter.pieceIds().stream()
                        .map(recipe -> recipe.split("/", 2)[0])
                        .filter(id -> "persona_body".equals(BedrockPersonaProfile.defaultType(id)))
                        .findFirst()
                        .orElseThrow();
        packs.put(
                bodyId,
                new BedrockMarketplaceAssets.Pack(
                        bodyId,
                        Map.of(
                                "body.meta.json",
                                        """
                                        {"piece_type":"persona_body","geometry_sources":[{"geometry":"geometry.head","is_face":true}]}
                                        """
                                                .getBytes(StandardCharsets.UTF_8),
                                "body.geometry.json",
                                        """
                                        {"geometry.head":{"bones":[{"name":"head","parent":"body","rotation":null,"cubes":[{"origin":[-4,24,-4],"size":[8,8,8],"uv":[0,0],"rotation":null}]}]}}
                                        """
                                                .getBytes(
                                                        StandardCharsets.UTF_8))));
        final var preview =
                new PersonaModel.Converted(
                        skin,
                        """
                        {"minecraft:geometry":[{"description":{"identifier":"geometry.test","texture_width":32,"texture_height":32},
                          "bones":[{"name":"body"},{"name":"head","parent":"body","cubes":[{}]}]}]}
                        """,
                        "{\"geometry\":{\"default\":\"geometry.test\"}}",
                        List.of());
        final var assembled = PersonaFace.assemble(preview, starter, packs);
        assertDoesNotThrow(
                () ->
                        BedrockGeometryModel.fromJson(
                                com.viaversion.viaversion.libs.gson.JsonParser.parseString(
                                                assembled.geometry())
                                        .getAsJsonObject()));
        final var face = assembled.animations().getFirst();
        assertEquals(0xFF102040, face.image().getRGB(10, 12));
        assertEquals(0xFF406010, face.image().getRGB(10, 44));
        assertEquals(0xFF101010, face.image().getRGB(11, 12));
        assertEquals(0xFF101010, face.image().getRGB(11, 44));
        assertEquals(0xFFBB9966, face.image().getRGB(9, 12));
        assertEquals(0xFFBB9966, face.image().getRGB(9, 44));
        assertEquals(0, face.image().getRGB(0, 31));
        assertEquals(1, face.expression());
        final var models =
                JsonParser.parseString(assembled.geometry())
                        .getAsJsonObject()
                        .getAsJsonArray("minecraft:geometry");
        assertFalse(
                models.get(0)
                        .getAsJsonObject()
                        .getAsJsonArray("bones")
                        .get(1)
                        .getAsJsonObject()
                        .has("cubes"));
        assertEquals(
                1,
                models.get(1)
                        .getAsJsonObject()
                        .getAsJsonArray("bones")
                        .get(1)
                        .getAsJsonObject()
                        .getAsJsonArray("cubes")
                        .size());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PERSONA_CAPTURE", matches = ".+")
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_OFFICIAL_PERSONA", matches = ".+")
    void reproducesEveryNativeFacePixelAndBindsBothHeadLayers() throws Exception {
        final JsonObject capture =
                JsonParser.parseString(
                                Files.readString(
                                        Path.of(System.getenv("STACKANVIL_PERSONA_CAPTURE"))))
                        .getAsJsonObject();
        final var assets =
                BedrockBuiltinAssets.index(
                        "1.26.51.1",
                        NativeAssetFixture.read(
                                Path.of(System.getenv("STACKANVIL_OFFICIAL_PERSONA"))));
        final var starter =
                BedrockPersonaProfileTest.starterSlot(BedrockCharacterProfiles.Starter.STEVE);
        final JsonObject profile = starter.profile().deepCopy();
        final JsonArray entries =
                profile.getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        entries.get(0)
                .getAsJsonObject()
                .addProperty("skcol", capture.get("SkinColor").getAsString());
        for (final var tint : capture.getAsJsonArray("PieceTintColors")) {
            final JsonObject group = tint.getAsJsonObject();
            for (final var entry : entries) {
                final JsonObject recipe = entry.getAsJsonObject();
                if (recipe.has("id")
                        && group.get("PieceType")
                                .getAsString()
                                .equals(
                                        BedrockPersonaProfile.defaultType(
                                                recipe.get("id").getAsString().split("/", 2)[0]))) {
                    recipe.add("col", group.get("Colors").deepCopy());
                }
            }
        }
        final var slot =
                new BedrockCharacterProfiles.Slot(
                        starter.number(),
                        starter.arm(),
                        capture.get("SkinColor").getAsString(),
                        starter.pieceIds(),
                        starter.profileHash(),
                        profile);
        final Map<String, BedrockMarketplaceAssets.Pack> packs = new LinkedHashMap<>();
        for (final var handle : BedrockPersonaProfile.from(slot, List.of()).pieces()) {
            packs.put(handle.id(), assets.piece(handle.id()));
        }
        final BufferedImage atlas = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        final JsonObject document = new JsonObject();
        final JsonObject body = new JsonObject();
        final JsonObject description = new JsonObject();
        description.addProperty("identifier", "geometry.test");
        description.addProperty("texture_width", 128);
        description.addProperty("texture_height", 128);
        body.add("description", description);
        final JsonArray bones = new JsonArray();
        for (final String name : new String[] {"root", "waist", "body", "head", "hat"}) {
            final JsonObject bone = new JsonObject();
            bone.addProperty("name", name);
            if (!name.equals("root")) {
                bone.addProperty(
                        "parent",
                        name.equals("waist")
                                ? "root"
                                : name.equals("body")
                                        ? "waist"
                                        : name.equals("head") ? "body" : "head");
            }
            bone.add("cubes", new JsonArray());
            bones.add(bone);
        }
        body.add("bones", bones);
        final JsonArray models = new JsonArray();
        models.add(body);
        document.add("minecraft:geometry", models);
        final var preview =
                new PersonaModel.Converted(
                        atlas,
                        document.toString(),
                        "{\"geometry\":{\"default\":\"geometry.test\"}}",
                        List.of());
        final var assembled = PersonaAssembler.assemble(preview, slot, packs);
        assertDoesNotThrow(
                () ->
                        BedrockGeometryModel.fromJson(
                                com.viaversion.viaversion.libs.gson.JsonParser.parseString(
                                                assembled.geometry())
                                        .getAsJsonObject()));
        final var face =
                assembled.animations().stream()
                        .filter(animation -> animation.type() == 1)
                        .findFirst()
                        .orElseThrow();
        final JsonObject nativeFace =
                capture.getAsJsonArray("AnimatedImageData").asList().stream()
                        .map(element -> element.getAsJsonObject())
                        .filter(animation -> animation.get("Type").getAsInt() == 1)
                        .findFirst()
                        .orElseThrow();
        final byte[] rgba = Base64.getDecoder().decode(nativeFace.get("Image").getAsString());
        assertEquals(nativeFace.get("ImageWidth").getAsInt(), face.image().getWidth());
        assertEquals(nativeFace.get("ImageHeight").getAsInt(), face.image().getHeight());
        assertEquals(nativeFace.get("Frames").getAsInt(), face.frames());
        assertEquals(nativeFace.get("AnimationExpression").getAsInt(), face.expression());
        int offset = 0;
        for (int y = 0; y < face.image().getHeight(); y++) {
            for (int x = 0; x < face.image().getWidth(); x++) {
                final int expected =
                        (rgba[offset + 3] & 255) << 24
                                | (rgba[offset] & 255) << 16
                                | (rgba[offset + 1] & 255) << 8
                                | rgba[offset + 2] & 255;
                assertEquals(expected, face.image().getRGB(x, y));
                offset += 4;
            }
        }
        final var assembledModels =
                JsonParser.parseString(assembled.geometry())
                        .getAsJsonObject()
                        .getAsJsonArray("minecraft:geometry");
        for (final var bone : assembledModels.get(0).getAsJsonObject().getAsJsonArray("bones")) {
            final JsonObject node = bone.getAsJsonObject();
            if (node.get("name").getAsString().equals("head")
                    || node.get("name").getAsString().equals("hat")) {
                assertFalse(node.has("cubes"));
            }
        }
        assertEquals(
                2,
                assembledModels.get(1).getAsJsonObject().getAsJsonArray("bones").asList().stream()
                        .filter(element -> element.getAsJsonObject().has("poly_mesh"))
                        .count());
        assertTrue(
                JsonParser.parseString(preview.geometry())
                        .getAsJsonObject()
                        .getAsJsonArray("minecraft:geometry")
                        .get(0)
                        .getAsJsonObject()
                        .getAsJsonArray("bones")
                        .get(3)
                        .getAsJsonObject()
                        .has("cubes"));
    }

}
