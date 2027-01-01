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
package com.viaversion.viafabricplus.bedrock.render;

import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GoatHornVisibilityTest {

    @Test
    void goatsStartWithBothHornsAndLoseTheRightOneFirst() {
        assertEquals(Map.of("goat_has_left_horn", 1F, "goat_has_right_horn", 1F), horns(Map.of()));
        assertEquals(Map.of("goat_has_left_horn", 1F, "goat_has_right_horn", 0F), horns(Map.of(ActorDataIds.GOAT_HORN_COUNT, 1)));
        assertEquals(Map.of("goat_has_left_horn", 0F, "goat_has_right_horn", 0F), horns(Map.of(ActorDataIds.GOAT_HORN_COUNT, 0)));
    }

    private static Map<String, Float> horns(final Map<ActorDataIds, Integer> metadata) {
        final var goat = new NativeActorMessage.Snapshot(UUID.randomUUID(), UUID.randomUUID(), false, 1,
                "minecraft:goat", "", 1, Set.of(), 0, 0, null, Map.of(), null, null, metadata, null);
        return WorldActorQueries.actorVariables(null, goat, 0);
    }

}
