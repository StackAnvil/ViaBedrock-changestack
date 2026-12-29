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
package net.raphimc.viabedrock.protocol.data;

import com.viaversion.viaversion.libs.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EffectMappingTest {

    @Test
    void translatesCapturedMobEffectIdsToJavaEffects() throws Exception {
        // BDS 1.26.71.1 sends one-based IDs with Raid Omen after Infested.
        try (var effects = new InputStreamReader(getClass().getResourceAsStream("/assets/viabedrock/data/bedrock/effects.json"), StandardCharsets.UTF_8);
             var mappings = new InputStreamReader(getClass().getResourceAsStream("/assets/viabedrock/data/custom/effect_mappings.json"), StandardCharsets.UTF_8)) {
            final var bedrock = JsonParser.parseReader(effects).getAsJsonArray();
            final var javaEffects = JsonParser.parseReader(mappings).getAsJsonObject();
            final String[] expected = {"minecraft:wind_charged", "minecraft:weaving", "minecraft:oozing", "minecraft:infested", "minecraft:raid_omen"};
            for (int id = 32; id <= 36; id++) {
                final String identifier = bedrock.get(id - 1).getAsString();
                assertEquals(expected[id - 32], javaEffects.get(identifier).getAsString(), "MobEffect ID " + id);
            }
        }
    }

}
