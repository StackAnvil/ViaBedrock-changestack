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

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockActorGlintTest {

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_GLINT_CLOCK_CASES", matches = ".+")
    void matchesTheCompleteNativeClockAndUniformWriter() throws IOException {
        final var reference = JsonParser.parseString(Files.readString(
                Path.of(System.getenv("STACKANVIL_NATIVE_GLINT_CLOCK_CASES")))).getAsJsonObject();
        final var cases = reference.getAsJsonArray("cases");
        assertEquals(1560, cases.size());
        final var buffer = ByteBuffer.allocate(BedrockActorGlint.UNIFORM_SIZE).order(ByteOrder.nativeOrder());
        for (final var element : cases) {
            final var control = element.getAsJsonObject();
            final var scale = control.getAsJsonArray("scale");
            final var state = BedrockActorGlint.sample(control.get("seconds").getAsFloat(), control.get("speed").getAsFloat(),
                    control.get("strength").getAsFloat(), scale.get(0).getAsFloat(), scale.get(1).getAsFloat(), .8F, .4F, .9F, -.7F);
            buffer.clear();
            state.write(buffer);
            assertEquals(BedrockActorGlint.UNIFORM_SIZE, buffer.position());
            final var expected = control.getAsJsonArray("expected");
            // The scale vec4 has two alignment components before the tint vec4.
            for (int i = 0; i < expected.size(); i++) {
                assertEquals(expected.get(i).getAsFloat(), buffer.getFloat((i < 6 ? i : i + 2) * 4), 0F, control::toString);
            }
            assertEquals(.8F, buffer.getFloat(48));
            assertEquals(.4F, buffer.getFloat(52));
            assertEquals(.9F, buffer.getFloat(56));
            assertEquals(-.7F, buffer.getFloat(60));
        }
    }

}
