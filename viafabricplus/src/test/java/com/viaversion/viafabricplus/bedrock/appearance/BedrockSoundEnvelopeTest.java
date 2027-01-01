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

import net.pistonmaster.stackanvil.audio.BedrockSoundEnvelope;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BedrockSoundEnvelopeTest {

    @Test
    void replacementFadesStartAtCurrentGainAndVolumeCancelsFade() {
        final var volume = new BedrockSoundEnvelope(1);
        volume.fade(2, 0.2F, 0);
        assertEquals(1, volume.volume(-1));
        assertEquals(0.6F, volume.volume(1_000_000_000L), 0.000001F);
        volume.fade(1, 1, 1_000_000_000L);
        assertEquals(0.8F, volume.volume(1_500_000_000L), 0.000001F);
        assertEquals(1, volume.volume(3_000_000_000L));
        volume.set(0.3F);
        assertEquals(0.3F, volume.volume(3_500_000_000L));
        volume.fade(0, 0, 3_500_000_000L);
        assertEquals(0, volume.volume(3_500_000_000L));
        assertThrows(IllegalArgumentException.class, () -> volume.fade(Float.NaN, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> volume.set(Float.POSITIVE_INFINITY));
    }

}
