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

import com.google.gson.JsonParser;
import io.netty.buffer.Unpooled;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;
import net.raphimc.viabedrock.protocol.model.SkinData;
import net.raphimc.viabedrock.protocol.types.model.SkinType;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BedrockClassicSkinPackTest {

    @TempDir
    Path directory;

    @Test
    void preservesClassicAliasesAndExplicitFlagsAcrossSelectionAndTransport() throws IOException {
        final Path archive = this.directory.resolve("animated.mcpack");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            put(zip, "manifest.json", "{\"modules\":[{\"type\":\"skin_pack\"}]}");
            put(zip, "skins.json", """
                {"skins":[{"geometry":"geometry.humanoid.customSlim","texture":"skin.png",
                  "animations":{"move.arms":"animation.player.move.arms.zombie","look_at_target":""},
                  "hide_armor":true,"enable_attachables":false,"held_item_ignores_lighting":true}]}
                """);
            put(zip, "skin.png", image(64, 64));
        }
        final var pack = BedrockClassicSkinPack.read(archive);
        final var skin = pack.skins().getFirst();
        final var store = new BedrockAppearanceStore(this.directory.resolve("appearances"),
            _ -> new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB));
        store.importSkinImage("123", pack.image(skin), skin.slim(), skin.model(), skin.options());
        assertEquals(skin.options(), store.load("123").classicOptions());
        store.select("123", BedrockAppearanceStore.Selection.STEVE);
        assertEquals(BedrockClassicOptions.EMPTY, store.load("123").classicOptions());
        store.select("123", BedrockAppearanceStore.Selection.CUSTOM);
        store.setSlim("123", false);
        final var wire = store.load("123").skinData("");
        final var buffer = Unpooled.buffer();
        final SkinData decoded;
        try {
            final var type = new SkinType();
            type.write(buffer, wire);
            decoded = type.read(buffer);
        } finally {
            buffer.release();
        }
        final var patch = JsonParser.parseString(decoded.skinResourcePatch()).getAsJsonObject();
        assertEquals(skin.options(), BedrockClassicOptions.read(patch));
        assertEquals("geometry.humanoid.custom", patch.getAsJsonObject("geometry").get("default").getAsString());
        Assertions.assertTrue(decoded.animationData().isEmpty());
        Assertions.assertFalse(decoded.persona());
        store.importSkinImage("123", new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB), true);
        assertEquals(BedrockClassicOptions.EMPTY, store.load("123").classicOptions());
    }

    @Test
    void importsLegacyGeometryAliasesThroughPersistenceAndSkinClaims() throws IOException {
        final Path archive = this.directory.resolve("legacy-animation.mcpack");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            put(zip, "manifest.json", "{\"modules\":[{\"type\":\"skin_pack\"}]}");
            put(zip, "skins.json", """
                {"skins":[{"geometry":"geometry.legacy","texture":"skin.png",
                  "animations":{"move.arms":"animation.example.arms","look_at_target":""},
                  "hide_armor":false}]}
                """);
            put(zip, "geometry.json", """
                {"format_version":"1.8.0","geometry.legacy":{
                  "texturewidth":64,"textureheight":64,"animationArmsOutFront":true,
                  "animationSingleArmAnimation":true,"bones":[{"name":"body",
                    "cubes":[{"origin":[-4,12,-2],"size":[8,12,4],"uv":[16,16]}]}]}}
                """);
            put(zip, "skin.png", image(64, 64));
        }
        final var pack = BedrockClassicSkinPack.read(archive);
        final var skin = pack.skins().getFirst();
        final var store = new BedrockAppearanceStore(this.directory.resolve("legacy-appearances"),
            _ -> new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB));
        store.importSkinImage("123", pack.image(skin), skin.slim(), skin.model(), skin.options());
        final var restored = store.load("123");
        assertEquals("animation.player.move.arms.single", restored.classicOptions().animations().get("move.arms"));
        assertEquals("animation.player.riding.arms.zombie", restored.classicOptions().animations().get("riding.arms"));
        assertEquals("", restored.classicOptions().animations().get("look_at_target"));
        final var patch = JsonParser.parseString(restored.skinData("").skinResourcePatch()).getAsJsonObject();
        assertEquals(restored.classicOptions(), BedrockClassicOptions.read(patch));
        assertEquals(skin.model(), restored.classicModel());
    }

    @Test
    void preservesModernAndLibraryGeometryAliasesAcrossImportStoreAndTransport() throws IOException {
        final String geometry = """
            {"format_version":"1.12.0","minecraft:geometry":[{
              "description":{"identifier":"geometry.modern","texture_width":64,"texture_height":64},
              "animationArmsDown":true,"animationArmsOutFront":true,
              "animationSingleArmAnimation":true,"bones":[{"name":"body",
                "cubes":[{"origin":[-4,12,-2],"size":[8,12,4],"uv":[16,16]}]}]},
              {"description":{"identifier":"geometry.unused","texture_width":64,"texture_height":64},
               "animationUpsideDown":true,"bones":[]}]}
            """;
        final var expected = new BedrockClassicOptions(Map.of(
            "move.arms", "animation.player.move.arms.single",
            "riding.arms", "animation.player.riding.arms.zombie",
            "holding", "animation.player.holding.zombie",
            "look_at_target", ""), Map.of("hide_armor", false));
        for (final boolean fromLibrary : new boolean[]{false, true}) {
            final Path archive = this.directory.resolve(fromLibrary ? "library.mcpack" : "modern.mcpack");
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(archive))) {
                put(zip, "manifest.json", "{\"modules\":[{\"type\":\"skin_pack\"}]}");
                put(zip, "skins.json", """
                    {"skins":[{"geometry":"geometry.modern","texture":"skin.png",
                      "animations":{"move.arms":"animation.example.arms","look_at_target":""},
                      "hide_armor":false}]}
                    """);
                if (!fromLibrary) {
                    put(zip, "geometry.json", geometry);
                }
                put(zip, "skin.png", image(64, 64));
            }
            final var pack = BedrockClassicSkinPack.read(archive, _ -> fromLibrary
                ? JsonParser.parseString(geometry).getAsJsonObject() : null);
            final var skin = pack.skins().getFirst();
            assertEquals(expected, skin.options());
            final var store = new BedrockAppearanceStore(this.directory.resolve(fromLibrary ? "library-store" : "modern-store"),
                _ -> new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB));
            store.importSkinImage("123", pack.image(skin), skin.slim(), skin.model(), skin.options());
            final var restored = store.load("123");
            assertEquals(expected, restored.classicOptions());
            final var patch = JsonParser.parseString(restored.skinData("").skinResourcePatch()).getAsJsonObject();
            assertEquals(expected, BedrockClassicOptions.read(patch));
            assertEquals(skin.model(), restored.classicModel());
        }
    }

    @Test
    void translatesThePackNameWhenTheLanguageFileStartsWithTheByteOrderMark() throws IOException {
        final Path archive = this.directory.resolve("bom.mcpack");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            put(zip, "manifest.json", "{\"modules\":[{\"type\":\"skin_pack\"}]}");
            put(zip, "skins.json", "{\"localization_name\":\"Archer_s_Strike\",\"skins\":["
                + "{\"localization_name\":\"one\",\"geometry\":\"geometry.humanoid.custom\",\"texture\":\"one.png\"}]}");
            put(zip, "texts/en_US.lang", "" + (char) 0xFEFF + "skinpack.Archer_s_Strike=Archer's Strike\r\n\r\nskin.Archer_s_Strike.one=Archer\r\n");
            put(zip, "one.png", image(64, 64));
        }

        final BedrockClassicSkinPack pack = BedrockClassicSkinPack.read(archive);
        assertEquals("Archer's Strike", pack.name());
        assertEquals("Archer", pack.skins().getFirst().name());
    }

    @Test
    void readsSkinModelsNamesAndTexturesFromPack() throws IOException {
        final Path archive = this.directory.resolve("skins.mcpack");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            put(zip, "manifest.json", "{"
                + "\"modules\":[{\"type\":\"skin_pack\"}]}");
            put(zip, "skins.json", "{"
                + "\"localization_name\":\"example\",\"skins\":["
                + "{\"localization_name\":\"one\",\"geometry\":\"geometry.humanoid.customSlim\",\"texture\":\"one.png\"},"
                + "{\"localization_name\":\"two\",\"geometry\":\"geometry.humanoid.custom\",\"texture\":\"two.png\"}]}");
            put(zip, "texts/en_US.lang", "skinpack.example=Example pack\nskin.example.one=First skin\n");
            put(zip, "one.png", image(64, 64));
            put(zip, "two.png", image(128, 128));
        }

        final BedrockClassicSkinPack pack = BedrockClassicSkinPack.read(archive);
        assertEquals("Example pack", pack.name());
        assertEquals(2, pack.skins().size());
        assertEquals("First skin", pack.skins().get(0).name());
        assertTrue(pack.skins().get(0).slim());
        assertEquals(128, pack.image(pack.skins().get(1)).getWidth());
    }

    @Test
    void resolvesNestedTexturesRelativeToWrappedPackRoot() throws IOException {
        final Path archive = this.directory.resolve("wrapped.mcpack");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            put(zip, "Example/manifest.json", "{\"modules\":[{\"type\":\"skin_pack\"}]}");
            put(zip, "Example/skins.json", "{\"skins\":[{\"geometry\":\"geometry.humanoid.custom\",\"texture\":\"textures/skin.png\"}]}");
            put(zip, "Example/textures/skin.png", image(128, 128));
        }
        final BedrockClassicSkinPack pack = BedrockClassicSkinPack.read(archive);
        assertEquals(128, pack.image(pack.skins().getFirst()).getHeight());
    }

    @Test
    void rejectsAmbiguousPackRoots() throws IOException {
        final Path archive = this.directory.resolve("ambiguous.mcpack");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            for (final String root : new String[]{"one/", "two/"}) {
                put(zip, root + "manifest.json", "{\"modules\":[{\"type\":\"skin_pack\"}]}");
                put(zip, root + "skins.json", "{}");
            }
        }
        assertThrows(IOException.class, () -> BedrockClassicSkinPack.read(archive));
    }

    @Test
    void rejectsTexturesOutsideThePackRoot() throws IOException {
        final Path archive = this.directory.resolve("invalid.mcpack");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            put(zip, "manifest.json", "{\"modules\":[{\"type\":\"skin_pack\"}]}");
            put(zip, "skins.json", "{"
                + "\"skins\":[{\"geometry\":\"geometry.humanoid.custom\",\"texture\":\"../skin.png\"}]}");
            put(zip, "../skin.png", image(64, 64));
        }

        assertThrows(IOException.class, () -> BedrockClassicSkinPack.read(archive));
    }

    @Test
    void retainsCustomGeometryAndRectangularTextureThroughStoreAndWire() throws IOException {
        final Path archive = this.directory.resolve("custom.mcpack");
        final String geometry = """
            {"format_version":"1.8.0","geometry.base":{"texturewidth":64,"textureheight":32,
              "bones":[{"name":"body","pivot":[0,12,0],"cubes":[{"origin":[-4,0,-2],"size":[8,24,4],"uv":[0,0]}]}]},
              "geometry.humanoid.custom:geometry.base":{"bones":[{"name":"antenna","parent":"body","pivot":[0,24,0]}]}}
            """;
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            put(zip, "Robot/manifest.json", "{\"modules\":[{\"type\":\"skin_pack\"}]}");
            put(zip, "Robot/skins.json", "{\"skins\":[{\"geometry\":\"geometry.humanoid.custom\",\"texture\":\"robot.png\"}]}");
            put(zip, "Robot/geometry.json", geometry);
            put(zip, "Robot/robot.png", image(64, 32));
        }
        final var pack = BedrockClassicSkinPack.read(archive);
        final var skin = pack.skins().getFirst();
        final var model = skin.model();
        final var texture = pack.image(skin);
        assertEquals(32, texture.getHeight());
        final var store = new BedrockAppearanceStore(this.directory.resolve("appearances"),
            _ -> new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB));
        store.importSkinImage("123", texture, skin.slim(), model, skin.options());
        final var restored = store.load("123");
        assertEquals(model, restored.classicModel());
        assertEquals(32, restored.skin().getHeight());
        final var wire = restored.skinData("unused standard geometry");
        assertEquals(model.geometry(), wire.geometryData());
        assertEquals(model.resourcePatch(), wire.skinResourcePatch());
        assertEquals(2, BedrockGeometryModel.fromJson(wire.geometryData()).getFirst().bones().size());
        Assertions.assertFalse(wire.persona());
        assertThrows(IOException.class, () -> store.setSlim("123", true));
        store.select("123", BedrockAppearanceStore.Selection.STEVE);
        Assertions.assertNull(store.load("123").classicModel());
        store.select("123", BedrockAppearanceStore.Selection.CUSTOM);
        assertEquals(model, store.load("123").classicModel());
        store.importSkinImage("123", new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB), true);
        Assertions.assertNull(store.load("123").classicModel());
    }

    @Test
    void importsAndStoresDetailedMeshSkinsBeyondFormerSizeAndIndexLimits() throws IOException {
        final StringBuilder positions = new StringBuilder();
        final StringBuilder polys = new StringBuilder();
        for (int index = 0; index < 48_000; index += 4) {
            for (int corner = 0; corner < 4; corner++) {
                positions.append(positions.isEmpty() ? "" : ",").append('[').append(index % 16 + corner * 0.125)
                    .append(',').append(index / 4 % 32 + 0.25).append(",-2.0625]");
            }
            polys.append(polys.isEmpty() ? "" : ",").append("[[").append(index).append(",0,0],[").append(index + 1)
                .append(",0,1],[").append(index + 2).append(",0,2],[").append(index + 3).append(",0,3]]");
        }
        final String geometry = "{\"format_version\":\"1.12.0\",\"minecraft:geometry\":[{\"description\":{"
            + "\"identifier\":\"geometry.detailed\",\"texture_width\":256,\"texture_height\":256},\"bones\":[{"
            + "\"name\":\"body\",\"pivot\":[0,24,0],\"poly_mesh\":{\"normalized_uvs\":true,\"positions\":[" + positions
            + "],\"normals\":[[0,0,-1]],\"uvs\":[[0,0],[1,0],[1,1],[0,1]],\"polys\":[" + polys + "]}}]}]}";
        assertTrue(geometry.length() > 1024 * 1024, "fixture must exceed the former size limit");
        assertTrue(positions.length() > 0 && polys.indexOf("[47999,") > 0, "fixture must use indices above 32768");
        final Path archive = this.directory.resolve("detailed.mcpack");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            put(zip, "manifest.json", "{\"modules\":[{\"type\":\"skin_pack\"}]}");
            put(zip, "skins.json", "{\"skins\":[{\"geometry\":\"geometry.detailed\",\"texture\":\"detailed.png\"}]}");
            put(zip, "geometry.json", geometry);
            put(zip, "detailed.png", image(256, 256));
        }
        final var pack = BedrockClassicSkinPack.read(archive);
        final var skin = pack.skins().getFirst();
        final var store = new BedrockAppearanceStore(this.directory.resolve("appearances"),
            _ -> new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB));
        store.importSkinImage("123", pack.image(skin), skin.slim(), skin.model(), skin.options());
        assertEquals(skin.model(), store.load("123").classicModel());
    }

    @Test
    void rejectsCyclesAndMissingGeometryWithoutReplacingTheStoredSkin() throws IOException {
        final String cyclic = """
            {"minecraft:geometry":[{"description":{"identifier":"geometry.cycle","texture_width":64,"texture_height":64},
            "bones":[{"name":"a","parent":"b"},{"name":"b","parent":"a"}]}]}
            """;
        assertThrows(IOException.class, () -> BedrockClassicModel.read(cyclic, "geometry.cycle"));
        assertThrows(IOException.class, () -> BedrockClassicModel.read(cyclic, "geometry.missing"));
        final var store = new BedrockAppearanceStore(this.directory.resolve("appearances"),
            _ -> new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB));
        final var before = store.importSkinImage("123", new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB), false);
        assertThrows(IOException.class, () -> store.importSkinImage("123", new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB),
            false, new BedrockClassicModel(cyclic, "geometry.cycle"), BedrockClassicOptions.EMPTY));
        assertEquals(before.skinId(), store.load("123").skinId());
    }

    private static void put(final ZipOutputStream zip, final String name, final String value) throws IOException {
        put(zip, name, value.getBytes(StandardCharsets.UTF_8));
    }

    private static void put(final ZipOutputStream zip, final String name, final byte[] value) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(value);
        zip.closeEntry();
    }

    private static byte[] image(final int width, final int height) throws IOException {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB), "png", bytes);
        return bytes.toByteArray();
    }

}
