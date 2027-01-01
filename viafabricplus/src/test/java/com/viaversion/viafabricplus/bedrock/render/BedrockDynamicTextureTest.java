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

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class BedrockDynamicTextureTest {

    @Test
    void reloadKeepsTheRegisteredImageAliveUntilItsLastRelease() {
        final var resources = mock(ResourceManager.class);
        final var pixels = mock(NativeImage.class);
        final var gpu = mock(TextureResources.class);
        final var id = Identifier.parse("test:server_icon");
        try (var _ = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS);
             var textures = mockStatic(TextureResources.class)) {
            final var missing = mock(TextureResources.class);
            textures.when(() -> TextureResources.from2dImage(any(), any())).thenReturn(missing);
            textures.when(() -> TextureResources.from2dImage(any(), any(), any())).thenReturn(missing);
            textures.when(() -> TextureResources.from2dImage(any(), same(pixels))).thenReturn(gpu);
            try (var manager = new TextureManager(resources)) {
                final var image = new BedrockDynamicTexture(id::toString, pixels);
                manager.registerProvider(id, image);
                for (final boolean abort : new boolean[]{false, true, false}) {
                    final var state = new PreparableReloadListener.SharedState(resources);
                    manager.prepareSharedState(state);
                    final var barrier = new PreparableReloadListener.PreparationBarrier() {
                        @Override
                        public <T> CompletableFuture<T> wait(final T ready) {
                            return abort ? CompletableFuture.failedFuture(new IllegalStateException("cancel reload"))
                                : CompletableFuture.completedFuture(ready);
                        }
                    };
                    final var reload = manager.reload(state, Runnable::run, barrier, Runnable::run);
                    if (abort) {
                        assertThrows(CompletionException.class, reload::join);
                    } else {
                        reload.join();
                    }
                    assertSame(image, manager.getTexture(id));
                    verify(gpu, never()).close();
                    verify(pixels, never()).close();
                }
                manager.release(id);
                verify(gpu).close();
                verify(pixels).close();
            }
        }
    }

}
