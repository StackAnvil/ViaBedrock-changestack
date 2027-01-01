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

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

final class BedrockWalkingAnimationTest {

    @Test
    void preservesTickDistanceAndExtrapolatesWithoutClampingFrameAlpha() {
        final var walking = new BedrockWalkingAnimation();
        walking.tick(3, 4);
        assertEquals(3F, walking.sample(0));
        assertEquals(4.5F, walking.sample(0.5F));
        assertEquals(6F, walking.sample(1));
        walking.tick(0, 0);
        assertEquals(3F, walking.sample(1));
        walking.tick(-3, -4);
        assertEquals(6F, walking.sample(0));
        assertEquals(10.5F, walking.sample(1.5F));
        assertEquals(4.5F, walking.sample(-0.5F));
    }

    @Test
    void appliesScaleAfterAccumulationAndExtrapolation() {
        final var walking = new BedrockWalkingAnimation();
        for (int tick = 0; tick < 1000; tick++) {
            walking.tick(0.023F, -0.019F);
        }
        // Native 1.26.51.1 component update and query callbacks, after 1,000 ticks.
        assertEquals(0x418F4E18, Float.floatToRawIntBits(walking.sample(0.75F)));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_WALK_QUERIES", matches = ".+")
    void matchesTargetExecutableComponentUpdatesAndQueryResults() throws Exception {
        final var fixture = JsonParser.parseString(Files.readString(
                Path.of(System.getenv("STACKANVIL_WALK_QUERIES")))).getAsJsonObject();
        for (final var value : fixture.getAsJsonArray("cases")) {
            final var row = value.getAsJsonObject();
            if (!row.get("actor").getAsBoolean()) {
                continue;
            }
            assertEquals(row.get("value").getAsFloat(), BedrockWalkingAnimation.sample(
                    row.get("first").getAsFloat(), row.get("second").getAsFloat(), row.get("alpha").getAsFloat()));
        }
        final var walking = new BedrockWalkingAnimation();
        for (final var value : fixture.getAsJsonArray("updates")) {
            final var row = value.getAsJsonObject();
            final float dx = row.get("skip").getAsBoolean() ? 0
                    : row.get("x").getAsFloat() - row.get("old_x").getAsFloat();
            final float dz = row.get("skip").getAsBoolean() ? 0
                    : row.get("z").getAsFloat() - row.get("old_z").getAsFloat();
            walking.tick(dx, dz);
            for (final var sample : row.getAsJsonArray("samples")) {
                final var point = sample.getAsJsonObject();
                assertEquals(point.get("value").getAsFloat(), walking.sample(point.get("alpha").getAsFloat()));
            }
        }
    }

}
