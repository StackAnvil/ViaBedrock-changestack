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

import net.pistonmaster.stackanvil.camera.CameraAimAssistControls;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class CameraAimAssistControlsTest {

    @Test
    void interactionPairsMatchAllNativeCameraNamesAndByteSchemes() throws Exception {
        final String source = System.getenv("STACKANVIL_NATIVE_CAMERA_AIM_ASSIST");
        assumeTrue(source != null);
        final var rows = JsonParser.parseString(Files.readString(Path.of(source).resolve("native-control-policy.json"))).getAsJsonObject().getAsJsonArray("cases");
        for (final var element : rows) {
            final var row = element.getAsJsonObject();
            assertEquals(row.get("allowed").getAsBoolean(), CameraAimAssistControls.allowsInteraction(row.get("camera").getAsString(), row.get("scheme").getAsInt()), row.toString());
        }
        assertEquals(2048, rows.size());
        assertFalse(CameraAimAssistControls.allowsInteraction("minecraft:free", -1));
        assertFalse(CameraAimAssistControls.allowsInteraction("minecraft:free", 256));
        assertFalse(CameraAimAssistControls.allowsInteraction(null, 1));
    }

}
