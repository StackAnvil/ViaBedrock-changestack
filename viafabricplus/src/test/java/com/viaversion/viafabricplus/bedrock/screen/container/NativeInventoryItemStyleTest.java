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
package com.viaversion.viafabricplus.bedrock.screen.container;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.google.gson.JsonObject;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import java.util.List;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockGuiItemStyle;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import org.joml.Matrix3x2f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NativeInventoryItemStyleTest {

    @Test
    void cachedPremultipliedTextureFadesAtSubmissionWithoutChangingGeometryOrOpaqueUsers() {
        final var clip = new ScreenRectangle(0, 0, 40, 40);
        final var source = new BlitRenderState(null, null, new Matrix3x2f(),
                2, 3, 18, 19, 0.2F, 0.4F, 0.3F, 0.5F, 0xC0804020, clip, clip);
        final var half = NativeInventoryItemStyle.apply(source, new NativeInventoryItemStyle(.5F, 1));
        assertEquals(0x60402010, half.color());
        assertSame(source.pose(), half.pose());
        assertSame(clip, half.scissorArea());
        assertSame(source.bounds(), half.bounds());
        assertEquals(source.u0(), half.u0());
        assertEquals(source.v1(), half.v1());
        assertSame(source, NativeInventoryItemStyle.apply(source, NativeInventoryItemStyle.NORMAL));
        assertEquals(0, NativeInventoryItemStyle.apply(source, new NativeInventoryItemStyle(0, 1)).color());
        assertEquals(0xC0804020, source.color());

        final var vertices = mock(VertexConsumer.class, RETURNS_SELF);
        half.buildVertices(vertices);
        verify(vertices, times(4)).setColor(half.color());
        verify(vertices).addVertexWith2DPose(half.pose(), 2F, 3F);
        verify(vertices).addVertexWith2DPose(half.pose(), 18F, 19F);
    }

    @Test
    void inactiveIconsKeepTheirCoverageWhileDimmingAtAtlasSubmission() {
        final var properties = new JsonObject();
        properties.addProperty("disabled_filter_visible", true);
        final var node = new NativeUiScene.Node("item", "custom", properties, List.of(), -1);
        final var style = NativeInventoryItemStyle.from(node, 1);
        final var source = new BlitRenderState(null, null, new Matrix3x2f(),
                0, 0, 16, 16, 0, 1, 0, 1, 0xFFFFFFFF, null, null);
        assertEquals(0xFF3F3F3F, NativeInventoryItemStyle.apply(source, style).color());
        assertEquals(0x80202020, NativeInventoryItemStyle.apply(source, NativeInventoryItemStyle.from(node, .5F)).color());
        node.properties().addProperty("filtered_light_multiplier", .5F);
        assertEquals(0xFF7F7F7F, NativeInventoryItemStyle.apply(source, NativeInventoryItemStyle.from(node, 1)).color());
        node.properties().addProperty("disabled_filter_visible", false);
        assertSame(source, NativeInventoryItemStyle.apply(source, NativeInventoryItemStyle.from(node, 1)));
    }

    @Test
    void nestedExtractionRestoresLightingAndOpacityWhenAnItemFails() {
        final var graphics = new IBedrockGuiItemStyle() {
            private NativeInventoryItemStyle style = NativeInventoryItemStyle.NORMAL;
            // Keep the method name in sync with the mixin.
            @SuppressWarnings("checkstyle:MethodName")
            public NativeInventoryItemStyle viaFabricPlusBedrock$itemStyle() {
                return this.style;
            }

            // Keep the method name in sync with the mixin.
            @SuppressWarnings("checkstyle:MethodName")
            public void viaFabricPlusBedrock$itemStyle(final NativeInventoryItemStyle value) {
                this.style = value;
            }
        };
        final var failure = new IllegalStateException();
        NativeInventoryItemStyle.extract(graphics, new NativeInventoryItemStyle(.5F, .25F), () -> {
            assertEquals(new NativeInventoryItemStyle(.5F, .25F), graphics.viaFabricPlusBedrock$itemStyle());
            assertSame(failure, assertThrows(IllegalStateException.class,
                    () -> NativeInventoryItemStyle.extract(graphics, new NativeInventoryItemStyle(.25F, .63F), () -> {
                        assertEquals(new NativeInventoryItemStyle(.25F, .63F), graphics.viaFabricPlusBedrock$itemStyle());
                        throw failure;
                    })));
            assertEquals(new NativeInventoryItemStyle(.5F, .25F), graphics.viaFabricPlusBedrock$itemStyle());
        });
        assertEquals(NativeInventoryItemStyle.NORMAL, graphics.viaFabricPlusBedrock$itemStyle());
        for (final float invalid : new float[]{Float.NaN, Float.POSITIVE_INFINITY, -1, 2}) {
            assertThrows(IllegalArgumentException.class,
                    () -> new NativeInventoryItemStyle(invalid, 1));
        }
        assertEquals(NativeInventoryItemStyle.NORMAL, graphics.viaFabricPlusBedrock$itemStyle());
    }

}
