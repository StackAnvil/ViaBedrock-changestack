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
package com.viaversion.viafabricplus.bedrock.camera;

import static org.junit.jupiter.api.Assertions.*;

import static org.mockito.Mockito.*;

import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiImages;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import org.junit.jupiter.api.Test;

final class BedrockCameraItemTest {

    @Test
    void releaseOpensTheShutterAndSlidesThePhotoOffScreen() {
        final var camera = new BedrockCameraItem();
        camera.advance(true, true, 0);
        assertEquals(0.08F, camera.advance(true, true, 500_000_000L).bars());
        assertEquals(0.5F, camera.advance(true, false, 600_000_000L).bars());
        assertEquals(1F, camera.advance(true, false, 900_000_000L).photo());
        assertEquals(0.666F, camera.advance(true, false, 1_600_000_000L).photo(), 0.001F);
        assertEquals(BedrockCameraItem.Frame.EMPTY, camera.advance(true, false, 1_800_000_000L));
    }

    @Test
    void photoUsesTheWholePackFrameAndPreservesOpacityWhileSliding() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var images = mock(NativeUiImages.class);
        final var graphics = mock(GuiGraphicsExtractor.class);
        final var id = Identifier.parse(JsonUiProgram.textureId("textures/ui/screenshot_frame.png"));
        when(images.optionalImage(id.toString())).thenReturn(new NativeUiImages.Image(id, 160, 80, new Object()));

        BedrockCameraItem.drawPhoto(graphics, images, 640, 360, 1F, 0xFF000000);
        verify(graphics).blit(GuiPipeline.TEXTURED, id, 176, 50, 0, 0, 288, 288, 160, 80, 160, 80, 0xFFFFFFFF);
        BedrockCameraItem.drawPhoto(graphics, images, 640, 360, 0.5F, 0x80000000);
        verify(graphics).blit(GuiPipeline.TEXTURED, id, 176, 230, 0, 0, 288, 468, 160, 80, 160, 80, 0x80FFFFFF);
    }

    @Test
    void switchingAwayWhileAimingDoesNotTriggerTheShutterWhenReequipped() {
        final var camera = new BedrockCameraItem();
        camera.advance(true, true, 0);
        camera.advance(false, false, 500_000_000L);
        assertEquals(BedrockCameraItem.Frame.EMPTY, camera.advance(true, false, 600_000_000L));
    }

}
