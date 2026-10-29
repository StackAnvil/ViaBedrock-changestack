/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack.definition;

import com.viaversion.viaversion.libs.gson.JsonObject;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BiomeDefinitionsTest {

    @Test
    void qualifiedLayersReplaceLegacyMetadataAndResolveThroughEitherSpelling() {
        final var lower = pack("the_end", "test:old", 0x112233, 0x445566);
        final var higher = pack("minecraft:the_end", "test:current", 0xAABBCC, 0xDDEEFF);
        final var definitions = definitions(lower, higher);
        final var selected = definitions.get("the_end");
        assertSame(selected, definitions.get("minecraft:the_end"));
        assertEquals(0xAABBCC, selected.skyColor());
        assertEquals(0xDDEEFF, selected.waterSurfaceColor());
        assertEquals("test:current", selected.fog());
    }

    @Test
    void legacyServerOverridesRetainPriorityWithoutCollapsingOtherNamespaces() {
        final var lower = pack("minecraft:the_end", "test:current", 0x112233, 0x445566);
        final var higher = pack("the_end", "test:server", 0xAABBCC, 0xDDEEFF);
        final var custom = pack("test:the_end", "test:custom", 0x000000, 0xFFFFFF);
        final var definitions = definitions(lower, higher, custom);
        assertSame(definitions.get("the_end"), definitions.get("minecraft:the_end"));
        assertEquals("test:server", definitions.get("minecraft:the_end").fog());
        assertEquals("test:custom", definitions.get("test:the_end").fog());
        assertNotSame(definitions.get("the_end"), definitions.get("test:the_end"));
    }

    private static BiomeDefinitions definitions(final ResourcePack... layers) {
        final var storage = mock(ResourcePackStorage.class);
        when(storage.getPackStackBottomToTop()).thenReturn(List.of(layers));
        return new BiomeDefinitions(storage);
    }

    private static ResourcePack pack(final String identifier, final String fog, final int sky, final int water) {
        final var content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"uuid\":\"" + UUID.randomUUID()
                + "\",\"version\":[1,0,0],\"name\":\"test\"}}");
        final JsonObject document = new JsonObject();
        document.addProperty("format_version", "1.21.120");
        final JsonObject biome = new JsonObject();
        final JsonObject description = new JsonObject();
        final JsonObject components = new JsonObject();
        description.addProperty("identifier", identifier);
        biome.add("description", description);
        final JsonObject fogAppearance = new JsonObject();
        final JsonObject skyColor = new JsonObject();
        final JsonObject waterAppearance = new JsonObject();
        fogAppearance.addProperty("fog_identifier", fog);
        skyColor.addProperty("sky_color", "#%06X".formatted(sky));
        waterAppearance.addProperty("surface_color", "#%06X".formatted(water));
        components.add("minecraft:fog_appearance", fogAppearance);
        components.add("minecraft:sky_color", skyColor);
        components.add("minecraft:water_appearance", waterAppearance);
        biome.add("components", components);
        document.add("minecraft:client_biome", biome);
        content.putJson("biomes/the_end.client_biome.json", document);
        return new ResourcePack(content);
    }

}
