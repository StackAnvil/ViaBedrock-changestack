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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BedrockMapIconsTest {

    @Test
    void atlasTypesSelectTheirNativeCellAndStructuresTheirOwnTexture() {
        // SmallSquareWhite (13) is the second cell of the fourth row of textures/map/map_icons.
        assertEquals(new BedrockMapIcons.Region(BedrockMapIcons.ATLAS, 0.25F, 0.75F, 0.5F, 1F), BedrockMapIcons.region(13));
        assertEquals(new BedrockMapIcons.Region(BedrockMapIcons.ATLAS, 0.75F, 0.25F, 1F, 0.5F), BedrockMapIcons.region(7));
        assertEquals(new BedrockMapIcons.Region("textures/map/abandoned_camp", 0, 0, 1, 1), BedrockMapIcons.region(25));
        assertEquals("textures/map/mineshaft", BedrockMapIcons.region(27).path());
        assertEquals("textures/map/warm_ocean_ruins", BedrockMapIcons.region(29).path());
    }

    @Test
    void hiddenAndUnknownTypesKeepTheJavaIcon() {
        assertNull(BedrockMapIcons.region(16));
        assertNull(BedrockMapIcons.region(30));
    }

}
