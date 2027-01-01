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
import org.joml.Matrix4fc;

/** Immutable native normalized-UV scale and offset for one submitted draw. */
public record BedrockActorUvTransform(float offsetU, float offsetV, float scaleU, float scaleV) {

    public static final BedrockActorUvTransform IDENTITY = new BedrockActorUvTransform(0F, 0F, 1F, 1F);

    public Matrix4f apply(final Matrix4fc texture) {
        return new Matrix4f().translation(this.offsetU, this.offsetV, 0F).scale(this.scaleU, this.scaleV, 1F).mul(texture);
    }

}
