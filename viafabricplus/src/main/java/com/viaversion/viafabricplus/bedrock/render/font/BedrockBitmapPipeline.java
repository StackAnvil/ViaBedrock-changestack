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
package com.viaversion.viafabricplus.bedrock.render.font;

import net.minecraft.client.gui.GuiPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.viaversion.viafabricplus.bedrock.render.BedrockShaderPipelines;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.resources.Identifier;

/** Native point-sampled bitmap, smoothed Unicode, and linearly sampled smooth-font coverage GUI programs. */
public final class BedrockBitmapPipeline {

    static final GuiPipeline GUI = GuiPipeline.of(() -> create(null));
    static final GuiPipeline GUI_SMOOTH = GuiPipeline.of(() -> create("BITMAP_SMOOTH"));
    static final GuiPipeline GUI_COVERAGE = GuiPipeline.of(() -> create("BITMAP_COVERAGE"));

    private BedrockBitmapPipeline() {
    }

    /** Both smoothed programs sample their atlas with linear filtering. */
    public static boolean isSmoothed(final GuiPipeline pipeline) {
        return pipeline == GUI_SMOOTH || pipeline == GUI_COVERAGE;
    }

    private static RenderPipeline create(final String define) {
        final RenderPipeline original = GuiPipeline.TEXT.pipeline();
        final var format = VertexFormat.builder(0);
        for (final var element : original.getVertexFormatBindings().getFirst().getElements()) {
            format.addAttribute(element.name(), element.format());
        }
        format.addAttribute(DefaultVertexFormat.UV1_SEMANTIC_NAME, GpuFormat.RG16_SINT);
        format.addAttribute(DefaultVertexFormat.UV3_SEMANTIC_NAME, GpuFormat.RG32_FLOAT);
        final ColorTargetState[] colors = original.getColorTargetStates().toArray(ColorTargetState[]::new);
        final var snippet = new RenderPipeline.Snippet(original.getShaders(), Optional.of(original.getShaderDefines()),
                Optional.of(original.getBindGroupLayouts()), colors, colors.length, Optional.ofNullable(original.getDepthStencilState()),
                Optional.of(original.getPolygonMode()), Optional.of(original.isCull()),
                original.getVertexFormatBindings().toArray(VertexFormat[]::new), Optional.of(original.getPrimitiveTopology()),
                original.pushConstantSize());
        final var builder = RenderPipeline.builder(snippet)
                .withLocation(Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "pipeline/bitmap_font/" + (define == null ? "bitmap" : define.substring("BITMAP_".length()).toLowerCase(Locale.ROOT))))
                .withVertexShader(Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "core/bedrock_bitmap_font"))
                .withFragmentShader(Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "core/bedrock_bitmap_font"))
                .withVertexBinding(0, format.build());
        if (define != null) {
            builder.withShaderDefine(define);
        }
        return BedrockShaderPipelines.register(builder.build(), original);
    }

}
