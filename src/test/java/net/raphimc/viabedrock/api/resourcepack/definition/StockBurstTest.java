/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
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
