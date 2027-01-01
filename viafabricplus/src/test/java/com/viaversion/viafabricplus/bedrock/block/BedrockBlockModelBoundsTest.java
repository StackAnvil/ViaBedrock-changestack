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
package com.viaversion.viafabricplus.bedrock.block;

import com.google.gson.JsonParser;
import com.google.gson.JsonParseException;
import net.minecraft.client.resources.model.cuboid.CuboidRotation;
import net.raphimc.viabedrock.protocol.rewriter.resourcepack.CustomBlockModel;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BedrockBlockModelBoundsTest {

    @Test
    void retainsExplicitExtendedCoordinatesAndLeavesOrdinaryValidationToJava() {
        final var element = JsonParser.parseString("{\"from\":[4,2,-17],\"to\":[12,5,33]}").getAsJsonObject();
        assertNull(BedrockBlockModelBounds.position(element, "from"));
        element.addProperty(CustomBlockModel.EXTENDED_BOUNDS, true);
        assertEquals(new Vector3f(4, 2, -17), BedrockBlockModelBounds.position(element, "from"));
        assertEquals(new Vector3f(12, 5, 33), BedrockBlockModelBounds.position(element, "to"));
        element.addProperty(CustomBlockModel.EXTENDED_BOUNDS, false);
        assertNull(BedrockBlockModelBounds.position(element, "to"));
    }

    @Test
    void rejectsMalformedOrUnboundedExtendedGeometry() {
        for (String coordinates : new String[]{"[]", "[1,2]", "[1,2,3,4]", "[null,0,0]", "[4096,0,0]", "[0,-4096,0]", "[0,0,1e400]"}) {
            final var element = JsonParser.parseString("{\"from\":" + coordinates + "}").getAsJsonObject();
            element.addProperty(CustomBlockModel.EXTENDED_BOUNDS, true);
            assertThrows(JsonParseException.class, () -> BedrockBlockModelBounds.position(element, "from"));
        }
    }

    @Test
    void shearedElementBakesThroughItsExactRowMajorTransform() {
        final var element = JsonParser.parseString("{\"rotation\":{\"origin\":[8,8,8],\"x\":0,\"y\":26.6,\"z\":0}}").getAsJsonObject();
        final CuboidRotation turn = new CuboidRotation(new Vector3f(0.5F), new CuboidRotation.EulerXYZRotation(0, 26.6F, 0), false);
        assertSame(turn, BedrockBlockModelBounds.rotation(element, turn));
        // Block X halved after a turn: the box's X axis keeps its direction, and its Z axis leans toward X.
        element.getAsJsonObject("rotation").add(CustomBlockModel.LINEAR_TRANSFORM, JsonParser.parseString("[1,0,0.25, 0,1,0, 0,0,1]"));
        final CuboidRotation sheared = BedrockBlockModelBounds.rotation(element, turn);
        assertEquals(turn.origin(), sheared.origin());
        assertEquals(new Vector3f(0.25F, 0, 1), sheared.transform().transformPosition(new Vector3f(0, 0, 1)));
        assertEquals(new Vector3f(1, 0, 0), sheared.transform().transformPosition(new Vector3f(1, 0, 0)));
        element.getAsJsonObject("rotation").add(CustomBlockModel.LINEAR_TRANSFORM, JsonParser.parseString("[1,0,0]"));
        assertThrows(JsonParseException.class, () -> BedrockBlockModelBounds.rotation(element, turn));
    }

}
