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
package net.raphimc.viabedrock.protocol.rewriter.resourcepack;

import com.viaversion.viaversion.libs.gson.JsonObject;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import net.pistonmaster.cubeconverter.util.element.Direction;
import net.pistonmaster.cubeconverter.util.element.Vec2;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.zip.CRC32;

import static org.junit.jupiter.api.Assertions.*;

class ItemModelResourceRewriterTest {

    @Test
    void rendersAnEmptyDefinitionWhenNoGeometryWasConverted() {
        final Content content = new TestRewriter().convert(Map.of());
        final JsonObject model = content.getJson("assets/viabedrock/items/entities/example/actor.json").getAsJsonObject("model");
        assertEquals("minecraft:empty", model.get("type").getAsString());
        assertFalse(model.has("cases"));
        assertTrue(content.files("assets/viabedrock/models/", ".json").isEmpty());
    }

    @Test
    void preservesEveryModelSelectionAndItsGeometry() {
        final JsonObject firstGeometry = new JsonObject();
        firstGeometry.addProperty("parent", "minecraft:item/generated");
        final JsonObject secondGeometry = new JsonObject();
        secondGeometry.addProperty("parent", "minecraft:block/cube_all");
        final Map<String, JsonObject> geometries = Map.of("adult", firstGeometry, "baby", secondGeometry);
        final Content content = new TestRewriter().convert(geometries);
        final JsonObject model = content.getJson("assets/viabedrock/items/entities/example/actor.json").getAsJsonObject("model");

        assertEquals("minecraft:select", model.get("type").getAsString());
        assertEquals(geometries.size(), model.getAsJsonArray("cases").size());
        for (var entry : model.getAsJsonArray("cases")) {
            final JsonObject selected = entry.getAsJsonObject();
            final String key = selected.get("when").getAsString();
            final String path = selected.getAsJsonObject("model").get("model").getAsString().substring("viabedrock:".length());
            assertEquals(geometries.get(key), content.getJson("assets/viabedrock/models/" + path + ".json"));
        }
    }

    @Test
    void keepsConcurrentVariantBindingsSeparateFromTheSharedGeometry() throws Exception {
        final var geometry = new BedrockGeometryModel(
                "geometry.test", new Vec2(64, 64));
        final var compiled = ItemModelResourceRewriter.CompiledGeometry.compile(geometry);
        final byte[] original = compiled.data().clone();
        final List<Future<JsonObject>> variants = new ArrayList<>();
        try (var executor = Executors.newFixedThreadPool(4)) {
            for (int index = 0; index < 32; index++) {
                final String texture = "viabedrock:variant/" + index;
                variants.add(executor.submit(() -> {
                    final JsonObject model = compiled.withTexture(texture);
                    new TestRewriter().convert(Map.of(texture, model));
                    return model;
                }));
            }
            for (int index = 0; index < variants.size(); index++) {
                final var textures = variants.get(index).get().getAsJsonObject("textures");
                for (var direction : Direction.values()) {
                    assertEquals("viabedrock:variant/" + index, textures.get(direction.name()).getAsString());
                }
                assertTrue(textures.has(textures.get("particle").getAsString().substring(1)));
            }
        }
        assertArrayEquals(original, compiled.data());
    }

    @Test
    void separatesInventoryIconsFromNativeHeldGeometry() {
        final JsonObject icon = new JsonObject();
        icon.addProperty("type", "minecraft:model");
        icon.addProperty("model", "viabedrock:item_textures/spear/0");
        final TestRewriter rewriter = new TestRewriter();
        final var content = rewriter.new ItemModelContent("spear");
        final JsonObject geometry = new JsonObject();
        geometry.addProperty("parent", "minecraft:item/generated");
        content.putModel("default", geometry);
        content.generateItemDefinition(icon);
        final var model = content.getJson("assets/viabedrock/items/entities/spear.json").getAsJsonObject("model");
        assertEquals("minecraft:display_context", model.get("property").getAsString());
        final var inventory = model.getAsJsonArray("cases").get(0).getAsJsonObject();
        assertEquals(icon, inventory.get("model"));
        assertEquals(4, inventory.getAsJsonArray("when").size());
        assertEquals("minecraft:custom_model_data", model.getAsJsonObject("fallback").get("property").getAsString());
        assertEquals("default", model.getAsJsonObject("fallback").getAsJsonArray("cases").get(0)
                .getAsJsonObject().get("when").getAsString());
    }

    @Test
    void reducesOversizedItemModelTexturesByWholeFactor() {
        // InPvP's sign shop entity texture is 4000x1280 and overflowed the Java items atlas.
        final BufferedImage source = new BufferedImage(4000, 1280, BufferedImage.TYPE_INT_ARGB);
        source.setRGB(3996, 1276, 0xFF123456);
        final BufferedImage fitted = ItemModelResourceRewriter.fitAtlas(source);
        assertEquals(1000, fitted.getWidth());
        assertEquals(320, fitted.getHeight());
        assertEquals(0xFF123456, fitted.getRGB(999, 319));
    }

    @Test
    void leavesAnUndecodableTopTextureMissingWithoutFailingOrUsingTheLowerPack() throws Exception {
        final byte[] valid = png();
        // Block type 3 is reserved, so the top pack's pixels cannot be inflated.
        final byte[] broken = withCorruptDeflateBlock(valid.clone());
        final var storage = new ResourcePackStorage(List.of(pack("8f1d6f0e-4b52-4a4e-9a8e-5d1c0e7b3a11", broken),
                pack("1b2c3d4e-5f60-4718-8a9b-0c1d2e3f4a5b", valid)));
        final TestRewriter rewriter = new TestRewriter();
        final var content = rewriter.new ItemModelContent("example:actor");

        assertTrue(rewriter.copyTextures(storage, List.of("textures/actor"), content).isEmpty());
        assertFalse(content.contains("assets/viabedrock/textures/item/entities/actor.png"));
    }

    private static ResourcePack pack(final String uuid, final byte[] texture) {
        final InMemoryContent content = new InMemoryContent();
        content.putString("manifest.json", """
            {"format_version":2,"header":{"uuid":"%s","version":[1,0,0],"name":"Texture fixture"}}
            """.formatted(uuid));
        content.put("textures/actor.png", texture);
        return new ResourcePack(content);
    }

    private static byte[] png() throws Exception {
        final ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB), "png", output);
        return output.toByteArray();
    }

    /** Marks the first deflate block of the IDAT payload with a reserved type and keeps the chunk CRC valid. */
    private static byte[] withCorruptDeflateBlock(final byte[] png) {
        final ByteBuffer buffer = ByteBuffer.wrap(png);
        int offset = 8;
        while (offset + 12 <= png.length) {
            final int length = buffer.getInt(offset);
            if (buffer.getInt(offset + 4) == 0x49444154) {
                png[offset + 10] |= 0x06;
                final CRC32 crc = new CRC32();
                crc.update(png, offset + 4, length + 4);
                buffer.putInt(offset + 8 + length, (int) crc.getValue());
                return png;
            }
            offset += 12 + length;
        }
        throw new IllegalArgumentException("PNG has no IDAT chunk");
    }

    private static final class TestRewriter extends ItemModelResourceRewriter {

        private TestRewriter() {
            super("entities");
        }

        @Override
        public void submitTasks(final ResourcePackStorage storage, final Consumer<Supplier<Content>> submitter) {
        }

        private Content convert(final Map<String, JsonObject> models) {
            final ItemModelContent content = new ItemModelContent("example:actor");
            models.forEach(content::putModel);
            content.generateItemDefinition();
            return content;
        }
    }

}
