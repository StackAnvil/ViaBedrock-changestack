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

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CustomBlockCrossGeometryTest {

    @Test
    void theBuiltInCrossGeometryDrawsTwoDiagonalPlanes() {
        // MellowCraft's flower blocks use minecraft:geometry.cross and fell back to info_update.
        final InMemoryContent content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":3,\"header\":{\"uuid\":\"" + UUID.randomUUID() + "\",\"version\":\"1.0.0\",\"name\":\"test\"}}");
        content.putString("textures/terrain_texture.json", "{\"texture_data\":{\"flower\":{\"textures\":\"textures/blocks/flower\"}}}");
        final BufferedImage pixels = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        pixels.setRGB(8, 8, 0xFFFF0000);
        content.putPngImage("textures/blocks/flower.png", pixels);
        final ResourcePackStorage storage = new ResourcePackStorage(List.of(new ResourcePack(content)));

        final CompoundTag components = new CompoundTag();
        final CompoundTag geometry = new CompoundTag();
        geometry.putString("identifier", "minecraft:geometry.cross");
        components.put("minecraft:geometry", geometry);
        final CompoundTag material = new CompoundTag();
        material.putString("texture", "flower");
        material.putString("render_method", "alpha_test");
        final CompoundTag materials = new CompoundTag();
        materials.put("*", material);
        components.put("minecraft:material_instances", materials);

        final var visual = CustomBlockModel.compile(storage, "test:flower", 42, components);
        assertNotNull(visual);
        assertFalse(visual.occluding());
        assertEquals(0, visual.lightDampening());
        final var elements = JsonParser.parseString(visual.modelJson()).getAsJsonObject().getAsJsonArray("elements");
        assertEquals(2, elements.size());
        for (var value : elements) {
            final JsonObject element = value.getAsJsonObject();
            assertEquals(45, element.getAsJsonObject("rotation").get("y").getAsDouble(), 1E-6);
            assertEquals(2, element.getAsJsonObject("faces").size());
            // Rotated about the block centre, each plane ends 0.8 pixels from two opposite corners.
            final var from = element.getAsJsonArray("from");
            final var to = element.getAsJsonArray("to");
            final double length = Math.hypot(to.get(0).getAsDouble() - from.get(0).getAsDouble(), to.get(2).getAsDouble() - from.get(2).getAsDouble());
            assertEquals(14.4 * Math.sqrt(2), length, 1E-6);
        }
    }

}
