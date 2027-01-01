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
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.nio.file.Path;
import java.util.function.Supplier;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureProvider;
import net.minecraft.client.renderer.texture.TextureProvider.IntermediaryResources;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/** Keeps the CPU copy for animated skins, glyph uploads and emissive masks. */
public final class BedrockDynamicTexture implements TextureProvider<IntermediaryResources, BedrockDynamicTexture>, TextureHandle, AutoCloseable {

    private final NativeImage pixels;
    private final TextureResources resources;
    private long generation;
    private int references;
    private boolean closed;

    public BedrockDynamicTexture(final Supplier<String> name, final NativeImage pixels) {
        this.pixels = pixels;
        this.resources = TextureResources.from2dImage(name, pixels);
    }

    public BedrockDynamicTexture(final String name, final int width, final int height, final boolean clear) {
        this(() -> name, new NativeImage(width, height, clear));
    }

    public NativeImage getPixels() {
        return this.pixels;
    }

    public GpuTexture getTexture() {
        return this.resources.texture();
    }

    public long uploadGeneration() {
        return this.generation;
    }

    public void upload() {
        this.pixels.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), this.getTexture());
        this.generation++;
    }

    @Override
    public GpuTextureView textureView() {
        return this.resources.textureView();
    }

    @Override
    public GpuSampler sampler() {
        return this.resources.sampler();
    }

    @Override
    public IntermediaryResources prepareState(final ResourceManager manager, final Identifier id) {
        return this.prepare();
    }

    @Override
    public IntermediaryResources missingState() {
        return this.prepare();
    }

    // TextureManager releases the old handle before creating its replacement. The prepared state
    // keeps the same pixels and GPU view alive across that gap, even if the reload is cancelled.
    private IntermediaryResources prepare() {
        this.retain();
        return this::release;
    }

    private synchronized void retain() {
        if (this.closed) {
            throw new IllegalStateException("Bedrock texture is closed");
        }
        this.references++;
    }

    private synchronized void release() {
        if (--this.references == 0) {
            this.close();
        }
    }

    @Override
    public BedrockDynamicTexture createTexture(final IntermediaryResources state, final Identifier id) {
        this.retain();
        return this;
    }

    @Override
    public void dumpContents(final Identifier id, final Path path, final BedrockDynamicTexture texture) {
        this.resources.dumpContents(id, path);
    }

    @Override
    public void releaseTexture(final BedrockDynamicTexture texture) {
        texture.release();
    }

    @Override
    public synchronized void close() {
        if (this.closed) {
            return;
        }
        this.closed = true;
        this.resources.close();
        this.pixels.close();
    }

}
