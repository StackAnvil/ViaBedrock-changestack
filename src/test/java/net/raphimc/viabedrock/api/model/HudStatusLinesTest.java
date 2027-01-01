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
package net.raphimc.viabedrock.api.model;

import net.pistonmaster.cubeconverter.resource.LanguageTable;
import net.raphimc.viabedrock.api.io.NbtUtf8;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.ResourcePackFixtures;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.storage.WorldClockTracker;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HudStatusLinesTest {

    private static final LanguageTable TEXTS = texts("""
            map.position=Position: %s, %s, %s
            hudScreen.daysPlayed=Days played: %s
            hudScreen.daysPlayed.overflow=Too many to count!
            """);

    @Test
    void positionFloorsEachComponentTowardNegativeInfinity() {
        assertEquals("Position: -1, 64, 12", HudStatusLines.position(TEXTS, -0.25, 64.999, 12.5));
    }

    @Test
    void daysPlayedCountsWholeDaysAndReportsAnOverflowedTime() {
        assertEquals("Days played: 0", HudStatusLines.daysPlayed(TEXTS, 23_999L));
        assertEquals("Days played: 3", HudStatusLines.daysPlayed(TEXTS, 72_000L));
        assertEquals("Days played: Too many to count!", HudStatusLines.daysPlayed(TEXTS, 1L << 31));
    }

    @Test
    void legacyOverworldTimeAdvancesOnlyWhileTheDayCycleRuns() {
        final WorldClockTracker tracker = new WorldClockTracker();
        tracker.setLegacyTime(100L, 30_000L, true);
        assertEquals(30_050L, tracker.overworldTime(150L, 0).orElseThrow());
        tracker.setLegacyTime(150L, 30_050L, false);
        assertEquals(30_050L, tracker.overworldTime(400L, 0).orElseThrow());
    }

    private static LanguageTable texts(final String lang) {
        final InMemoryContent content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"uuid\":\"" + UUID.randomUUID()
                + "\",\"version\":[1,0,0],\"name\":\"HUD status texts\"}}");
        content.put("texts/en_US.lang", NbtUtf8.encode(lang));
        return ResourcePackFixtures.storage(List.of(new ResourcePack(content))).resources().language("en_US");
    }

}
