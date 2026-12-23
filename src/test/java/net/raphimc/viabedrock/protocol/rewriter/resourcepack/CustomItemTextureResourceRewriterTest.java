/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.rewriter.resourcepack;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonObject;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.resourcepack.BaseGameVersion;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.platform.ViaBedrockConfig.Presentation;
import net.raphimc.viabedrock.platform.ViaBedrockPlatform;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemVersion;
import net.raphimc.viabedrock.protocol.model.ItemEntry;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.*;

final class CustomItemTextureResourceRewriterTest {

    private static final String ICON = "example:icon";
    private static final String ROOT = "assets/viabedrock/models/item_textures/example/icon/";

    @Test
    void unreadableOverridesHideLowerSpritesWithoutBreakingOtherVariants() {
        final var lower = pack("textures/truncated", "textures/invalid", "textures/intact");
        image(lower, "textures/truncated.png", 0xFF123456);
        image(lower, "textures/invalid.png", 0xFF123456);
        image(lower, "textures/intact.png", 0xFFABCDEF);
        final var upper = pack("textures/truncated", "textures/invalid", "textures/intact");
        upper.content().put("textures/truncated.png", new byte[]{(byte) 0x89, 80, 78, 71, 13, 10, 26, 10, 0});
        upper.content().put("textures/invalid.png", new byte[]{1, 2, 3});
        final var storage = new ResourcePackStorage(List.of(upper, lower));
        final var converted = convert(storage);

        assertPixel(converted, "2", 0xFFABCDEF);
        for (final String index : List.of("0", "1")) {
            final var textures = converted.getJson(ROOT + index + ".json").getAsJsonObject("textures");
            final String sprite = textures.get("layer0").getAsString();
            assertFalse(converted.contains("assets/viabedrock/textures/" + sprite.substring("viabedrock:".length()) + ".png"));
        }
    }

    @Test
    void retainsSparseVariantIndicesAndReportsUnresolvedDependencies() {
        final var pack = pack("textures/missing", "textures/present", "textures/missing", "textures/other");
        image(pack, "textures/present.png", 0xFF123456);
        image(pack, "textures/other.png", 0xFFABCDEF);
        final var storage = new ResourcePackStorage(List.of(pack));
        final var converted = convert(storage);
        assertNull(converted.getJson(ROOT + "0.json"));
        assertNull(converted.getJson(ROOT + "2.json"));
        final var model = converted.getJson("assets/viabedrock/items/item_textures/example/icon.json").getAsJsonObject("model");
        final var cases = model.getAsJsonArray("cases");
        assertEquals(2, cases.size());
        assertEquals(Set.of("1", "3"), StreamSupport.stream(cases.spliterator(), false)
                .map(value -> value.getAsJsonObject().get("when").getAsString()).collect(Collectors.toSet()));
        for (final String index : List.of("0", "2")) {
            assertNotNull(ItemModelResourceRewriter.unresolvedModelAssets(storage, "item_textures", ICON, index));
            assertThrows(IllegalStateException.class, () -> ItemModelResourceRewriter.requireModelAssets(storage, "item_textures", ICON, index));
        }
        assertNull(ItemModelResourceRewriter.unresolvedModelAssets(storage, "item_textures", ICON, "1"));
        assertPixel(converted, "1", 0xFF123456);
        assertPixel(converted, "3", 0xFFABCDEF);
    }

    @Test
    void reportsAnActivelySelectedMissingIconAndClearsItAfterResolution() {
        final var pack = pack("textures/recovered");
        final var storage = new ResourcePackStorage(List.of(pack));
        final var absent = convert(storage);
        assertTrue(absent.files(ROOT, ".json").isEmpty());
        assertFalse(absent.getJson("assets/viabedrock/items/item_textures/example/icon.json")
                .getAsJsonObject("model").has("cases"));
        final var logger = Mockito.mock(Logger.class);
        final var platform = Mockito.mock(ViaBedrockPlatform.class);
        Mockito.when(platform.getLogger()).thenReturn(logger);
        try (var via = Mockito.mockStatic(ViaBedrock.class)) {
            via.when(ViaBedrock::getPlatform).thenReturn(platform);
            assertNotNull(CustomItemTextureResourceRewriter.getItemModel(storage, ICON));
            Mockito.verify(logger).warning(ArgumentMatchers.anyString());
            Mockito.clearInvocations(logger);
            image(pack, "textures/recovered.png", 0xFFAB12EF);
            final var resolved = convert(storage);
            assertPixel(resolved, "0", 0xFFAB12EF);
            assertNull(ItemModelResourceRewriter.unresolvedModelAssets(storage, "item_textures", ICON, "0"));
            assertNotNull(CustomItemTextureResourceRewriter.getItemModel(storage, ICON));
            Mockito.verifyNoInteractions(logger);
        }
    }

    @Test
    void networkToolsUseHandheldTransformsWithoutChangingOtherItemsWithTheSameIcon() {
        final var pack = pack("textures/tool");
        image(pack, "textures/tool.png", 0xFF123456);
        final var storage = new ResourcePackStorage(List.of(pack), List.of(), BaseGameVersion.CURRENT, Presentation.BEDROCK);
        final var converted = convert(storage);
        final var properties = new CompoundTag();
        properties.putBoolean("hand_equipped", true);
        final var components = new CompoundTag();
        components.put("item_properties", properties);
        final var tag = new CompoundTag();
        tag.put("components", components);
        final var entry = new ItemEntry("example:tool", 1, true, ItemVersion.DataDriven, tag);
        final var tool = CustomItemTextureResourceRewriter.getItemModel(storage, ICON, entry.clientItem().handEquipped());
        assertNotEquals(CustomItemTextureResourceRewriter.getItemModel(storage, ICON), tool);
        final var flat = converted.getJson(ROOT + "0.json");
        final var held = converted.getJson("assets/viabedrock/models/tool_textures/example/icon/0.json");
        assertEquals("minecraft:item/generated", flat.get("parent").getAsString());
        assertEquals("minecraft:item/handheld", held.get("parent").getAsString());
        assertEquals(flat.get("textures"), held.get("textures"));
    }

    private static void assertPixel(final Content converted, final String index, final int expected) {
        final var textures = converted.getJson(ROOT + index + ".json").getAsJsonObject("textures");
        final String sprite = textures.get("layer0").getAsString();
        assertEquals("#layer0", textures.get("particle").getAsString());
        assertEquals(expected, converted.getImage("assets/viabedrock/textures/" + sprite.substring("viabedrock:".length()) + ".png").getImage().getRGB(0, 0));
    }

    private static ResourcePack pack(final String... paths) {
        final var content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":3,\"header\":{\"uuid\":\"" + UUID.randomUUID() + "\",\"version\":\"1.0.0\",\"name\":\"test\"}}");
        final var textures = new JsonArray();
        for (final var path : paths) {
            textures.add(path);
        }
        final var icon = new JsonObject();
        icon.add("textures", textures);
        final var data = new JsonObject();
        data.add(ICON, icon);
        final var atlas = new JsonObject();
        atlas.add("texture_data", data);
        content.putJson("textures/item_texture.json", atlas);
        return new ResourcePack(content);
    }

    private static void image(final ResourcePack pack, final String path, final int pixel) {
        final var image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, pixel);
        pack.content().putPngImage(path, image);
    }

    private static Content convert(final ResourcePackStorage storage) {
        final var result = new InMemoryContent();
        new CustomItemTextureResourceRewriter().submitTasks(storage, task -> result.putAll(task.get()));
        return result;
    }

}
