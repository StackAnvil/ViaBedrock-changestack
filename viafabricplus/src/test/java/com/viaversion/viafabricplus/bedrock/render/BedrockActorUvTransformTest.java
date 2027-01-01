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

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockActorUvTransformTest {

    @Test
    void appliesNativeScaleThenOffsetWithoutMutatingExistingTransforms() {
        final Matrix4f existing = new Matrix4f().translation(0.1F, 0.2F, 0F);
        final Matrix4f original = new Matrix4f(existing);
        final var transform = new BedrockActorUvTransform(-0.25F, 0.75F, -2F, 0F);
        final var result = transform.apply(existing).transform(new Vector4f(0.3F, 0.4F, 0F, 1F));
        assertEquals(-1.05F, result.x, 1E-6F);
        assertEquals(0.75F, result.y, 1E-6F);
        assertEquals(original, existing);
        assertEquals(new Vector4f(0.3F, 0.4F, 0F, 1F),
            BedrockActorUvTransform.IDENTITY.apply(new Matrix4f()).transform(new Vector4f(0.3F, 0.4F, 0F, 1F)));
    }

}
