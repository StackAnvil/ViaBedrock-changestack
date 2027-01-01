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
package net.raphimc.viabedrock.api.resourcepack;

import com.viaversion.viaversion.api.minecraft.item.data.ItemModel;
import com.viaversion.viaversion.util.Key;
import net.pistonmaster.cubeconverter.resource.PackResources;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.api.resourcepack.content.ZipContent;
import net.raphimc.viabedrock.protocol.rewriter.resourcepack.CustomAttachableResourceRewriter;
import net.raphimc.viabedrock.protocol.rewriter.resourcepack.CustomEntityResourceRewriter;
import net.raphimc.viabedrock.protocol.rewriter.resourcepack.CustomItemTextureResourceRewriter;
import net.raphimc.viabedrock.protocol.rewriter.resourcepack.GlyphSheetResourceRewriter;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class WrappedResourcePackTest {

    @Test
    void unknownIconsStayBlankWhileBrokenImagesUseTheCheckerboardAndKeepValidVariants() {
        final InMemoryContent source = new InMemoryContent();
        source.putString("manifest.json", manifest(UUID.randomUUID()));
        source.putString("textures/item_texture.json", """
                {"texture_data":{"hat":{"textures":["textures/absent","textures/broken","textures/valid"]}}}
                """);
        source.put("textures/broken.png", new byte[]{(byte) 137, 80, 78, 71, 13, 10, 26, 10, 0});
        source.putPngImage("textures/valid.png", new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB));
        final ResourcePackStorage storage = new ResourcePackStorage(List.of(new ResourcePack(source)));
        final InMemoryContent result = new InMemoryContent();
        new CustomItemTextureResourceRewriter().submitTasks(storage, task -> result.putAll(task.get()));

        assertEquals(new ItemModel(Key.of("viabedrock", "empty_icon")), CustomItemTextureResourceRewriter.getItemModel(storage, "unknown", 0, false));
        assertEquals("minecraft:empty", result.getJson("assets/viabedrock/items/empty_icon.json").getAsJsonObject("model").get("type").getAsString());
        final ItemModel missing = new ItemModel(Key.of("viabedrock", "missing_icon"));
        assertEquals(missing, CustomItemTextureResourceRewriter.getItemModel(storage, "hat", 0, false));
        assertEquals(missing, CustomItemTextureResourceRewriter.getItemModel(storage, "hat", 1, false));
        final BufferedImage checker = result.getImage("assets/viabedrock/textures/item/missing_icon.png").getImage();
        assertEquals(0xFFFF00FF, checker.getRGB(0, 0));
        assertEquals(0xFF000000, checker.getRGB(8, 0));
        assertEquals(new ItemModel(Key.of("viabedrock", "item_textures/hat")), CustomItemTextureResourceRewriter.getItemModel(storage, "hat", 2, false));
        assertTrue(result.contains("assets/viabedrock/models/item_textures/hat/2.json"));
    }

    @Test
    void skipsUnreadableUnicodePagesAndKeepsValidGlyphs() {
        final InMemoryContent source = new InMemoryContent();
        source.putString("manifest.json", manifest(UUID.randomUUID()));
        source.put("font/glyph_ab.png", new byte[]{1, 2});
        source.put("font/glyph_FF.png", new byte[]{(byte) 137, 80, 78, 71, 13, 10, 26, 10, 0});
        source.putPngImage("font/glyph_E1.png", new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB));
        final ResourcePackStorage storage = new ResourcePackStorage(List.of(new ResourcePack(source)));
        final InMemoryContent result = new InMemoryContent();
        new GlyphSheetResourceRewriter().submitTasks(storage, task -> result.putAll(task.get()));

        assertTrue(result.contains("assets/viabedrock/textures/font/glyph_e1.png"));
        assertFalse(result.contains("assets/viabedrock/textures/font/glyph_ab.png"));
        assertFalse(result.contains("assets/viabedrock/textures/font/glyph_ff.png"));
    }

    @Test
    void invalidNormalMapKeepsTheMaterialColor() {
        final InMemoryContent source = new InMemoryContent();
        source.putString("manifest.json", manifest(UUID.randomUUID()));
        source.putString("textures/tool.texture_set.json", """
                {"format_version":"1.21.30","minecraft:texture_set":{"color":[255,0,0,255],"normal":"normal"}}
                """);
        final BufferedImage tool = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        tool.setRGB(0, 0, 0xFF112233);
        source.putPngImage("textures/tool.png", tool);
        source.putPngImage("textures/normal.png", new BufferedImage(1, 1, BufferedImage.TYPE_BYTE_GRAY));
        final ResourcePackStorage storage = new ResourcePackStorage(List.of(new ResourcePack(source)));
        assertEquals(0xFFFF0000, storage.texture("textures/tool").getImage().getRGB(0, 0));
    }

    @Test
    void incompleteDefaultModelsKeepTheIconFallbackAndValidVariants() {
        final InMemoryContent source = actorPack();
        assertIconFallback(source);
        source.put("textures/default.png", new byte[]{(byte) 137, 80, 78, 71, 13, 10, 26, 10, 0});
        assertIconFallback(source);
        source.put("textures/default.png", source.get("textures/present.png"));
        source.putString("models/entity/default.json", geometry("geometry.default", "[]"));
        assertIconFallback(source);
        source.putString("models/entity/default.json", geometry("geometry.default", """
                [{"origin":[3e38,0,0],"size":[3e38,1,1],"uv":[0,0]}]
                """));
        assertIconFallback(source);
    }

    private static void assertIconFallback(final InMemoryContent source) {
        final ResourcePackStorage storage = new ResourcePackStorage(List.of(new ResourcePack(source)));
        final InMemoryContent result = new InMemoryContent();
        new CustomAttachableResourceRewriter().submitTasks(storage, task -> result.putAll(task.get()));

        assertTrue(storage.getConverterData().containsKey("ca_example:tool_active"));
        assertFalse(storage.getConverterData().containsKey("ca_example:tool_default"));
        assertTrue(result.contains("assets/viabedrock/models/attachables/example/tool/active.json"));
        assertFalse(result.contains("assets/viabedrock/models/attachables/example/tool/default.json"));
    }

    @Test
    void missingEntityTextureSkipsOnlyTheAffectedBindings() {
        final InMemoryContent source = actorPack();
        final ResourcePackStorage storage = new ResourcePackStorage(List.of(new ResourcePack(source)));
        final InMemoryContent result = new InMemoryContent();
        new CustomEntityResourceRewriter().submitTasks(storage, task -> result.putAll(task.get()));

        assertTrue(storage.getConverterData().containsKey("ce_example:tool_default_active_scale"));
        assertFalse(storage.getConverterData().containsKey("ce_example:tool_default_default_scale"));
        assertFalse(result.contains("assets/viabedrock/models/entities/example/tool/default_default.json"));
    }

    @Test
    void corruptTgaShadowsSiblingAndLowerTextures() {
        final InMemoryContent source = actorPack();
        source.put("textures/default.tga", new byte[]{0, 1, 2});
        source.put("textures/default.png", source.get("textures/present.png"));
        assertIconFallback(source);
        final InMemoryContent lower = actorPack();
        lower.put("textures/default.png", lower.get("textures/present.png"));
        final ResourcePackStorage storage = new ResourcePackStorage(List.of(new ResourcePack(source), new ResourcePack(lower)));
        assertNull(storage.texture("textures/default"));
    }

    private static InMemoryContent actorPack() {
        final InMemoryContent source = new InMemoryContent();
        source.putString("manifest.json", manifest(UUID.randomUUID()));
        final String actor = """
                {"format_version":"1.10.0","minecraft:attachable":{"description":{
                  "identifier":"example:tool",
                  "textures":{"default":"textures/default","active":"textures/present"},
                  "geometry":{"default":"geometry.default","active":"geometry.active"}
                }}}
                """;
        source.putString("attachables/tool.json", actor);
        source.putString("entity/tool.json", actor.replace("minecraft:attachable", "minecraft:client_entity"));
        final String cubes = """
                [{"origin":[0,0,0],"size":[1,1,1],"uv":[0,0]}]
                """;
        source.putString("models/entity/default.json", geometry("geometry.default", cubes));
        source.putString("models/entity/active.json", geometry("geometry.active", cubes));
        final BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, 0xFF123456);
        source.putPngImage("textures/present.png", image);
        return source;
    }

    private static String geometry(final String name, final String cubes) {
        return """
                {"format_version":"1.12.0","minecraft:geometry":[{
                  "description":{"identifier":"%s","texture_width":16,"texture_height":16},
                  "bones":[{"name":"root","pivot":[0,0,0],"cubes":%s}]
                }]}
                """.formatted(name, cubes);
    }

    @Test
    void textureSetColorsUseTheDefiningPackAndPreserveAlpha() {
        final InMemoryContent base = new InMemoryContent();
        final InMemoryContent overlay = new InMemoryContent();
        base.putString("textures/item.texture_set.json", """
                {"format_version":"1.21.30","minecraft:texture_set":{"color":"local"}}
                """);
        base.putString("textures/solid.texture_set.json", """
                {"format_version":"1.21.30","minecraft:texture_set":{"color":[17,34,51,128]}}
                """);
        final BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, 0xFF123456);
        base.putPngImage("textures/local.png", image);
        image.setRGB(0, 0, 0xFFFFFFFF);
        overlay.putPngImage("textures/local.png", image);
        final PackResources resources = new PackResources(List.of(new PackResources.Layer("base", base),
                new PackResources.Layer("overlay", overlay)), "1.26.70", error -> fail(error.cause()));
        assertEquals(0xFF123456, Content.textureSetColor(resources, "textures/item").getImage().getRGB(0, 0));
        assertEquals(0x80112233, Content.textureSetColor(resources, "textures/solid").getImage().getRGB(0, 0));
        assertNull(Content.textureSetColor(resources, "textures/local"));
    }

    @Test
    void archiveWithOnePackDirectoryPreservesRelativeAssets() throws Exception {
        final UUID id = UUID.randomUUID();
        final InMemoryContent content = new InMemoryContent();
        content.putString("skull_resource_pack/manifest.json", manifest(id));
        content.put("skull_resource_pack/textures/blocks/skull.png", new byte[]{1, 2, 3});
        content.put("skull_resource_pack/subpacks/high/textures/skull.png", new byte[]{4, 5});
        content.put("outside.txt", new byte[]{9});

        final ZipContent source = new ZipContent(content.toZip());
        final ResourcePack pack = new ResourcePack(source);
        assertEquals(id, pack.id());
        assertArrayEquals(new byte[]{1, 2, 3}, pack.content().get("textures/blocks/skull.png"));
        assertArrayEquals(new byte[]{4, 5}, pack.content().get("subpacks/high/textures/skull.png"));
        assertFalse(pack.content().contains("outside.txt"));
        assertTrue(source.contains("skull_resource_pack/manifest.json"));
    }

    @Test
    void archiveWithMultiplePacksRequiresAnExplicitRootManifest() throws Exception {
        final InMemoryContent content = new InMemoryContent();
        content.putString("first/manifest.json", manifest(UUID.randomUUID()));
        content.putString("second/manifest.json", manifest(UUID.randomUUID()));
        assertThrows(RuntimeException.class, () -> new ResourcePack(new ZipContent(content.toZip())));

        final UUID root = UUID.randomUUID();
        content.putString("manifest.json", manifest(root));
        assertEquals(root, new ResourcePack(new ZipContent(content.toZip())).id());
    }

    @Test
    void commentsAfterTheManifestAndResourcesLeaveSourceFilesIntact() {
        final UUID id = UUID.randomUUID();
        final InMemoryContent source = new InMemoryContent();
        final String manifest = manifest(id) + "// comment";
        source.putString("manifest.json", manifest);
        source.putString("blocks.json", "{\"name\":\"a//b\"} /* end */");
        final ResourcePack pack = new ResourcePack(source);
        assertEquals(id, pack.id());
        assertEquals(manifest, pack.content().getString("manifest.json"));
        assertEquals("a//b", pack.content().getJson("blocks.json").get("name").getAsString());
        source.putString("manifest.json", manifest + "\n{}");
        assertThrows(RuntimeException.class, () -> new ResourcePack(source));
    }

    @Test
    void singleZipCanContainWrappedLegacyManifest() throws Exception {
        final UUID id = UUID.randomUUID();
        final InMemoryContent inner = new InMemoryContent();
        inner.putString("download/pack/pack_manifest.json", manifest(id) + " /* end */");
        final InMemoryContent outer = new InMemoryContent();
        outer.put("pack.zip", inner.toZip());
        assertEquals(id, new ResourcePack(outer).id());
    }

    private static String manifest(final UUID id) {
        return """
                {"format_version":2,"header":{"uuid":"%s","name":"wrapped","version":[1,0,0]}}
                """.formatted(id);
    }

}
