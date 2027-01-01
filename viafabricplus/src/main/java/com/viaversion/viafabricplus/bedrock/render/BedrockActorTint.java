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

import com.mojang.blaze3d.buffers.Std140Builder;
import java.nio.ByteBuffer;
import java.awt.image.BufferedImage;
import java.util.Optional;
import net.minecraft.client.renderer.DynamicGpuDataStorage;
import net.raphimc.viabedrock.api.model.NativeActorMessage;

/** Immutable native color-mask input for one prepared actor draw. */
public record BedrockActorTint(float red, float green, float blue, float alpha)
        implements DynamicGpuDataStorage.DynamicGpuData {

    public static final int UNIFORM_SIZE = 16;
    private static final int[] PALETTE = {
        0xFFFFFF, 0xF9801D, 0xC74EBD, 0x3AB3DA, 0xFED83D, 0x80C71F, 0xF38BAA, 0x474F52,
        0x9D9D97, 0x169C9C, 0x8932B8, 0x3C44AA, 0x835432, 0x5E7C16, 0xB02E26, 0x1D1D21
    };

    public static Optional<BedrockActorTint> palette(final NativeActorMessage.Colors colors) {
        return colors == null ? Optional.empty() : palette(colors.primary());
    }

    /** Native tropical fish pattern layers use the secondary palette color as their tint. */
    public static Optional<BedrockActorTint> secondary(final NativeActorMessage.Colors colors) {
        return colors == null ? Optional.empty() : palette(colors.secondary());
    }

    private static Optional<BedrockActorTint> palette(final int index) {
        if (index < 0 || index >= PALETTE.length) {
            return Optional.empty();
        }
        final int rgb = PALETTE[index];
        return Optional.of(new BedrockActorTint(((rgb >>> 16) & 255) / 255F,
                ((rgb >>> 8) & 255) / 255F, (rgb & 255) / 255F, 1F));
    }

    /** Combines the actor palette with a render controller's surface color; the controller owns the alpha. */
    public static BedrockActorTint combine(final BedrockActorTint base, final BedrockActorTint surface) {
        if (surface == null) {
            return base;
        }
        if (base == null) {
            return surface;
        }
        return new BedrockActorTint(base.red * surface.red, base.green * surface.green,
                base.blue * surface.blue, surface.alpha);
    }

    /** Multiplies a native mask image by this color so the draw samples the authored pattern tint. */
    public BufferedImage apply(final BufferedImage source) {
        final BufferedImage result = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < source.getHeight(); y++) {
            for (int x = 0; x < source.getWidth(); x++) {
                final int argb = source.getRGB(x, y);
                final int alpha = argb >>> 24;
                final int red = Math.min(255, Math.round(((argb >>> 16) & 255) * this.red));
                final int green = Math.min(255, Math.round(((argb >>> 8) & 255) * this.green));
                final int blue = Math.min(255, Math.round((argb & 255) * this.blue));
                result.setRGB(x, y, alpha << 24 | red << 16 | green << 8 | blue);
            }
        }
        return result;
    }

    @Override
    public void write(final ByteBuffer buffer) {
        Std140Builder.intoBuffer(buffer).putVec4(this.red, this.green, this.blue, this.alpha);
    }

}
