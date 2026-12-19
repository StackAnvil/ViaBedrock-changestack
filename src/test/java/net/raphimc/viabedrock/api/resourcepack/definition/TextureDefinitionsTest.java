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
package net.raphimc.viabedrock.api.resourcepack.definition;

import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TextureDefinitionsTest {

    @Test
    void keepsObjectAndArrayItemTexturePathsInNativeOrderAndHonorsOverrides() {
        final ResourcePack lower = pack("{\"icon\":{\"textures\":\"old\"},\"unsupported\":{\"textures\":\"old\"}}");
        final ResourcePack higher = pack("{\"icon\":{\"textures\":[{\"path\":\"custom/icon\"},\"custom/other\"]},\"single\":{\"textures\":{\"path\":\"custom/single\"}},\"unsupported\":{\"textures\":{}}}");
        final var storage = mock(ResourcePackStorage.class);
        when(storage.getPackStackBottomToTop()).thenReturn(List.of(lower, higher));
        final var textures = new TextureDefinitions(storage).itemTextures();
        assertEquals(List.of("custom/icon", "custom/other"), textures.get("icon").stream()
                .map(TextureDefinitions.ItemTextureDefinition::texturePath).toList());
        assertEquals("custom/single", textures.get("single").getFirst().texturePath());
        assertTrue(textures.get("unsupported").isEmpty());
    }

    private static ResourcePack pack(final String textureData) {
        final var content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"uuid\":\"" + UUID.randomUUID()
                + "\",\"version\":[1,0,0],\"name\":\"test\"}}");
        final JsonObject atlas = new JsonObject();
        atlas.addProperty("texture_name", "atlas.items");
        atlas.add("texture_data", JsonParser.parseString(textureData));
        content.putJson("textures/item_texture.json", atlas);
        return new ResourcePack(content);
    }

}
