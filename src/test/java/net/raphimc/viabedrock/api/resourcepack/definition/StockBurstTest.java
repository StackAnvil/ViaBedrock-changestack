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

import com.viaversion.viaversion.libs.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StockBurstTest {

    @Test
    void keepsConstantRgbAndBoundsParticleCountsWithoutGuessingMolangOrTransparency() {
        final var components = JsonParser.parseString("""
                {"minecraft:emitter_rate_instant":{"num_particles":7},
                 "minecraft:particle_appearance_billboard":{},
                 "minecraft:particle_appearance_tinting":{"color":[1,0.5,0,1]}}
                """).getAsJsonObject();
        assertEquals(new ParticleDefinitions.Burst(7, 0xFFFF8000), ParticleDefinitions.Burst.read(components));
        final var tint = components.getAsJsonObject("minecraft:particle_appearance_tinting");
        tint.addProperty("color", "#7F123456");
        assertNull(ParticleDefinitions.Burst.read(components));
        tint.addProperty("color", "#123456");
        final var instant = components.getAsJsonObject("minecraft:emitter_rate_instant");
        instant.addProperty("num_particles", "v.count");
        assertNull(ParticleDefinitions.Burst.read(components));
        instant.addProperty("num_particles", 100000);
        assertEquals(new ParticleDefinitions.Burst(2000, 0xFF123456), ParticleDefinitions.Burst.read(components));
    }

}
