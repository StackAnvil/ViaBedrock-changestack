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
package net.raphimc.viabedrock.api.resourcepack.definition;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.ResourcePackFixtures;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.pistonmaster.cubeconverter.resource.ClientItem;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemVersion;
import net.raphimc.viabedrock.protocol.model.ItemEntry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ItemDefinitionsTest {

    @Test
    void readsPinnedSpearAndLegacyIconShapes() {
        assertEquals("stone_spear", ClientItem.icons(JsonParser.parseString(
                "{\"textures\":{\"default\":\"stone_spear\"}}")).get("default"));
        assertEquals("stone_spear", ClientItem.icons(JsonParser.parseString("\"stone_spear\"")).get("default"));
        assertEquals("stone_spear", ClientItem.icons(JsonParser.parseString("{\"texture\":\"stone_spear\"}")).get("default"));
        assertNull(ClientItem.icons(JsonParser.parseString("{}")).get("default"));
        assertEquals("item.stone_spear.name", ClientItem.stringValue(JsonParser.parseString(
                "{\"value\":\"item.stone_spear.name\"}")));
    }

    @Test
    void keepsNamespacedIconsFromDirectAndLegacyRegistryComponents() {
        final CompoundTag data = new CompoundTag();
        final CompoundTag components = new CompoundTag();
        data.put("components", components);
        components.putString("minecraft:icon", "ztp:iron_hammer");
        assertEquals("ztp:iron_hammer", new ItemEntry("ztp:iron_hammer", 1, true, ItemVersion.DataDriven, data).clientItem().icon());

        final CompoundTag properties = new CompoundTag();
        final CompoundTag icon = new CompoundTag();
        icon.putString("texture", "ztp:diamond_hammer");
        properties.put("minecraft:icon", icon);
        components.put("item_properties", properties);
        assertEquals("ztp:diamond_hammer", new ItemEntry("ztp:diamond_hammer", 1, true, ItemVersion.DataDriven, data).clientItem().icon());
    }

    @Test
    void readsGeyserNetworkIcon() {
        final CompoundTag properties = new CompoundTag();
        final CompoundTag textures = new CompoundTag();
        textures.putString("default", "minecart_furnace");
        textures.putString("active", "minecart_lit");
        final CompoundTag icon = new CompoundTag();
        icon.put("textures", textures);
        properties.put("minecraft:icon", icon);
        final CompoundTag components = new CompoundTag();
        components.put("item_properties", properties);
        final CompoundTag data = new CompoundTag();
        data.put("components", components);
        final var item = new ItemEntry("geysermc:furnace_minecart", 1, true, ItemVersion.DataDriven, data).clientItem();
        assertEquals("minecart_furnace", item.icon());
        assertEquals("minecart_lit", item.icons().get("active"));
    }

    @Test
    void upperPackDisplayNameOverridesLowerPackEvenWhenEmpty() {
        final String identifier = "custom:probe";
        for (final boolean objectForm : List.of(false, true)) {
            for (final String value : List.of("", " ", identifier)) {
                final ResourcePack lower = itemPack(identifier, identifier, false);
                final ResourcePack upper = itemPack(identifier, value, objectForm);
                final var packs = ResourcePackFixtures.storage(List.of(lower, upper));
                final var definition = packs.resources().items().get(identifier);
                assertEquals(value, definition.displayName());
            }
        }
    }

    private static ResourcePack itemPack(final String identifier, final String name, final boolean objectForm) {
        final var content = new InMemoryContent();
        final JsonObject description = new JsonObject();
        description.addProperty("identifier", identifier);
        final JsonObject components = new JsonObject();
        if (objectForm) {
            final JsonObject value = new JsonObject();
            value.addProperty("value", name);
            components.add("minecraft:display_name", value);
        } else {
            components.addProperty("minecraft:display_name", name);
        }
        final JsonObject item = new JsonObject();
        item.add("description", description);
        item.add("components", components);
        final JsonObject file = new JsonObject();
        file.add("minecraft:item", item);
        content.putJson("items/probe.json", file);
        final ResourcePack pack = mock(ResourcePack.class);
        when(pack.content()).thenReturn(content);
        return pack;
    }

}
