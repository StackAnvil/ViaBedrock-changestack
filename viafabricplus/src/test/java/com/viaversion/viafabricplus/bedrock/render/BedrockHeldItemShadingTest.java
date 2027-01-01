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

import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BedrockHeldItemShadingTest {

    @Test
    void heldFlatItemsInEitherHandAndViewUseTheNativeActorShading() {
        for (final var context : new ItemDisplayContext[]{ItemDisplayContext.FIRST_PERSON_LEFT_HAND,
            ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
            ItemDisplayContext.THIRD_PERSON_RIGHT_HAND}) {
            assertEquals(TextureAtlas.LOCATION_ITEMS, BedrockHeldItemShading.nativeAtlas(Sheets.cutoutItemSheet(), context));
        }
    }

    @Test
    void inventoryGroundAndUnportedHeldMaterialsKeepTheJavaItemShading() {
        assertNull(BedrockHeldItemShading.nativeAtlas(Sheets.cutoutItemSheet(), ItemDisplayContext.GUI));
        assertNull(BedrockHeldItemShading.nativeAtlas(Sheets.cutoutItemSheet(), ItemDisplayContext.GROUND));
        assertNull(BedrockHeldItemShading.nativeAtlas(Sheets.cutoutItemSheet(), ItemDisplayContext.FIXED));
        assertNull(BedrockHeldItemShading.nativeAtlas(Sheets.translucentItemSheet(), ItemDisplayContext.THIRD_PERSON_RIGHT_HAND));
        assertNull(BedrockHeldItemShading.nativeAtlas(Sheets.cutoutBlockItemSheet(), ItemDisplayContext.FIRST_PERSON_RIGHT_HAND));
    }

    @Test
    void heldGlintScrollsOverTheItemsOwnIconInsteadOfTheWholeAtlas() {
        // A 16 px icon at (64, 128) of a 1024 px atlas.
        final var transform = BedrockHeldItemShading.iconUv(.0625F, .125F, .078125F, .140625F).apply(new Matrix4f());
        assertIcon(transform, .0625F, .125F, 0F, 0F);
        assertIcon(transform, .078125F, .140625F, 1F, 1F);
        assertIcon(transform, .0703125F, .1328125F, .5F, .5F);
    }

    private static void assertIcon(final Matrix4f transform, final float u, final float v, final float iconU, final float iconV) {
        final Vector3f icon = transform.transformPosition(new Vector3f(u, v, 0F), new Vector3f());
        assertEquals(iconU, icon.x(), 1.0E-5F);
        assertEquals(iconV, icon.y(), 1.0E-5F);
    }

}
