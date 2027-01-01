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

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

final class BedrockClassicModelTest {

    @Test
    void rejectsDeepSiblingsBeforeConvertingLocalAndExternalGeometryDocuments() {
        final String nested = "[".repeat(40) + "0" + "]".repeat(40);
        final String data = """
                {"geometry.sample":{"bones":[{"name":"body"}]},"metadata":%s}
                """.formatted(nested);
        assertThrows(IOException.class, () -> BedrockClassicModel.read(data, "geometry.sample"));
        final JsonObject library = JsonParser.parseString(data).getAsJsonObject();
        assertThrows(IOException.class, () -> BedrockClassicModel.read(
                """
                {"geometry.child:geometry.sample":{"bones":[]}}
                """, "geometry.child", _ -> library));
    }

    @Test
    void unrelatedNumbersAreNotValidatedAsSelectedBoneCoordinates() throws IOException {
        final var model = BedrockClassicModel.read("""
                {"geometry.sample":{"bones":[{"name":"body"}]},"metadata":{"id":1000000}}
                """, "geometry.sample");
        assertEquals("geometry.sample", model.identifier());
    }

    @Test
    void foldsLegacyBoneNamesBeforeInheritanceAndParentResolution() throws IOException {
        final var model = BedrockClassicModel.read("""
                {"geometry.base":{"bones":[{"name":"rightArm","pivot":[-5,22,0],
                  "cubes":[{"origin":[0,0,0],"size":[1,1,1],"uv":[0,0]}]}]},
                 "geometry.child:geometry.base":{"bones":[
                  {"name":"RIGHTARM","pivot":[-6,23,0],
                   "cubes":[{"origin":[1,0,0],"size":[1,1,1],"uv":[0,0]}]},
                  {"name":"rightItem","parent":"RightArm","pivot":[-6,13,0]},
                  {"name":"accessory","parent":"RIGHTITEM"}]}}
                """, "geometry.child");
        final var decoded = BedrockGeometryModel.fromJson(model.geometry()).getFirst();
        assertEquals(3, decoded.bones().size());
        final var arm = decoded.bones().stream().filter(bone -> bone.getName().equals("rightarm")).findFirst().orElseThrow();
        assertEquals(2, arm.getCubes().size());
        assertEquals(23, arm.getPivot().getY());
        for (final var bone : decoded.bones()) {
            if (!bone.getParent().isEmpty()) {
                assertTrue(decoded.bones().stream().anyMatch(parent -> parent.getName().equals(bone.getParent())));
            }
        }
        assertEquals(model, BedrockClassicModel.read(model.geometry(), model.identifier()));
    }

    @Test
    void keepsNonAsciiLegacyNamesDistinctAndRejectsFoldedAmbiguity() throws IOException {
        final var model = BedrockClassicModel.read("""
                {"geometry.sample":{"bones":[{"name":"İArm"},{"name":"iarm"},
                  {"name":"item","parent":"İARM"}]}}
                """, "geometry.sample");
        final var bones = BedrockGeometryModel.fromJson(model.geometry()).getFirst().bones();
        assertEquals(3, bones.size());
        final var item = bones.stream().filter(bone -> !bone.getParent().isEmpty()).findFirst().orElseThrow();
        assertTrue(bones.stream().anyMatch(bone -> bone.getName().equals(item.getParent())));
        for (final String data : new String[] {
            "{\"geometry.sample\":{\"bones\":[{\"name\":\"arm\"},{\"name\":\"ARM\"}]}}",
            "{\"geometry.sample\":{\"bones\":[{\"name\":\"arm\",\"parent\":\"ARM\"}]}}"}) {
            assertThrows(IOException.class, () -> BedrockClassicModel.read(data, "geometry.sample"));
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_VEX_GEOMETRY", matches = ".+")
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_LEGACY_GEOMETRY", matches = ".+")
    void resolvesTheLicensedLegacyVexParent() throws IOException {
        final String data = Files.readString(Path.of(System.getenv("STACKANVIL_NATIVE_VEX_GEOMETRY")));
        final JsonObject library = JsonParser.parseString(Files.readString(Path.of(System.getenv("STACKANVIL_LEGACY_GEOMETRY")))).getAsJsonObject();
        final var model = BedrockClassicModel.read(data, "geometry.vex", _ -> library);
        final var bones = BedrockGeometryModel.fromJson(model.geometry()).getFirst().bones();
        final var item = bones.stream().filter(bone -> bone.getName().equals("rightitem")).findFirst().orElseThrow();
        final var parent = bones.stream().filter(bone -> bone.getName().equals(item.getParent())).findFirst().orElseThrow();
        assertFalse(parent.getCubes().isEmpty());
        assertTrue(item.getCubes().isEmpty());
        assertEquals(model, BedrockClassicModel.read(model.geometry(), model.identifier()));
    }

    @Test
    void resolvesLibraryParentsWhileKeepingPackOverrides() throws IOException {
        final JsonObject library =
                JsonParser.parseString(
                                """
                                {"geometry.base":{"texturewidth":128,"textureheight":32,"bones":[{"name":"body"}]},
                                 "geometry.middle:geometry.base":{"bones":[{"name":"hat","parent":"body"}]}}
                                """)
                        .getAsJsonObject();
        final var model =
                BedrockClassicModel.read(
                        """
                        {"geometry.base":{"texturewidth":64,"textureheight":128,"bones":[{"name":"body"}]},
                         "geometry.child:geometry.middle":{"bones":[{"name":"antenna","parent":"hat"}]}}
                        """,
                        "geometry.child",
                        _ -> library);
        final var decoded = BedrockGeometryModel.fromJson(model.geometry()).getFirst();
        assertEquals(64, decoded.textureSize().getX());
        assertEquals(128, decoded.textureSize().getY());
        assertEquals(3, decoded.bones().size());
        assertEquals(model, BedrockClassicModel.read(model.geometry(), model.identifier()));
    }

    @Test
    void resolvesModernLibraryParentsAndDirectLibraryModels() throws IOException {
        final JsonObject library =
                JsonParser.parseString(
                                """
                                {"format_version":"1.12.0","minecraft:geometry":[
                                  {"description":{"identifier":"geometry.base","texture_width":128,"texture_height":32},
                                   "bones":[{"name":"body","cubes":[{"origin":[0,0,0],"size":[1,1,1],"uv":[0,0]}]}]}]}
                                """)
                        .getAsJsonObject();
        final var source = (BedrockClassicModel.ModelSource) _ -> library;
        final var direct = BedrockClassicModel.read("{}", "geometry.base", source);
        final var absent =
                BedrockClassicModel.read(
                        "{\"format_version\":\"1.12.0\",\"minecraft:geometry\":[]}",
                        "geometry.base",
                        source);
        assertEquals(direct, absent);
        final var child =
                BedrockClassicModel.read(
                        """
                        {"geometry.child:geometry.base":{"bones":[{"name":"hat","parent":"body"}]}}
                        """,
                        "geometry.child",
                        source);
        assertEquals(
                128,
                BedrockGeometryModel.fromJson(child.geometry()).getFirst().textureSize().getX());
        assertEquals(
                1,
                BedrockGeometryModel.fromJson(direct.geometry())
                        .getFirst()
                        .bones()
                        .getFirst()
                        .getCubes()
                        .size());
        assertEquals(
                2, BedrockGeometryModel.fromJson(child.geometry()).getFirst().bones().size());
    }

    @Test
    void rejectsCyclesAcrossPackAndLibrary() {
        final JsonObject library =
                JsonParser.parseString(
                                """
                                {"geometry.parent:geometry.child":{"bones":[]}}
                                """)
                        .getAsJsonObject();
        assertThrows(
                IOException.class,
                () ->
                        BedrockClassicModel.read(
                                """
                                {"geometry.child:geometry.parent":{"bones":[]}}
                                """,
                                "geometry.child",
                                _ -> library));
    }

    @Test
    void inheritsBonesAndDimensionsThroughSeveralModels() throws IOException {
        final var model =
                BedrockClassicModel.read(
                        """
                        {"format_version":"1.8.0",
                          "geometry.base":{"texturewidth":128,"textureheight":32,"bones":[
                            {"name":"body","pivot":[0,12,0],"cubes":[{"origin":[0,0,0],"size":[2,2,2],"uv":[0,0]}]},
                            {"name":"head","parent":"body","pivot":[0,24,0]}]},
                          "geometry.middle:geometry.base":{"textureheight":64,"bones":[{"name":"accessory","parent":"head"}]},
                          "geometry.child:geometry.middle":{"visible_bounds_height":3,"bones":[
                            {"name":"body","pivot":[0,10,0],"cubes":[{"origin":[2,0,0],"size":[1,1,1],"uv":[8,0]}]}]}}
                        """,
                        "geometry.child");
        final var decoded = BedrockGeometryModel.fromJson(model.geometry()).getFirst();
        assertEquals(128, decoded.textureSize().getX());
        assertEquals(64, decoded.textureSize().getY());
        assertEquals(3, decoded.bones().size());
        final var body =
                decoded.bones().stream()
                        .filter(b -> b.getName().equals("body"))
                        .findFirst()
                        .orElseThrow();
        assertEquals(2, body.getCubes().size());
        assertEquals(10, body.getPivot().getY());
        final var accessory =
                decoded.bones().stream()
                        .filter(b -> b.getName().equals("accessory"))
                        .findFirst()
                        .orElseThrow();
        assertEquals("head", accessory.getParent());
        assertEquals(
                3,
                selected(model)
                        .getAsJsonObject("description")
                        .get("visible_bounds_height")
                        .getAsInt());
        assertEquals(model, BedrockClassicModel.read(model.geometry(), model.identifier()));
    }

    @Test
    void appliesChildInflationToInheritedCubesBeforeAppendingLocalCubes() throws IOException {
        final var model =
                BedrockClassicModel.read(
                        """
                        {"geometry.base":{"bones":[{"name":"body","mirror":true,"inflate":0.5,"neverRender":true,
                          "cubes":[{"origin":[0,0,0],"size":[2,2,2],"uv":[0,0]}]}]},
                         "geometry.child:geometry.base":{"bones":[{"name":"body","mirror":false,"inflate":1,
                          "cubes":[{"origin":[2,0,0],"size":[1,1,1],"uv":[8,0],"inflate":0.25}]}]}}
                        """,
                        "geometry.child");
        final var decoded = BedrockGeometryModel.fromJson(model.geometry()).getFirst();
        assertEquals(64, decoded.textureSize().getX());
        assertEquals(64, decoded.textureSize().getY());
        final var cubes = decoded.bones().getFirst().getCubes();
        assertEquals(2, cubes.size());
        assertTrue(cubes.get(0).isMirror());
        assertFalse(cubes.get(1).isMirror());
        assertEquals(1, cubes.get(0).getInflate());
        assertEquals(0.25, cubes.get(1).getInflate());
        assertEquals(
                0,
                BedrockGeometryModel.fromJson(
                                BedrockClassicModel.read(
                                                """
                                                {"geometry.hidden":{"bones":[{"name":"body","neverRender":true,
                                                  "cubes":[{"origin":[0,0,0],"size":[2,2,2],"uv":[0,0]}]}]}}
                                                """,
                                                "geometry.hidden")
                                        .geometry())
                        .getFirst()
                        .bones()
                        .getFirst()
                        .getCubes()
                        .size());
    }

    @Test
    void resetsInheritedCubesAndRetainsParentInflationWhenChildInflationIsZero() throws IOException {
        final String document = """
                {"geometry.base":{"bones":[{"name":"body","inflate":0.5,
                  "cubes":[{"origin":[0,0,0],"size":[2,2,2],"uv":[0,0]}]}]},
                 "geometry.child:geometry.base":{"bones":[{"name":"body","reset":true,
                  "cubes":[{"origin":[2,0,0],"size":[1,1,1],"uv":[8,0],"inflate":0.25}]}]}}
                """;
        final var reset = BedrockGeometryModel.fromJson(
                BedrockClassicModel.read(document, "geometry.child").geometry()).getFirst();
        assertEquals(1, reset.bones().getFirst().getCubes().size());
        assertEquals(0.25, reset.bones().getFirst().getCubes().get(0).getInflate());
        final var retained = BedrockGeometryModel.fromJson(BedrockClassicModel.read(
                document.replace("\"reset\":true", "\"inflate\":0"), "geometry.child").geometry()).getFirst();
        assertEquals(2, retained.bones().getFirst().getCubes().size());
        assertEquals(0.5, retained.bones().getFirst().getCubes().get(0).getInflate());
        assertEquals(0.25, retained.bones().getFirst().getCubes().get(1).getInflate());
    }

    @Test
    void mergesPolygonBuffersWithIndependentIndicesAndUvUnits() throws IOException {
        final var model =
                BedrockClassicModel.read(
                        """
                        {"geometry.base":{"texturewidth":128,"textureheight":64,"bones":[{"name":"body","poly_mesh":{
                          "positions":[[0,0,0],[1,0,0],[0,1,0]],"normals":[[0,0,1]],
                          "uvs":[[0,0],[128,0],[0,64]],"polys":[[[0,0,0],[1,0,1],[2,0,2]]]}}]},
                         "geometry.child:geometry.base":{"bones":[{"name":"body","poly_mesh":{
                          "normalized_uvs":true,"positions":[[0,0,1],[1,0,1],[0,1,1]],
                          "normals":[[0,1,0],[0,1,0],[0,1,0]],"uvs":[[0,0],[1,0],[0,1]],"polys":"tri_list"}}]}}
                        """,
                        "geometry.child");
        final var mesh =
                selected(model)
                        .getAsJsonArray("bones")
                        .get(0)
                        .getAsJsonObject()
                        .getAsJsonObject("poly_mesh");
        assertEquals(6, mesh.getAsJsonArray("positions").size());
        assertEquals(4, mesh.getAsJsonArray("normals").size());
        assertEquals(6, mesh.getAsJsonArray("uvs").size());
        final JsonArray child = mesh.getAsJsonArray("polys").get(1).getAsJsonArray();
        assertEquals(4, child.get(1).getAsJsonArray().get(0).getAsInt());
        assertEquals(2, child.get(1).getAsJsonArray().get(1).getAsInt());
        assertEquals(4, child.get(1).getAsJsonArray().get(2).getAsInt());
        assertEquals(1, mesh.getAsJsonArray("uvs").get(1).getAsJsonArray().get(0).getAsDouble());
    }

    @Test
    void rejectsMissingCyclicAndAmbiguousParentsAndModernInheritance() {
        for (final String geometry
                : new String[] {
                    "{\"geometry.child:geometry.missing\":{}}",
                    "{\"geometry.child:geometry.parent\":{},\"geometry.parent:geometry.child\":{}}",
                    "{\"geometry.child\":{},\"geometry.child:geometry.parent\":{},\"geometry.parent\":{}}",
                    "{\"format_version\":\"1.12.0\",\"geometry.child:geometry.parent\":{},\"geometry.parent\":{}}"
                }) {
            assertThrows(
                    IOException.class, () -> BedrockClassicModel.read(geometry, "geometry.child"));
        }
    }

    @Test
    void validatesHierarchyAfterMergingRatherThanWithinEachFragment() throws IOException {
        final var model =
                BedrockClassicModel.read(
                        """
                        {"geometry.base":{"bones":[{"name":"body"}]},
                         "geometry.child:geometry.base":{"bones":[{"name":"head","parent":"body"}]}}
                        """,
                        "geometry.child");
        assertEquals(
                2, BedrockGeometryModel.fromJson(model.geometry()).getFirst().bones().size());
        assertThrows(
                IOException.class,
                () ->
                        BedrockClassicModel.read(
                                """
                                {"geometry.base":{"bones":[{"name":"body","parent":"head"}]},
                                 "geometry.child:geometry.base":{"bones":[{"name":"head","parent":"body"}]}}
                                """,
                                "geometry.child"));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_LEGACY_GEOMETRY", matches = ".+")
    void decodesThePublishedMojangLegacyModelLibrary() throws IOException {
        final String data = Files.readString(Path.of(System.getenv("STACKANVIL_LEGACY_GEOMETRY")));
        final var document = JsonParser.parseString(data).getAsJsonObject();
        int inherited = 0;
        for (final String key : document.keySet()) {
            if (!key.contains(":")) {
                continue;
            }
            final var model = BedrockClassicModel.read(data, key.substring(0, key.indexOf(':')));
            assertEquals(1, BedrockGeometryModel.fromJson(model.geometry()).size());
            assertEquals(model, BedrockClassicModel.read(model.geometry(), model.identifier()));
            inherited++;
        }
        assertTrue(inherited >= 7);
    }

    @Test
    void aModelWithoutTheTextureSizeUsesTheSkinLayout() throws IOException {
        // Lifeboat sends player skins whose 1.21.0 geometry omits the texture size.
        final var model = BedrockClassicModel.read("""
                {"format_version":"1.21.0","minecraft:geometry":[{"description":{"identifier":"geometry.humanoid.custom"},
                  "bones":[{"name":"root"},{"name":"leftSleeve","parent":"root",
                   "cubes":[{"origin":[4,12,-2],"size":[4,12,4],"uv":[48,48],"inflate":0.25}]}]}]}
                """, "geometry.humanoid.custom");
        final JsonObject description = selected(model).getAsJsonObject("description");
        assertEquals(64, description.get("texture_width").getAsInt());
        assertEquals(64, description.get("texture_height").getAsInt());
    }

    private static JsonObject selected(final BedrockClassicModel model) {
        return JsonParser.parseString(model.geometry())
                .getAsJsonObject()
                .getAsJsonArray("minecraft:geometry")
                .get(0)
                .getAsJsonObject();
    }

}
