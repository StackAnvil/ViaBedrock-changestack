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

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.viaversion.viafabricplus.bedrock.appearance.BedrockBoneAnimation;
import java.util.Map;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.junit.jupiter.api.Test;

final class BedrockAnimatedAngleTest {

    @Test
    void posesAnimatedBonesWithTheNativeFloatAngles() {
        final var geometry = BedrockGeometryModel.fromJson("""
                {"minecraft:geometry":[{"description":{"identifier":"geometry.angle","texture_width":16,"texture_height":16},
                  "bones":[{"name":"root","pivot":[0,24,0]},{"name":"tip","parent":"root","pivot":[1,20,3]}]}]}
                """).getFirst();
        final var model = BedrockGeometry.animatedModel(geometry, Map.of());
        model.pose(Map.of("tip", new BedrockBoneAnimation.Transform(
                new BedrockBoneAnimation.Vector(0, 0, 0),
                new BedrockBoneAnimation.Vector(67, 67, 67),
                new BedrockBoneAnimation.Vector(1, 1, 1), false)));
        final var tip = model.model().root().getChild("root").getChild("tip");
        // Original 1.26.60.5 channel-writer/composer control, not a Java conversion result.
        assertEquals(0x3F95ADEF, Float.floatToRawIntBits(tip.xRot));
        assertEquals(0x3F95ADEF, Float.floatToRawIntBits(tip.yRot));
        assertEquals(0x3F95ADEF, Float.floatToRawIntBits(tip.zRot));
    }

}
