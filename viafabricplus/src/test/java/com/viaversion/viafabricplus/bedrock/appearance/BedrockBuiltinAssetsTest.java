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
package com.viaversion.viafabricplus.bedrock.appearance;

import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockBuiltinAssetsTest {

    @Test
    void sharesBundledLibrariesWithoutAnAccountOrWritableCache() throws Exception {
        final var assets = BedrockBuiltinAssets.load();
        assertSame(assets, BedrockBuiltinAssets.load());
        assertTrue(assets.library().packNames().size() >= 57);
        assertNotNull(assets.model("geometry.humanoid"));
        for (final String id : new String[] {
            "4c8ae710-df2e-47cd-814d-cc7bf21a3d67", "9a469a61-c83b-4ba9-b507-bdbe64430582",
            "ce5c0300-7f03-455d-aaf1-352e4927b54d", "17428c4c-3813-4ea1-b3a9-d6a32f83afca"}) {
            final var animation = BedrockEmotes.read(assets.piece(id)).animation();
            assertTrue(animation.length() > 0);
            assertFalse(animation.playback().sample(0.1F, Map.of()).isEmpty());
        }
    }

}
