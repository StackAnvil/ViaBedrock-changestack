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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.minecraft.chunks.Chunk1_21_5;
import com.viaversion.viaversion.api.minecraft.chunks.ChunkSection;
import com.viaversion.viaversion.api.minecraft.chunks.ChunkSectionImpl;
import com.viaversion.viaversion.api.minecraft.chunks.Heightmap;
import com.viaversion.viaversion.api.minecraft.chunks.PaletteType;
import com.viaversion.viaversion.libs.fastutil.ints.IntOpenHashSet;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.HeightmapType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class ChunkHeightmapTest {

    @Test
    void emptyAndNonBlockingColumnsStayAtTheFloorBesideFullHeightColumns() {
        final ChunkSection[] sections = new ChunkSection[24];
        for (int i = 0; i < sections.length; i++) {
            sections[i] = new ChunkSectionImpl(false);
            sections[i].palette(PaletteType.BLOCKS).addId(0);
        }
        final var chunk = new Chunk1_21_5(0, 0, sections, new Heightmap[2], new ArrayList<>());
        final var top = sections[23].palette(PaletteType.BLOCKS);
        top.setIdAt(1, 15, 0, 1);
        top.setIdAt(2, 15, 0, 2);
        top.setIdAt(3, 15, 0, 2);
        sections[0].palette(PaletteType.BLOCKS).setIdAt(3, 0, 0, 1);

        ChunkTracker.writeHeightmaps(chunk, new IntOpenHashSet(new int[]{1}));

        for (final Heightmap map : chunk.heightmaps()) {
            final boolean surface = map.type() == HeightmapType.WORLD_SURFACE.ordinal();
            final long word = map.data()[0];
            assertEquals(0, word & 511);
            assertEquals(384, (word >>> 9) & 511);
            assertEquals(surface ? 384 : 0, (word >>> 18) & 511);
            assertEquals(surface ? 384 : 1, (word >>> 27) & 511);
        }
    }

}
