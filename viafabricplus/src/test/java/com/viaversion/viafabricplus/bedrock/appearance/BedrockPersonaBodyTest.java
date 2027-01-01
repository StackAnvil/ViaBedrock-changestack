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
import net.pistonmaster.stackanvil.persona.PersonaGeometry;
import net.pistonmaster.stackanvil.persona.PersonaModel;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import javax.imageio.ImageIO;

final class BedrockPersonaBodyTest {

    @Test
    void composesLayersAndReplacesOnlyTheSelectedLimbZone() throws Exception {
        final var fixture = bodyFixture(1);
        final var result = BedrockPersonaBody.assemble(fixture.slot(), fixture.packs(), null);
        assertEquals(256, result.atlas().getWidth());
        assertEquals(0xFF804020, result.atlas().getRGB(1, 1));
        assertEquals(result.atlas().getRGB(1, 1), result.atlas().getRGB(0, 0));
        assertEquals(0xFF102040, result.atlas().getRGB(11, 13));
        assertEquals(0, result.atlas().getRGB(10, 14));
        final var bones = bones(result);
        assertFalse(bones.get("leftarm").has("cubes"));
        assertEquals(1, bones.get("rightarm").getAsJsonArray("cubes").size());
        assertEquals(5, bones.get("leftarm").getAsJsonArray("pivot").get(0).getAsInt());
        final var uv =
                bones.get("leftarmarmor")
                        .getAsJsonArray("cubes")
                        .get(0)
                        .getAsJsonObject()
                        .getAsJsonArray("uv");
        assertEquals(0xFFCC9966, result.atlas().getRGB(uv.get(0).getAsInt(), uv.get(1).getAsInt()));
        assertDoesNotThrow(() -> parse(result));
    }

    @Test
    void keepsTheSkeletonParentWhenThePieceUsesAnOlderPoseChain() throws Exception {
        final Map<String, JsonObject> bones = new LinkedHashMap<>();
        PersonaGeometry.merge(bones,
                JsonParser.parseString("{\"name\":\"body\",\"parent\":\"waist\",\"pivot\":[0,24,0]}").getAsJsonObject());
        // Bushy Beard and other older pieces pose body under hip.
        PersonaGeometry.merge(bones, JsonParser.parseString(
                """
                {"name":"body","parent":"hip","pivot":[0,22,0],"poly_mesh":{"normalized_uvs":true,
                 "positions":[[0,0,0],[1,0,0],[0,1,0]],"normals":[[0,0,1]],"uvs":[[0,1],[1,1],[0,0]],
                 "polys":[[[0,0,0],[1,0,1],[2,0,2]]]}}
                """).getAsJsonObject());
        final JsonObject body = bones.get("body");
        assertEquals("waist", body.get("parent").getAsString());
        assertEquals(24, body.getAsJsonArray("pivot").get(1).getAsInt());
        assertEquals(3, body.getAsJsonObject("poly_mesh").getAsJsonArray("positions").size());
    }

    @Test
    void joinsPolygonLayersWithIndependentVertexNormalAndUvIndices() throws Exception {
        final Map<String, JsonObject> bones = new LinkedHashMap<>();
        for (int surface = 0; surface < 2; surface++) {
            final JsonObject bone =
                    JsonParser.parseString(
                                    """
                                    {"name":"body","parent":"root","poly_mesh":{"normalized_uvs":true,
                                     "positions":[[0,0,0],[1,0,0],[0,1,0]],"normals":[[0,0,1]],"uvs":[[0,1],[1,1],[0,0]],
                                     "polys":[[[0,0,0],[1,0,1],[2,0,2]]]}}
                                    """)
                            .getAsJsonObject();
            PersonaGeometry.mapUvs(bone, 128, 128, surface * 130 + 1, 1, 512);
            PersonaGeometry.merge(bones, bone);
        }
        final var mesh = bones.get("body").getAsJsonObject("poly_mesh");
        assertEquals(6, mesh.getAsJsonArray("positions").size());
        assertEquals(2, mesh.getAsJsonArray("normals").size());
        assertEquals(6, mesh.getAsJsonArray("uvs").size());
        final var indices =
                mesh.getAsJsonArray("polys").get(1).getAsJsonArray().get(2).getAsJsonArray();
        assertEquals(5, indices.get(0).getAsInt());
        assertEquals(1, indices.get(1).getAsInt());
        assertEquals(5, indices.get(2).getAsInt());
        assertEquals(
                131F / 512, mesh.getAsJsonArray("uvs").get(3).getAsJsonArray().get(0).getAsFloat());
        assertEquals(
                511F / 512, mesh.getAsJsonArray("uvs").get(3).getAsJsonArray().get(1).getAsFloat());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_OFFICIAL_PERSONA", matches = ".+")
    void buildsEveryStarterAndBodyArmVariantFromTheOfficialPackage() throws Exception {
        final var assets = assets();
        for (final var starter : BedrockCharacterProfiles.Starter.values()) {
            final var original = BedrockPersonaProfileTest.starterSlot(starter);
            for (final var height : BedrockCharacterProfiles.Height.values()) {
                JsonObject profile = original.profile();
                if (height != BedrockCharacterProfiles.height(original).orElseThrow()) {
                    final var wardrobe =
                            new BedrockCharacterProfiles.AccountWardrobe(
                                    List.of(original),
                                    1,
                                    1,
                                    JsonParser.parseString(
                                                    "{\"version\":\"0.1.0\",\"personaCollection\":{\"universalApp\":[{}]}}")
                                            .getAsJsonObject());
                    profile =
                            BedrockCharacterProfiles.heightChangeRequest(wardrobe, 1, height)
                                    .getAsJsonArray("appearanceObjects")
                                    .get(1)
                                    .getAsJsonObject()
                                    .getAsJsonObject("personaAppearance");
                }
                for (final String arm : List.of("wide", "slim")) {
                    final var selected = slot(profile, arm, original.skinColor());
                    final var handles = BedrockPersonaProfile.from(selected, List.of());
                    final var packs = packs(assets, handles);
                    assertTrue(BedrockPersonaBody.available(selected, handles, packs));
                    final var result =
                            PersonaAssembler.assemble(
                                    BedrockPersonaBody.assemble(selected, packs, null), selected, packs);
                    assertDoesNotThrow(() -> parse(result));
                    assertEquals(1, result.animations().size());
                    assertTrue(bones(result).get("body").has("poly_mesh"));
                    assertTrue(bones(result).get("leftarm").has("poly_mesh"));
                    assertTrue(bones(result).get("rightarm").has("poly_mesh"));
                    assertFalse(bones(result).get("head").has("poly_mesh"));
                    assertEquals(
                            arm.equals("wide") ? 4 : 3,
                            span(bones(result).get("leftarm").getAsJsonObject("poly_mesh")),
                            0.001);
                }
            }
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_OFFICIAL_PERSONA", matches = ".+")
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PERSONA_CAPTURE", matches = ".+")
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PERSONA_ASSETS", matches = ".+")
    void matchesNativeBodyPixelsAndUvsWithLocalFaceAndAnimatedArmGeometry() throws Exception {
        final var capture =
                JsonParser.parseString(
                                Files.readString(
                                        Path.of(System.getenv("STACKANVIL_PERSONA_CAPTURE"))))
                        .getAsJsonObject();
        final var original =
                BedrockPersonaProfileTest.starterSlot(BedrockCharacterProfiles.Starter.STEVE);
        final JsonObject profile = original.profile().deepCopy();
        final var entries =
                profile.getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        final var selected = slot(profile, original.arm(), capture.get("SkinColor").getAsString());
        final Map<String, BedrockMarketplaceAssets.Pack> packs =
                new LinkedHashMap<>(
                        packs(assets(), BedrockPersonaProfile.from(selected, List.of())));
        final Path directory = Path.of(System.getenv("STACKANVIL_PERSONA_ASSETS"));
        final var receipt =
                JsonParser.parseString(Files.readString(directory.resolve("receipt.json")))
                        .getAsJsonObject();
        final String id = "cb19d2bc-73c7-7bf2-6810-0fa769b1a04d";
        packs.put(
                id,
                BedrockMarketplaceAssets.decode(
                        Files.readAllBytes(directory.resolve("arms-pack.zip")),
                        id, List.of(BedrockMarketplaceAssets.receiptKeys(receipt).get(id))));
        entries.add(JsonParser.parseString("{\"id\":\"" + id + "\"}"));
        final var slot = slot(profile, original.arm(), capture.get("SkinColor").getAsString());
        final var local = BedrockPersonaBody.assemble(slot, packs, null);
        final byte[] rgba = Base64.getDecoder().decode(capture.get("SkinData").getAsString());
        final int width = capture.get("SkinImageWidth").getAsInt();
        for (int y = 0; y < 128; y++) {
            for (int x = 0; x < 128; x++) {
                final int offset = ((y + 1) * width + x + 1) * 4;
                final int expected =
                        (rgba[offset + 3] & 255) << 24
                                | (rgba[offset] & 255) << 16
                                | (rgba[offset + 1] & 255) << 8
                                | rgba[offset + 2] & 255;
                assertEquals(expected, local.atlas().getRGB(x + 1, y + 1));
            }
        }
        final var nativeGeometry =
                JsonParser.parseString(
                                new String(
                                        Base64.getDecoder()
                                                .decode(
                                                        capture.get("SkinGeometryData")
                                                                .getAsString()),
                                        StandardCharsets.UTF_8))
                        .getAsJsonObject();
        for (final var element
                : nativeGeometry
                        .getAsJsonArray("minecraft:geometry")
                        .get(0)
                        .getAsJsonObject()
                        .getAsJsonArray("bones")) {
            final var bone = element.getAsJsonObject();
            if (!bone.has("poly_mesh")) {
                continue;
            }
            final String name = bone.get("name").getAsString().toLowerCase(Locale.ROOT);
            final var expected = bone.getAsJsonObject("poly_mesh").getAsJsonArray("uvs");
            final var actual =
                    bones(local).get(name).getAsJsonObject("poly_mesh").getAsJsonArray("uvs");
            assertEquals(expected.size(), actual.size());
            for (int vertex = 0; vertex < expected.size(); vertex++) {
                for (int axis = 0; axis < 2; axis++) {
                    assertEquals(
                            expected.get(vertex).getAsJsonArray().get(axis).getAsFloat(),
                            actual.get(vertex).getAsJsonArray().get(axis).getAsFloat(),
                            0.000001);
                }
            }
        }
        assertFalse(bones(local).get("leftarm").has("poly_mesh"));
        assertFalse(bones(local).get("rightarm").has("poly_mesh"));
        final var result = PersonaAssembler.assemble(local, slot, packs);
        assertDoesNotThrow(() -> parse(result));
        assertEquals(2, result.animations().size());
        assertEquals(16, result.animations().get(1).frames());
        final var models =
                JsonParser.parseString(result.geometry())
                        .getAsJsonObject()
                        .getAsJsonArray("minecraft:geometry");
        assertEquals(
                10,
                models.get(2).getAsJsonObject().getAsJsonArray("bones").asList().stream()
                        .map(element -> element.getAsJsonObject())
                        .filter(bone -> bone.has("cubes"))
                        .mapToInt(bone -> bone.getAsJsonArray("cubes").size())
                        .sum());
    }

    @Test
    void composesAnimatedClothingWithoutMovingStaticPieceTextures() throws Exception {
        final var fixture = bodyFixture(2);
        final var body = BedrockPersonaBody.assemble(fixture.slot(), fixture.packs(), null);
        final var result = PersonaAssembler.assemble(body, fixture.slot(), fixture.packs());
        final var animation = result.animations().getFirst();
        assertEquals(3, animation.type());
        assertEquals(2, animation.frames());
        assertEquals(128, animation.image().getWidth());
        assertEquals(256, animation.image().getHeight());
        assertEquals(0xFF102040, animation.image().getRGB(10, 12));
        assertEquals(0, animation.image().getRGB(9, 13));
        assertEquals(0xFF804020, animation.image().getRGB(10, 128 + 12));
        assertEquals(0xFF804020, animation.image().getRGB(9, 128 + 13));
        assertEquals(0xFF406020, animation.image().getRGB(20, 128 + 30));
        assertEquals(0xFF804020, animation.image().getRGB(20, 30));
        assertFalse(bones(result).get("rightarm").has("cubes"));
        assertTrue(bones(result).get("leftarmarmor").has("cubes"));
        final var model =
                JsonParser.parseString(result.geometry())
                        .getAsJsonObject()
                        .getAsJsonArray("minecraft:geometry")
                        .get(1)
                        .getAsJsonObject();
        final var animatedBones =
                model.getAsJsonArray("bones").asList().stream()
                        .map(element -> element.getAsJsonObject())
                        .filter(bone -> bone.has("cubes"))
                        .toList();
        assertEquals(1, animatedBones.size());
        assertEquals("rightarm", animatedBones.getFirst().get("name").getAsString());
        assertEquals(
                0,
                animatedBones
                        .getFirst()
                        .getAsJsonArray("cubes")
                        .get(0)
                        .getAsJsonObject()
                        .getAsJsonArray("uv")
                        .get(0)
                        .getAsInt());
        assertDoesNotThrow(() -> parse(result));
        final var restored =
                BedrockPersonaAnimations.read(BedrockPersonaAnimations.write(BedrockPersonaAnimations.toSkin(result.animations())));
        assertArrayEquals(
                animation.image().getRGB(0, 0, 128, 256, null, 0, 128),
                restored.getFirst().image().getRGB(0, 0, 128, 256, null, 0, 128));
    }

    @Test
    void combinesSharedBodyAndGeometryStripsWithIndependentNativeGroups() throws Exception {
        final var fixture = bodyFixture(2);
        final var body = BedrockPersonaBody.assemble(fixture.slot(), fixture.packs(), null);
        final String id = UUID.randomUUID().toString();
        final var pack =
                pack(
                        id,
                        """
                        {"piece_type":"persona_arms","geometry_sources":[
                          {"geometry":"geometry.large","texture":"large.png","animated":true,"frames":4},
                          {"geometry":"geometry.small","texture":"small.png","animated":true,"frames":8}]}
                        """,
                        """
                        {"geometry.large":{"bones":[{"name":"leftarmarmor","parent":"leftarm",
                          "poly_mesh":{"normalized_uvs":true,"positions":[[0,0,0],[1,0,0],[0,1,0]],
                            "normals":[[0,0,1]],"uvs":[[0,1],[1,1],[0,0]],"polys":[[[0,0,0],[1,0,1],[2,0,2]]]}}]},
                         "geometry.small":{"bones":[{"name":"rightarmarmor","parent":"rightarm",
                           "cubes":[{"origin":[0,0,0],"size":[1,1,1],"uv":[0,0]}]}]}}
                        """,
                        Map.of(
                                "large.png",
                                animatedPixels(128, 4),
                                "small.png",
                                animatedPixels(32, 8)));
        final Map<String, BedrockMarketplaceAssets.Pack> packs = new LinkedHashMap<>(fixture.packs());
        packs.put(id, pack);
        final var result = PersonaAssembler.assemble(body, fixture.slot(), packs);
        assertEquals(2, result.animations().size());
        final var large =
                result.animations().stream()
                        .filter(animation -> animation.type() == 3)
                        .findFirst()
                        .orElseThrow();
        final var small =
                result.animations().stream()
                        .filter(animation -> animation.type() == 2)
                        .findFirst()
                        .orElseThrow();
        assertEquals(4, large.frames());
        assertEquals(256, large.image().getWidth());
        assertEquals(512, large.image().getHeight());
        assertEquals(8, small.frames());
        assertEquals(32, small.image().getWidth());
        assertEquals(256, small.image().getHeight());
        for (int frame = 0; frame < 4; frame++) {
            assertEquals(
                    frame % 2 == 0 ? 0xFF102040 : 0xFF804020,
                    large.image().getRGB(10, frame * 128 + 12));
            assertEquals(0xFF000001 + frame, large.image().getRGB(128, frame * 128));
        }
        for (int frame = 0; frame < 8; frame++) {
            assertEquals(0xFF000001 + frame, small.image().getRGB(0, frame * 32));
        }
        final var models =
                JsonParser.parseString(result.geometry())
                        .getAsJsonObject()
                        .getAsJsonArray("minecraft:geometry");
        final var meshes =
                models.get(1).getAsJsonObject().getAsJsonArray("bones").asList().stream()
                        .map(element -> element.getAsJsonObject())
                        .filter(bone -> bone.has("poly_mesh"))
                        .toList();
        assertEquals(1, meshes.size());
        final var uvs = meshes.getFirst().getAsJsonObject("poly_mesh").getAsJsonArray("uvs");
        assertEquals(0.5F, uvs.get(0).getAsJsonArray().get(0).getAsFloat());
        assertEquals(1F, uvs.get(0).getAsJsonArray().get(1).getAsFloat());
        assertEquals(1F, uvs.get(1).getAsJsonArray().get(0).getAsFloat());
        assertEquals(0F, uvs.get(2).getAsJsonArray().get(1).getAsFloat());
        assertFalse(bones(result).get("leftarmarmor").has("cubes"));
        assertDoesNotThrow(() -> parse(result));
        final var claims = BedrockPersonaAnimations.claims(BedrockPersonaAnimations.toSkin(result.animations()));
        assertEquals(256, claims.getFirst().get("ImageWidth"));
        assertEquals(4.0F, claims.getFirst().get("Frames"));
    }

    private static byte[] animatedPixels(final int size, final int frames) throws Exception {
        final var image = image(size, size * frames, 0);
        for (int frame = 0; frame < frames; frame++) {
            image.setRGB(0, frame * size, 0xFF000001 + frame);
        }
        return png(image);
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_ANIMATED_BODY_RGBA", matches = ".+")
    void matchesNativeAnimatedBodyCompositionAndPerFrameTintMasks() throws Exception {
        final var fixture = bodyFixture(2);
        final String topId = id(fixture.slot(), "persona_top");
        final var previous = fixture.packs().get(topId);
        final Map<String, byte[]> files = new LinkedHashMap<>(previous.files());
        final var metadata =
                JsonParser.parseString(
                                new String(files.get("piece.meta.json"), StandardCharsets.UTF_8))
                        .getAsJsonObject();
        metadata.add("tint_base_color", JsonParser.parseString("{\"r_color\":\"#102040\"}"));
        metadata.add("tint_color", JsonParser.parseString("{\"r_color\":\"#CC8844\"}"));
        metadata.getAsJsonArray("texture_sources")
                .get(0)
                .getAsJsonObject()
                .addProperty("tint_map", "mask.tga");
        files.put("piece.meta.json", metadata.toString().getBytes(StandardCharsets.UTF_8));
        final var source =
                ImageIO.read(
                        new ByteArrayInputStream(files.get("texture.png")));
        source.setRGB(30, 128 + 40, 0x80102040);
        source.setRGB(40, 127, 0xFF102040);
        final byte[] clothing =
                fixture.packs().get(id(fixture.slot(), "persona_body")).files().get("clothing.tga");
        clothing[18 + (127 * 128 + 40) * 4 + 1] = (byte) 129;
        clothing[18 + (127 * 128 + 40) * 4 + 2] = (byte) 128;
        clothing[18 + (127 * 128 + 40) * 4 + 3] = (byte) 255;
        files.put("texture.png", png(source));
        final byte[] mask = new byte[18 + 128 * 256 * 4];
        mask[2] = 2;
        mask[12] = (byte) 128;
        mask[15] = 1;
        mask[16] = 32;
        mask[17] = 32;
        mask[18 + ((128 + 30) * 128 + 20) * 4 + 2] = (byte) 255;
        mask[18 + ((128 + 40) * 128 + 30) * 4 + 2] = (byte) 255;
        files.put("mask.tga", mask);
        fixture.packs().put(topId, new BedrockMarketplaceAssets.Pack(topId, files));
        final var profile = fixture.slot().profile().deepCopy();
        for (final var entry
                : profile.getAsJsonObject("personaCollection").getAsJsonArray("universalApp")) {
            if (entry.getAsJsonObject().has("id")
                    && entry.getAsJsonObject().get("id").getAsString().startsWith(topId)) {
                entry.getAsJsonObject().remove("col");
            }
        }
        final var slot = slot(profile, fixture.slot().arm(), fixture.slot().skinColor());
        final var body = BedrockPersonaBody.assemble(slot, fixture.packs(), null);
        final var result = PersonaAssembler.assemble(body, slot, fixture.packs());
        final var image = result.animations().getFirst().image();
        final byte[] raw =
                Files.readAllBytes(Path.of(System.getenv("STACKANVIL_ANIMATED_BODY_RGBA")));
        assertEquals(image.getWidth() * image.getHeight() * 4, raw.length);
        final int[] expected = new int[raw.length / 4];
        for (int pixel = 0; pixel < expected.length; pixel++) {
            final int offset = pixel * 4;
            expected[pixel] =
                    (raw[offset + 3] & 255) << 24
                            | (raw[offset] & 255) << 16
                            | (raw[offset + 1] & 255) << 8
                            | raw[offset + 2] & 255;
        }
        assertArrayEquals(expected, image.getRGB(0, 0, 128, 256, null, 0, 128));
    }

    private static BodyFixture bodyFixture(final int frames) throws Exception {
        final var starter =
                BedrockPersonaProfileTest.starterSlot(BedrockCharacterProfiles.Starter.STEVE);
        final Map<String, BedrockMarketplaceAssets.Pack> packs = new LinkedHashMap<>();
        final String skeleton = id(starter, "persona_skeleton");
        final String body = id(starter, "persona_body");
        packs.put(
                skeleton,
                pack(
                        skeleton,
                        """
                        {"piece_type":"persona_skeleton","geometry_sources":[{"geometry":"geometry.skeleton","arm_size":""}]}
                        """,
                        """
                        {"geometry.skeleton":{"bones":[{"name":"root"},{"name":"body","parent":"root","pivot":[0,24,0]},
                          {"name":"leftArm","parent":"body","pivot":[5,22,0]},{"name":"rightArm","parent":"body","pivot":[-5,22,0]}]}}
                        """,
                        Map.of()));
        packs.put(
                body,
                pack(
                        body,
                        """
                        {"piece_type":"persona_body","clothing_map":"clothing.tga","geometry_sources":[
                          {"zone":"left_arm","geometry":"geometry.left","arm_size":"wide"},
                          {"zone":"right_arm","geometry":"geometry.right","arm_size":"wide"},
                          {"zone":"left_arm","geometry":"geometry.unused","arm_size":"slim"}]}
                        """,
                        """
                        {"geometry.left":{"bones":[{"name":"leftArm","parent":"body","cubes":[{"origin":[0,0,0],"size":[1,1,1],"uv":[0,0]}]}]},
                         "geometry.right":{"bones":[{"name":"rightArm","parent":"body","cubes":[{"origin":[0,0,0],"size":[1,1,1],"uv":[0,0]}]}]}}
                        """,
                        Map.of("clothing.tga", clothingMap())));
        final BufferedImage skin = image(128, 128, 0xFF804020);
        final BufferedImage top = image(128, 128 * frames, 0);
        top.setRGB(10, 12, 0xFF102040);
        if (frames > 1) {
            top.setRGB(20, 128 + 30, 0xFF406020);
        }
        for (final var entry : Map.of("persona_skin", skin, "persona_top", top).entrySet()) {
            final String id = id(starter, entry.getKey());
            packs.put(
                    id,
                    pack(
                            id,
                            "{\"piece_type\":\""
                                    + entry.getKey()
                                    + "\",\"texture_sources\":[{\"texture\":\"texture.png\",\"frames\":"
                                    + (entry.getKey().equals("persona_top") ? frames : 1)
                                    + ",\"animated\":true}]}",
                            "{}",
                            Map.of("texture.png", png(entry.getValue()))));
        }
        final String replacement = UUID.randomUUID().toString();
        packs.put(
                replacement,
                pack(
                        replacement,
                        """
                        {"piece_type":"persona_arms","geometry_sources":[
                          {"zone":["left_arm"],"side":"left","geometry":"geometry.arm","texture":"texture.png","body_size":"medium","arm_size":"wide"},
                          {"zone":["right_arm"],"side":"right","geometry":"geometry.unused","texture":"missing.png","body_size":"medium","arm_size":"slim"}]}
                        """,
                        """
                        {"geometry.arm":{"bones":[{"name":"leftArmArmor","parent":"leftArm","cubes":[{"origin":[0,0,0],"size":[1,1,1],"uv":[0,0]}]}]}}
                        """,
                        Map.of("texture.png", png(image(2, 2, 0xFFCC9966)))));
        final JsonObject profile = starter.profile().deepCopy();
        profile.getAsJsonObject("personaCollection")
                .getAsJsonArray("universalApp")
                .add(JsonParser.parseString("{\"id\":\"" + replacement + "/l\"}"));
        final var slot = slot(profile, starter.arm(), starter.skinColor());
        return new BodyFixture(slot, packs);
    }

    private static double span(final JsonObject mesh) {
        final var positions = mesh.getAsJsonArray("positions").asList();
        return positions.stream()
                        .mapToDouble(vertex -> vertex.getAsJsonArray().get(0).getAsDouble())
                        .max()
                        .orElseThrow()
                - positions.stream()
                        .mapToDouble(vertex -> vertex.getAsJsonArray().get(0).getAsDouble())
                        .min()
                        .orElseThrow();
    }

    static BedrockBuiltinAssets.Contents assets() throws Exception {
        return BedrockBuiltinAssets.index(
                "1.26.51.1",
                NativeAssetFixture.read(Path.of(System.getenv("STACKANVIL_OFFICIAL_PERSONA"))));
    }

    static Map<String, BedrockMarketplaceAssets.Pack> packs(
            final BedrockBuiltinAssets.Contents assets, final BedrockPersonaProfile handles)
            throws Exception {
        final Map<String, BedrockMarketplaceAssets.Pack> result = new LinkedHashMap<>();
        for (final var handle : handles.pieces()) {
            result.put(handle.id(), assets.piece(handle.id()));
        }
        return result;
    }

    private static String id(final BedrockCharacterProfiles.Slot slot, final String type) {
        return slot.pieceIds().stream()
                .map(recipe -> recipe.split("/", 2)[0])
                .filter(id -> type.equals(BedrockPersonaProfile.defaultType(id)))
                .findFirst()
                .orElseThrow();
    }

    static BedrockCharacterProfiles.Slot slot(
            final JsonObject profile, final String arm, final String color) {
        final List<String> ids =
                profile
                        .getAsJsonObject("personaCollection")
                        .getAsJsonArray("universalApp")
                        .asList()
                        .stream()
                        .map(entry -> entry.getAsJsonObject())
                        .filter(entry -> entry.has("id"))
                        .map(entry -> entry.get("id").getAsString())
                        .toList();
        return new BedrockCharacterProfiles.Slot(1, arm, color, ids, "test-profile", profile);
    }

    static Map<String, JsonObject> bones(final PersonaModel.Converted model) {
        final Map<String, JsonObject> result = new LinkedHashMap<>();
        for (final var bone
                : JsonParser.parseString(model.geometry())
                        .getAsJsonObject()
                        .getAsJsonArray("minecraft:geometry")
                        .get(0)
                        .getAsJsonObject()
                        .getAsJsonArray("bones")) {
            final var node = bone.getAsJsonObject();
            result.put(node.get("name").getAsString(), node);
        }
        return result;
    }

    private static void parse(final PersonaModel.Converted model) {
        BedrockGeometryModel.fromJson(
                com.viaversion.viaversion.libs.gson.JsonParser.parseString(model.geometry())
                        .getAsJsonObject());
    }

    private static BedrockMarketplaceAssets.Pack pack(
            final String id,
            final String meta,
            final String geometry,
            final Map<String, byte[]> files) {
        final Map<String, byte[]> result = new LinkedHashMap<>(files);
        result.put("piece.meta.json", meta.getBytes(StandardCharsets.UTF_8));
        result.put("piece.geometry.json", geometry.getBytes(StandardCharsets.UTF_8));
        return new BedrockMarketplaceAssets.Pack(id, result);
    }

    private static byte[] clothingMap() {
        final byte[] bytes = new byte[18 + 128 * 128 * 4];
        bytes[2] = 2;
        bytes[12] = (byte) 128;
        bytes[14] = (byte) 128;
        bytes[16] = 32;
        bytes[17] = 32;
        final int offset = 18 + (12 * 128 + 10) * 4;
        bytes[offset + 1] = (byte) 129;
        bytes[offset + 2] = (byte) 127;
        bytes[offset + 3] = (byte) 255;
        return bytes;
    }

    private static BufferedImage image(final int width, final int height, final int color) {
        final BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                result.setRGB(x, y, color);
            }
        }
        return result;
    }

    private static byte[] png(final BufferedImage image) throws Exception {
        final var output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }

    private record BodyFixture(
            BedrockCharacterProfiles.Slot slot, Map<String, BedrockMarketplaceAssets.Pack> packs) {
    }

}
