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
import net.pistonmaster.stackanvil.persona.PersonaSources;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.viaversion.viafabricplus.bedrock.render.BedrockGeometry;

import io.netty.buffer.Unpooled;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.RandomSource;
import net.raphimc.viabedrock.protocol.types.model.SkinType;
import net.raphimc.viabedrock.protocol.types.primitive.ImageType;

import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

final class BedrockPersonaCapeTest {

    @TempDir
    Path directory;

    @Test
    void preservesAttachmentAndUvOrientationAcrossTextureResolutions() throws Exception {
        final var slot =
                BedrockPersonaProfileTest.starterSlot(BedrockCharacterProfiles.Starter.STEVE);
        final JsonObject library =
                JsonParser.parseString(
                                """
                                {"geometry.cape":{"texturewidth":64,"textureheight":32,"bones":[
                                  {"name":"root","pivot":[0,0,0]},
                                  {"name":"body","parent":"root","pivot":[0,24,0]},
                                  {"name":"cape","parent":"body","pivot":[0,24,3],"rotation":[0,180,0],
                                   "cubes":[{"origin":[-5,8,3],"size":[10,16,1],"uv":[0,0]}]}]}}
                                """)
                        .getAsJsonObject();
        final JsonObject original = library.deepCopy();
        for (final boolean mirror : List.of(false, true)) {
            library.getAsJsonObject("geometry.cape")
                    .getAsJsonArray("bones")
                    .get(2)
                    .getAsJsonObject()
                    .getAsJsonArray("cubes")
                    .get(0)
                    .getAsJsonObject()
                    .addProperty("mirror", mirror);
            List<Vertex> baseline = null;
            for (final int resolution : List.of(1, 2, 4)) {
                final var texture =
                        new PersonaSources.Texture(
                                new JsonObject(),
                                new JsonObject(),
                                new BufferedImage(
                                        64 * resolution,
                                        32 * resolution,
                                        BufferedImage.TYPE_INT_ARGB),
                                null,
                                1);
                final var cape =
                        new BedrockPersonaCape(
                                UUID.randomUUID().toString(), texture, new JsonObject(), slot);
                final Map<String, JsonObject> bones = new LinkedHashMap<>();
                bones.put(
                        "root",
                        JsonParser.parseString("{\"name\":\"root\",\"pivot\":[0,0,0]}")
                                .getAsJsonObject());
                bones.put(
                        "body",
                        JsonParser.parseString(
                                        "{\"name\":\"body\",\"parent\":\"root\",\"pivot\":[2,20,1]}")
                                .getAsJsonObject());
                final JsonObject body = bones.get("body").deepCopy();
                cape.bind(bones, library, 7, 11, 512);
                assertEquals(body, bones.get("body"));
                final var vertices =
                        vertices(
                                bones,
                                512,
                                7,
                                11,
                                texture.image().getWidth(),
                                texture.image().getHeight());
                assertEquals(24, vertices.size());
                if (baseline == null) {
                    baseline = vertices;
                } else {
                    for (int index = 0; index < vertices.size(); index++) {
                        assertEquals(baseline.get(index).u(), vertices.get(index).u(), 0.000001);
                        assertEquals(baseline.get(index).v(), vertices.get(index).v(), 0.000001);
                        assertEquals(
                                baseline.get(index).position(), vertices.get(index).position());
                    }
                }
                assertEquals(4, bones.get("cape").getAsJsonArray("pivot").get(2).getAsInt());
                assertThrows(IOException.class, () -> cape.bind(bones, library, 7, 11, 512));
            }
        }
        original.getAsJsonObject("geometry.cape")
                .getAsJsonArray("bones")
                .get(2)
                .getAsJsonObject()
                .getAsJsonArray("cubes")
                .get(0)
                .getAsJsonObject()
                .addProperty("mirror", true);
        assertEquals(original, library);
    }

    @Test
    void resolvesCapeReferencesSeparatelyFromPersonaPacketHandles() throws Exception {
        final var original =
                BedrockPersonaProfileTest.starterSlot(BedrockCharacterProfiles.Starter.STEVE);
        final String pack = UUID.randomUUID().toString();
        final String product = UUID.randomUUID().toString();
        final JsonObject profile = original.profile().deepCopy();
        final var entries =
                profile.getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        entries.add(JsonParser.parseString("{\"id\":\"" + pack + "/f\"}"));
        final var slot = BedrockPersonaBodyTest.slot(profile, original.arm(), original.skinColor());
        final var catalog =
                List.of(
                        new BedrockCharacterProfiles.WardrobeItem(
                                product, "Cape", "persona_capes", "", pack, true, -1, false));
        final var references = BedrockPersonaCape.references(slot, catalog);
        assertEquals(List.of(new BedrockPersonaAssets.Reference(pack, product, false)), references);
        final var handles = BedrockPersonaProfile.from(slot, catalog);
        assertFalse(handles.pieces().stream().anyMatch(piece -> piece.packId().equals(pack)));
        assertThrows(
                IOException.class,
                () ->
                        BedrockPersonaCape.references(
                                slot, List.of(catalog.getFirst(), catalog.getFirst())));
        entries.add(entries.get(entries.size() - 1).deepCopy());
        assertThrows(
                IOException.class,
                () ->
                        BedrockPersonaCape.references(
                                BedrockPersonaBodyTest.slot(
                                        profile, original.arm(), original.skinColor()),
                                catalog));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_OFFICIAL_PERSONA", matches = ".+")
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_CAPE_CAPTURE", matches = ".+")
    void matchesNativeCapeGeometryUvsAndTextureAtAllFourHeights() throws Exception {
        final Path capture = Path.of(System.getenv("STACKANVIL_CAPE_CAPTURE"));
        final var receipt =
                JsonParser.parseString(Files.readString(capture.resolve("receipt.json")))
                        .getAsJsonObject();
        final var evidence =
                JsonParser.parseString(Files.readString(capture.resolve("result.json")))
                        .getAsJsonObject();
        final String packId = evidence.get("cape").getAsString();
        final var capePack =
                BedrockMarketplaceAssets.decode(
                        Files.readAllBytes(capture.resolve("cape-pack.zip")),
                        packId, List.of(BedrockMarketplaceAssets.receiptKeys(receipt).get(packId)));
        final var assets = BedrockPersonaBodyTest.assets();
        final var original =
                BedrockPersonaProfileTest.starterSlot(BedrockCharacterProfiles.Starter.STEVE);
        for (final var height : BedrockCharacterProfiles.Height.values()) {
            final var wardrobe =
                    new BedrockCharacterProfiles.AccountWardrobe(
                            List.of(original),
                            1,
                            1,
                            JsonParser.parseString(
                                            "{\"version\":\"0.1.0\",\"personaCollection\":{\"universalApp\":[{}]}}")
                                    .getAsJsonObject());
            final var profile =
                    height == BedrockCharacterProfiles.height(original).orElseThrow()
                            ? original.profile().deepCopy()
                            : BedrockCharacterProfiles.heightChangeRequest(wardrobe, 1, height)
                                    .getAsJsonArray("appearanceObjects")
                                    .get(1)
                                    .getAsJsonObject()
                                    .getAsJsonObject("personaAppearance");
            final var selected =
                    BedrockPersonaBodyTest.slot(profile, original.arm(), original.skinColor());
            final var handles = BedrockPersonaProfile.from(selected, List.of());
            final var packs = new LinkedHashMap<>(BedrockPersonaBodyTest.packs(assets, handles));
            profile.getAsJsonObject("personaCollection")
                    .getAsJsonArray("universalApp")
                    .add(JsonParser.parseString("{\"id\":\"" + packId + "\"}"));
            final var slot =
                    BedrockPersonaBodyTest.slot(profile, original.arm(), original.skinColor());
            assertFalse(BedrockPersonaBody.available(slot, handles, packs));
            packs.put(packId, capePack);
            assertTrue(BedrockPersonaBody.available(slot, handles, packs));
            final var body =
                    BedrockPersonaBody.assemble(slot, packs, assets.model("geometry.cape"));
            final var bones = BedrockPersonaBodyTest.bones(body);
            final var cape = BedrockPersonaCape.read(slot, packs);
            final var uv =
                    bones.get("cape")
                            .getAsJsonArray("cubes")
                            .get(0)
                            .getAsJsonObject()
                            .getAsJsonObject("uv")
                            .getAsJsonObject("north")
                            .getAsJsonArray("uv");
            final int x = uv.get(0).getAsInt() - 1;
            final int y = uv.get(1).getAsInt() - 1;
            final BufferedImage image = cape.image();
            for (int sy = 0; sy < image.getHeight(); sy++) {
                for (int sx = 0; sx < image.getWidth(); sx++) {
                    assertEquals(image.getRGB(sx, sy), body.atlas().getRGB(x + sx, y + sy));
                }
            }
            final var actual =
                    vertices(
                            bones,
                            body.atlas().getWidth(),
                            x,
                            y,
                            image.getWidth(),
                            image.getHeight());
            final var expected =
                    JsonParser.parseString(
                                    Files.readString(
                                            capture.resolve(
                                                    height.name().toLowerCase(Locale.ROOT)
                                                            + "-cape-mesh.json")))
                            .getAsJsonObject();
            final float bodyHeight = bones.get("body").getAsJsonArray("pivot").get(1).getAsFloat();
            assertEquals(24, actual.size());
            for (final var vertex : actual) {
                boolean matched = false;
                for (int index = 0; index < expected.getAsJsonArray("positions").size(); index++) {
                    final var position =
                            vector(
                                    expected.getAsJsonArray("positions")
                                            .get(index)
                                            .getAsJsonArray());
                    position.y += bodyHeight;
                    position.z = 2 - position.z;
                    final var normal =
                            vector(expected.getAsJsonArray("normals").get(index).getAsJsonArray());
                    normal.z = -normal.z;
                    final var nativeUv = expected.getAsJsonArray("uvs").get(index).getAsJsonArray();
                    if (vertex.position().distance(position) < 0.0005
                            && vertex.normal().distance(normal) < 0.0001
                            && Math.abs(vertex.u() - nativeUv.get(0).getAsFloat()) < 0.000001
                            && Math.abs(vertex.v() - nativeUv.get(1).getAsFloat()) < 0.000001) {
                        matched = true;
                    }
                }
                assertTrue(matched, () -> height + " cape vertex differs: " + vertex);
            }
            final var assembled = PersonaAssembler.assemble(body, slot, packs);
            assertEquals(bones.get("cape"), BedrockPersonaBodyTest.bones(assembled).get("cape"));
            final var store =
                    new BedrockAppearanceStore(
                            this.directory.resolve(height.name()),
                            _ -> new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB));
            store.importPersona(
                    "123", assembled, "cape-fixture", slot.arm(), slot.skinColor(), handles);
            final var saved = store.load("123").skinData("{}");
            final var buffer = Unpooled.buffer();
            try {
                final var type = new SkinType();
                type.write(buffer, saved);
                final var decoded = type.read(buffer);
                assertEquals(assembled.geometry(), decoded.geometryData());
                assertEquals(assembled.animations().size(), decoded.animations().size());
                assertArrayEquals(
                        ImageType.getImageData(
                                assembled.atlas()),
                        ImageType.getImageData(
                                decoded.skinData()));
            } finally {
                buffer.release();
            }
        }
    }

    private static List<Vertex> vertices(
            final Map<String, JsonObject> bones,
            final int atlasSize,
            final int x,
            final int y,
            final int width,
            final int height) {
        final JsonObject model = new JsonObject();
        final JsonObject description = new JsonObject();
        final JsonObject document = new JsonObject();
        description.addProperty("identifier", "geometry.test");
        description.addProperty("texture_width", atlasSize);
        description.addProperty("texture_height", atlasSize);
        model.add("description", description);
        final JsonArray array = new JsonArray();
        for (final String name : List.of("root", "waist", "body", "cape")) {
            if (bones.containsKey(name)) {
                array.add(bones.get(name));
            }
        }
        model.add("bones", array);
        final JsonArray models = new JsonArray();
        models.add(model);
        document.add("minecraft:geometry", models);
        final var geometry = BedrockGeometryModel.fromJson(document.toString()).getFirst();
        final var animated = BedrockGeometry.animatedModel(geometry, Map.of());
        ModelPart part = animated.model().root();
        final PoseStack pose = new PoseStack();
        for (final String name : List.of("root", "waist", "body", "cape", "cube_0")) {
            if (!part.hasChild(name)) {
                continue;
            }
            part = part.getChild(name);
            part.translateAndRotate(pose);
        }
        final List<Vertex> result = new ArrayList<>();
        for (final var polygon : part.getRandomCube(RandomSource.create()).polygons) {
            for (final var vertex : polygon.vertices()) {
                final var position =
                        pose.last()
                                .pose()
                                .transformPosition(
                                        new Vector3f(vertex.x(), vertex.y(), vertex.z()).div(16))
                                .mul(16);
                position.y = 24 - position.y;
                final var normal = pose.last().normal().transform(new Vector3f(polygon.normal()));
                normal.y = -normal.y;
                result.add(
                        new Vertex(
                                position,
                                normal,
                                (vertex.u() * atlasSize - x) / width,
                                (vertex.v() * atlasSize - y) / height));
            }
        }
        return result;
    }

    private static Vector3f vector(final JsonArray vector) {
        return new Vector3f(
                vector.get(0).getAsFloat(), vector.get(1).getAsFloat(), vector.get(2).getAsFloat());
    }

    private record Vertex(Vector3f position, Vector3f normal, float u, float v) {
    }

}
