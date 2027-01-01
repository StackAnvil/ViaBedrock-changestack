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
package net.raphimc.viabedrock.protocol.data;

import com.viaversion.nbt.io.NBTIO;
import com.viaversion.nbt.limiter.TagLimiter;
import com.viaversion.nbt.tag.CompoundTag;
import net.raphimc.viabedrock.protocol.data.generated.java.RegistryKeys;
import org.junit.jupiter.api.Test;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.zip.GZIPInputStream;

import static org.junit.jupiter.api.Assertions.*;

class ClassicLightingTest {

    @Test
    void clearNightRetainsBlueLightAndDaylightLeavesGameRulesAndClockMarkersIntact() throws IOException {
        final CompoundTag registries;
        try (var stream = getClass().getResourceAsStream("/assets/viabedrock/data/java/registries.nbt")) {
            registries = NBTIO.readTag(new DataInputStream(new GZIPInputStream(stream)), TagLimiter.noop(), true, CompoundTag.class);
        }
        final CompoundTag day = registries.getCompoundTag(RegistryKeys.TIMELINE).getCompoundTag("minecraft:day");
        final CompoundTag tracks = day.getCompoundTag("tracks");
        final CompoundTag gameplay = tracks.getCompoundTag("minecraft:gameplay/sky_light_level").copy();
        final CompoundTag markers = day.getCompoundTag("time_markers").copy();
        ClassicLighting.apply(registries);
        assertEquals(gameplay, tracks.getCompoundTag("minecraft:gameplay/sky_light_level"));
        assertEquals(markers, day.getCompoundTag("time_markers"));
        assertEquals(1F, frame(tracks, "sky_light_factor", 6000).getFloat("value"));
        assertEquals(0xFFFFFF, frame(tracks, "sky_light_color", 6000).getInt("value"));
        assertEquals(0.24F, frame(tracks, "sky_light_factor", 18000).getFloat("value"), 0.0001F);
        assertEquals(0x7A7AFF, frame(tracks, "sky_light_color", 18000).getInt("value"));
        final int dusk = frame(tracks, "sky_light_color", 12000).getInt("value");
        assertEquals(0.649F, frame(tracks, "sky_light_factor", 12000).getFloat("value"), 0.001F);
        assertTrue((dusk >> 16) > ((dusk >> 8) & 255));
    }

    private static CompoundTag frame(final CompoundTag tracks, final String name, final int tick) {
        return tracks.getCompoundTag("minecraft:visual/" + name).getListTag("keyframes", CompoundTag.class)
                .stream().filter(frame -> frame.getInt("ticks") == tick).findFirst().orElseThrow();
    }

}
