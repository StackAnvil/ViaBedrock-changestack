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
package net.raphimc.viabedrock.protocol.data.enums.bedrock;

import com.viaversion.viaversion.libs.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectileImpactTest {

    @Test
    void iceBallImpactScattersOneItemFragmentPerSpawn() throws Exception {
        // BDS 1.26.71.1 sends six ParticleGenericSpawn events with data 105 per hit.
        assertMovingFragment(105, "minecraft:ice_ball");
    }

    @Test
    void snowballImpactScattersOneItemFragmentPerSpawn() throws Exception {
        assertMovingFragment(15, "minecraft:snowball");
    }

    private static void assertMovingFragment(final int id, final String item) throws Exception {
        final ParticleType type = ParticleType.getByValue(id);
        assertNotNull(type);
        try (var input = new InputStreamReader(ProjectileImpactTest.class.getResourceAsStream(
                "/assets/viabedrock/data/custom/level_event_particle_mappings.json"), StandardCharsets.UTF_8)) {
            final var mapping = JsonParser.parseReader(input).getAsJsonObject().getAsJsonObject(type.name());
            assertEquals("minecraft:item", mapping.get("particle").getAsString());
            assertEquals(1, mapping.get("count").getAsInt());
            final var argument = mapping.getAsJsonArray("arguments").get(0).getAsJsonObject();
            assertEquals("item_stack", argument.get("type").getAsString());
            assertEquals(item, argument.get("value").getAsString());
            // Zero speed stacks all fragments on top of each other at the impact point.
            assertTrue(mapping.has("speed") && mapping.get("speed").getAsFloat() > 0F);
        }
    }

}
