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
package net.raphimc.viabedrock.protocol.rewriter.blockentity;

import com.viaversion.viaversion.libs.gson.JsonParser;
import net.raphimc.viabedrock.api.model.BlockState;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.assertTrue;

class JukeboxBlockEntityRewriterTest {

    @Test
    void emptyAndOccupiedJukeboxesResolveToSingleDiscStatesInTheTargetRegistry() throws Exception {
        final var states = new HashSet<BlockState>();
        try (var reader = new InputStreamReader(getClass().getResourceAsStream("/assets/viabedrock/data/java/via_mappings.json"), StandardCharsets.UTF_8)) {
            for (var entry : JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("blockstates")) {
                if (entry.getAsString().startsWith("jukebox[")) {
                    states.add(BlockState.fromString(entry.getAsString()));
                }
            }
        }
        for (boolean occupied : new boolean[]{false, true}) {
            final BlockState state = JukeboxBlockEntityRewriter.jukeboxState(occupied);
            assertTrue(states.contains(state));
            assertTrue(state.hasProperty("has_record", Boolean.toString(occupied)));
            assertTrue(state.hasProperty("playlist_mode", "false"));
        }
    }

}
