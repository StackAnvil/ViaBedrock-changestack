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

import com.viaversion.viaversion.libs.gson.JsonParser;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class StockBurstTest {

    @Test
    void projectsAnUntintedServerTrailFromItsFirstVisibleSpriteAndPointOffset() {
        final InMemoryContent pack = new InMemoryContent();
        pack.putString("manifest.json", """
                {"format_version":3,"header":{"name":"test","uuid":"%s","version":"1.0.0"}}
                """.formatted(UUID.randomUUID()));
        pack.putString("particles/trail.json", """
                {"format_version":"1.10.0","particle_effect":{
                  "description":{"identifier":"example:trail","basic_render_parameters":{
                    "material":"particles_blend","texture":"textures/trail"}},
                  "components":{"minecraft:emitter_rate_instant":{"num_particles":2},
                    "minecraft:emitter_shape_point":{"offset":[0,1,-0.5]},
                    "minecraft:particle_appearance_billboard":{"uv":{"texture_width":4,"texture_height":1,
                      "flipbook":{"base_UV":[1,0],"size_UV":[2,1],"step_UV":[2,0],"max_frame":2}}}}}}
                """);
        final BufferedImage image = new BufferedImage(4, 1, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, 0xFF0000FF);
        image.setRGB(1, 0, 0xFFEE9900);
        image.setRGB(2, 0, 0x0000FF00);
        image.setRGB(3, 0, 0xFFFF0000);
        pack.putPngImage("textures/trail.png", image);
        final String trail = pack.getString("particles/trail.json");
        pack.putString("particles/hidden.json", trail.replace("example:trail", "example:hidden")
                .replace("[1,0]", "[2,0]").replace("[2,1]", "[1,1]"));
        pack.putString("particles/moving.json", trail.replace("example:trail", "example:moving")
                .replace("[0,1,-0.5]", "[0,\"v.height\",0]"));
        final var storage = new ResourcePackStorage(List.of(new ResourcePack(pack)));
        assertEquals(new ParticleDefinitions.Burst(2, 0xFFEE9900, new Position3f(0, 1, -0.5F)),
                storage.getParticles().get("example:trail").burst());
        assertNull(storage.getParticles().get("example:hidden").burst());
        assertNull(storage.getParticles().get("example:moving").burst());
    }

    @Test
    void keepsConstantRgbAndBoundsParticleCountsWithoutGuessingMolangOrTransparency() {
        final var components = JsonParser.parseString("""
                {"minecraft:emitter_rate_instant":{"num_particles":7},
                 "minecraft:particle_appearance_billboard":{},
                 "minecraft:particle_appearance_tinting":{"color":[1,0.5,0,1]}}
                """).getAsJsonObject();
        assertEquals(new ParticleDefinitions.Burst(7, 0xFFFF8000, Position3f.ZERO), ParticleDefinitions.Burst.read(components, () -> null));
        final var tint = components.getAsJsonObject("minecraft:particle_appearance_tinting");
        tint.addProperty("color", "#7F123456");
        assertNull(ParticleDefinitions.Burst.read(components, () -> null));
        tint.addProperty("color", "#123456");
        final var instant = components.getAsJsonObject("minecraft:emitter_rate_instant");
        instant.addProperty("num_particles", "v.count");
        assertNull(ParticleDefinitions.Burst.read(components, () -> null));
        instant.addProperty("num_particles", 100000);
        assertEquals(new ParticleDefinitions.Burst(2000, 0xFF123456, Position3f.ZERO), ParticleDefinitions.Burst.read(components, () -> null));
    }

}
