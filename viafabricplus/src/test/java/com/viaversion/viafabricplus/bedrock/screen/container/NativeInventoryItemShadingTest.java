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

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class NativeInventoryItemShadingTest {

    @Test
    void blockFacesInTheGuiViewGetNativeUiShades() {
        final var rotation = new Vector3f(30, 225, 0);
        assertEquals(1F, shade(rotation, 0, 1, 0), 1E-4F);
        assertEquals(186 / 255F, shade(rotation, 1, 0, 0), 1E-4F);
        assertEquals(127 / 255F, shade(rotation, 0, 0, -1), 1E-4F);
    }

    @Test
    void facesKeepNativeShadesUnderAnotherGuiRotation() {
        final var rotation = new Vector3f(30, 135, 0);
        assertEquals(1F, shade(rotation, 0, 1, 0), 1E-4F);
        assertEquals(186 / 255F, shade(rotation, -1, 0, 0), 1E-4F);
        assertEquals(127 / 255F, shade(rotation, 0, 0, 1), 1E-4F);
    }

    @Test
    void dedicatedBlockShapesGetNativeBlockFaceShades() {
        final var rotation = new Vector3f(30, 45, 0);
        assertEquals(1F, shade(rotation, true, 0, 1, 0), 1E-4F);
        assertEquals(.6F, shade(rotation, true, -1, 0, 0), 1E-4F);
        assertEquals(.8F, shade(rotation, true, 0, 0, 1), 1E-4F);
    }

    @Test
    void frontLitItemsStayUnshadedOnEveryFaceTowardTheViewer() {
        // The native shield pose shows its front and two thin edges; all draw at full brightness like ui_shield.
        for (final Vector3f normal : new Vector3f[]{new Vector3f(0, 0, 1), new Vector3f(.5F, -.433F, .75F), new Vector3f(-.866F, .25F, .433F)}) {
            final float dot = NativeInventoryItemShading.UNLIT.dot(normal);
            assertEquals(1F, Math.min(1F, .4F + .6F * (Math.max(0F, dot) + Math.max(0F, -dot))), 1E-6F);
        }
    }

    /** Java's item shader for one model face, with the atlas's Y flip applied to the rotated normal. */
    private static float shade(final Vector3f rotation, final float x, final float y, final float z) {
        return shade(rotation, false, x, y, z);
    }

    private static float shade(final Vector3f rotation, final boolean blockShades, final float x, final float y, final float z) {
        final var light = NativeInventoryItemShading.light(rotation, blockShades);
        final var normal = new Quaternionf().rotationXYZ((float) Math.toRadians(rotation.x), (float) Math.toRadians(rotation.y),
                (float) Math.toRadians(rotation.z)).transform(new Vector3f(x, y, z)).mul(1F, -1F, 1F);
        final float dot = light.dot(normal);
        return Math.min(1F, .4F + .6F * (Math.max(0F, dot) + Math.max(0F, -dot)));
    }

}
