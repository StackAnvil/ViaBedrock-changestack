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

import net.pistonmaster.stackanvil.skins.SkinGeometry;

import net.pistonmaster.stackanvil.skins.SkinFrames;

import com.mojang.blaze3d.platform.NativeImage;
import com.viaversion.viaversion.libs.gson.JsonObject;

import net.minecraft.client.Minecraft;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import net.minecraft.resources.Identifier;
import net.raphimc.viabedrock.protocol.model.SkinData;

import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;

import java.awt.image.BufferedImage;
import java.util.function.DoubleSupplier;
import java.util.random.RandomGenerator;

/** Uploads frames for the separate animated surfaces in a Bedrock skin. */
final class BedrockSkinAnimation extends SkinFrames {

    BedrockSkinAnimation(final SkinData.AnimationData animation, final BedrockGeometryModel model) {
        this(animation, model, RandomGenerator.getDefault()::nextDouble);
    }

    BedrockSkinAnimation(
            final SkinData.AnimationData animation,
            final BedrockGeometryModel model,
            final DoubleSupplier random) {
        super(animation.image(), (int) model.textureSize().getX(), (int) model.textureSize().getY(),
                animation.frames(), animation.type() == 1 && animation.expression() == 1, random);
    }

    static void normalizeGeometry(final JsonObject model, final SkinData.AnimationData animation) {
        final JsonObject description = model.getAsJsonObject("description");
        final int width = description.get("texture_width").getAsInt();
        final int height = description.get("texture_height").getAsInt();
        final var frame = SkinGeometry.layout(animation.image(), width, height, animation.frames(), animation.type());
        if (width == frame.frameWidth() && height == frame.frameHeight()) {
            return;
        }
        description.addProperty("texture_width", frame.frameWidth());
        description.addProperty("texture_height", frame.frameHeight());
        for (final var element : model.getAsJsonArray("bones")) {
            final JsonObject bone = element.getAsJsonObject();
            if (!bone.has("poly_mesh")) {
                continue;
            }
            final JsonObject mesh = bone.getAsJsonObject("poly_mesh");
            final boolean normalized =
                    mesh.has("normalized_uvs") && mesh.get("normalized_uvs").getAsBoolean();
            for (final var entry : mesh.getAsJsonArray("uvs")) {
                final var uv = entry.getAsJsonArray();
                if (normalized) {
                    uv.set(0, new JsonPrimitive(frame.u(uv.get(0).getAsFloat())));
                }
                uv.set(1, new JsonPrimitive(frame.v(uv.get(1).getAsFloat(), normalized)));
            }
        }
    }

    void update(final Identifier textureId, final float lifeTimeSeconds) {
        if (this.frameCount == 1) {
            return;
        }
        final int next = this.frameIndex(lifeTimeSeconds);
        if (next == this.currentFrame) {
            return;
        }
        final BedrockDynamicTexture texture =
                (BedrockDynamicTexture) Minecraft.getInstance().getTextureManager().getTexture(textureId);
        final NativeImage pixels = texture.getPixels();
        final BufferedImage frame = this.frame(next);
        for (int y = 0; y < this.height; y++) {
            for (int x = 0; x < this.width; x++) {
                final int argb = frame.getRGB(x, y);
                pixels.setPixelABGR(
                        x, y, (argb & 0xFF00FF00) | ((argb & 0xFF) << 16) | ((argb >>> 16) & 0xFF));
            }
        }
        texture.upload();
        this.currentFrame = next;
    }

}
