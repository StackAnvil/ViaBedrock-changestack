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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class BedrockAvatarFramesTest {

    @Test
    void batchedAvatarsFinishInExtractionOrderAndTheRepeatedAvatarPreparesAfterItsFirstFrame() {
        final List<String> events = new ArrayList<>();
        final UUID first = new UUID(0, 1);
        final UUID second = new UUID(0, 2);
        BedrockAvatarFrames.begin();
        try {
            frame(events, first, "first");
            frame(events, second, "second");
            frame(events, first, "first again");
            assertEquals(List.of("prepare first", "prepare second"), events);
        } finally {
            BedrockAvatarFrames.end(null, () -> null);
        }
        assertEquals(List.of("prepare first", "prepare second", "finish first", "finish second",
                "prepare first again", "finish first again"), events);
    }

    private static void frame(final List<String> events, final UUID avatar, final String name) {
        BedrockAvatarFrames.pose(avatar, () -> {
            events.add("prepare " + name);
            return new BedrockPlayerSkins.PendingPose(Map.of());
        }, _ -> events.add("finish " + name));
    }

}
