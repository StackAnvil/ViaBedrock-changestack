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
package com.viaversion.viafabricplus.bedrock.screen.ui;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.object.book.BookModel;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiBookModelRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NativeUiGraphicsTest {

    @Test
    void enchantingBookIsCenteredOnItsNativeBoxInJavaPixels() {
        // Picture-in-picture models skip the 2D pose, so a book given in native units drew outside its box. Native
        // centers the book in its control, so the pivot Java places 17 units below the top sits at the box center.
        final var client = mock(Minecraft.class, RETURNS_DEEP_STUBS);
        final var window = mock(Window.class);
        when(client.getWindow()).thenReturn(window);
        when(window.getGuiScaledWidth()).thenReturn(427);
        when(window.getGuiScaledHeight()).thenReturn(240);
        final var state = mock(GuiRenderState.class);
        final var graphics = new NativeUiGraphics(client, state, mock(GuiGraphicsExtractor.class),
                new NativeUiViewport(854, 480, 2, 0.5F), 0, 0);
        graphics.book(mock(BookModel.class), Identifier.withDefaultNamespace("book"), 40F, 0F, 0F, 100, 60, 176, 152);
        final var captor = ArgumentCaptor.forClass(PictureInPictureRenderState.class);
        verify(state).addPicturesInPictureState(captor.capture());
        final var book = (GuiBookModelRenderState) captor.getValue();
        assertEquals(50, book.x0());
        assertEquals(36, book.y0());
        assertEquals(88, book.x1());
        assertEquals(82, book.y1());
        assertEquals(20F, book.scale());
    }

}
