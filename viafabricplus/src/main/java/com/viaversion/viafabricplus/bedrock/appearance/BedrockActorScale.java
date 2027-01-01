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
package com.viaversion.viafabricplus.bedrock.appearance;

import com.google.gson.JsonPrimitive;
import java.io.IOException;
import net.pistonmaster.cubeconverter.data.bedrock.BedrockActorData.Scripts.Scale;

/** Authored actor scale, evaluated in the actor's current animation scope. */
record BedrockActorScale(BedrockMolang.Program uniform, BedrockMolang.Program x,
                         BedrockMolang.Program y, BedrockMolang.Program z) {

    static BedrockActorScale read(final Scale scale, final boolean uniform) throws IOException {
        return new BedrockActorScale(
                uniform ? expression(scale.scale()) : null,
                expression(scale.scaleX()), expression(scale.scaleY()), expression(scale.scaleZ()));
    }

    private static BedrockMolang.Program expression(final String value) throws IOException {
        return BedrockMolang.Program.parse("1".equals(value) ? null : new JsonPrimitive(value), 1);
    }

    BedrockBoneAnimation.Vector sample(final BedrockMolang molang) {
        if (this.uniform != null) {
            final float scale = molang.evaluate(this.uniform, 1);
            return new BedrockBoneAnimation.Vector(scale, scale, scale);
        }
        // The native actor root requests Z, Y, then X. Expressions can change shared variables.
        final float scaleZ = molang.evaluate(this.z, 1);
        final float scaleY = molang.evaluate(this.y, 1);
        final float scaleX = molang.evaluate(this.x, 1);
        return new BedrockBoneAnimation.Vector(scaleX, scaleY, scaleZ);
    }

}
