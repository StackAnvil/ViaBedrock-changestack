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
package net.raphimc.viabedrock.protocol.rewriter;

import net.raphimc.viabedrock.platform.ViaBedrockConfig.Presentation;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ClassicPackTest {

    @Test
    void onlyEnhancedReplacesTheCoreShaderAndBothStockModesSuppressTheVignette() throws InterruptedException {
        for (Presentation presentation : Presentation.values()) {
            final var output = ResourcePackRewriter.bedrockToJava(ResourcePackStorage.empty(presentation));
            final var overrides = Set.copyOf(output.files("assets/minecraft/shaders/", ""));
            assertEquals(presentation == Presentation.ENHANCED ? Set.of("assets/minecraft/shaders/core/lightmap.fsh") : Set.of(), overrides);
            final var vignette = output.getImage("assets/minecraft/textures/misc/vignette.png");
            if (presentation == Presentation.BEDROCK || presentation == Presentation.ENHANCED) {
                assertEquals(0, vignette.getImage().getRGB(0, 0));
            } else {
                assertNull(vignette);
            }
            final byte[] shader = output.get("assets/minecraft/shaders/core/lightmap.fsh");
            if (presentation == Presentation.ENHANCED) {
                assertTrue(shader.length > 0);
            } else {
                assertNull(shader);
            }
        }
    }

}
