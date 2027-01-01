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

import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class BedrockActorTintTest {

    @Test
    void combinesTheActorPaletteWithTheRenderControllerSurfaceColor() {
        final var surface = new BedrockActorTint(.5F, 1, .5F, .7F);
        assertEquals(new BedrockActorTint(.5F, 1, .25F, .7F),
                BedrockActorTint.combine(new BedrockActorTint(1, 1, .5F, 1), surface));
        assertSame(surface, BedrockActorTint.combine(null, surface));
        assertSame(surface, BedrockActorTint.combine(surface, null));
        assertNull(BedrockActorTint.combine(null, null));
    }

    @Test
    void mapsTheSecondaryPaletteColorAndTintsPatternMasks() {
        final var red = BedrockActorTint.secondary(new NativeActorMessage.Colors(0, 14)).orElseThrow();
        assertEquals(new BedrockActorTint(176 / 255F, 46 / 255F, 38 / 255F, 1), red);
        assertTrue(BedrockActorTint.secondary(new NativeActorMessage.Colors(0, 255)).isEmpty());
        final var mask = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        mask.setRGB(0, 0, 0x80FFFFFF);
        assertEquals(0x80B02E26, red.apply(mask).getRGB(0, 0));
    }

    @Test
    void retainsNativePaletteInputsAndWritesPreparedDrawsInRgbaOrder() {
        final var red = BedrockActorTint.palette(new NativeActorMessage.Colors(14, 0)).orElseThrow();
        final var white = BedrockActorTint.palette(new NativeActorMessage.Colors(0, 15)).orElseThrow();
        assertEquals(new BedrockActorTint(1, 1, 1, 1), white);
        assertEquals(new BedrockActorTint(176 / 255F, 46 / 255F, 38 / 255F, 1), red);
        assertTrue(BedrockActorTint.palette(null).isEmpty());
        assertTrue(BedrockActorTint.palette(new NativeActorMessage.Colors(255, 0)).isEmpty());
        final var buffer = ByteBuffer.allocate(BedrockActorTint.UNIFORM_SIZE).order(ByteOrder.nativeOrder());
        for (final var tint : new BedrockActorTint[]{red, white, new BedrockActorTint(.2F, .7F, .4F, .8F), red}) {
            tint.write(buffer.clear());
            assertEquals(tint.red(), buffer.getFloat(0));
            assertEquals(tint.green(), buffer.getFloat(4));
            assertEquals(tint.blue(), buffer.getFloat(8));
            assertEquals(tint.alpha(), buffer.getFloat(12));
        }
    }

}
