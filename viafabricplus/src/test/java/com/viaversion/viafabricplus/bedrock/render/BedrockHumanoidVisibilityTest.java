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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorAnimation;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.client.model.geom.ModelPart;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.junit.jupiter.api.Test;

final class BedrockHumanoidVisibilityTest {

    @Test
    void hiddenActorBoneKeepsItsVisibleChildWithoutDrawingItsOwnCubes() {
        final var geometry = BedrockGeometryModel.fromJson("""
                {"geometry.test":{"bones":[
                  {"name":"body","neverRender":true,"cubes":[{"size":[1,1,1],"uv":[0,0]}]},
                  {"name":"hat","parent":"body","cubes":[{"size":[1,1,1],"uv":[0,0]}]}]}}
                """).getFirst();
        final var body = BedrockGeometry.actorModel(geometry).model().root().getChild("body");
        assertFalse(body.hasChild("cube_0"));
        assertTrue(body.getChild("hat").hasChild("cube_0"));
    }

    @Test
    void showsNormalizedSkinArmsWithoutChangingCustomActorNames() {
        final var visibility = new BedrockActorAnimation.Visibility(true, List.of(List.of(
                rule("*", false), rule("rightArm", true), rule("rightSleeve", true))));
        final var humanoid = model(true);
        humanoid.visibility(visibility);
        assertTrue(cube(humanoid, "rightarm").visible);
        assertTrue(cube(humanoid, "rightsleeve").visible);
        assertFalse(cube(humanoid, "leftarm").visible);
        assertFalse(cube(humanoid, "body").visible);

        final var custom = model(false);
        custom.visibility(visibility);
        assertFalse(cube(custom, "rightarm").visible);
        assertFalse(cube(custom, "rightsleeve").visible);
        custom.visibility(new BedrockActorAnimation.Visibility(true, List.of(List.of(
                rule("*", false), rule("rightarm", true)))));
        assertTrue(cube(custom, "rightarm").visible);
    }

    @Test
    void retainsOrderedHidesAndControllerUnionsForNormalizedSkinBones() {
        final var humanoid = model(true);
        humanoid.visibility(new BedrockActorAnimation.Visibility(true, List.of(List.of(
                rule("*", false), rule("right*", true), rule("rightArm", false)))));
        assertFalse(cube(humanoid, "rightarm").visible);
        assertTrue(cube(humanoid, "rightsleeve").visible);
        assertFalse(cube(humanoid, "leftarm").visible);

        humanoid.visibility(new BedrockActorAnimation.Visibility(true, List.of(
                List.of(rule("*", false), rule("rightArm", true)),
                List.of(rule("*", false), rule("leftArm", true)))));
        assertTrue(cube(humanoid, "rightarm").visible);
        assertTrue(cube(humanoid, "leftarm").visible);
        assertFalse(cube(humanoid, "rightsleeve").visible);
        assertFalse(cube(humanoid, "body").visible);

        humanoid.visibility(new BedrockActorAnimation.Visibility(true, List.of(List.of(rule("*", false)))));
        assertFalse(cube(humanoid, "rightarm").visible);
        assertFalse(cube(humanoid, "leftarm").visible);
        humanoid.visibility(BedrockActorAnimation.Visibility.UNSPECIFIED);
        assertTrue(cube(humanoid, "rightarm").visible);
        assertTrue(cube(humanoid, "body").visible);
    }

    private static BedrockActorAnimation.PartVisibility rule(final String wildcard, final boolean visible) {
        return new BedrockActorAnimation.PartVisibility(
                Pattern.compile(Pattern.quote(wildcard).replace("*", "\\E.*\\Q")), visible);
    }

    static BedrockAnimatedModel model(final boolean humanoid) {
        final var geometry = BedrockGeometryModel.fromJson("""
                {"minecraft:geometry":[{"description":{"identifier":"geometry.hand","texture_width":64,"texture_height":64},
                  "bones":[{"name":"body","pivot":[0,24,0],"cubes":[{"origin":[-4,12,-2],"size":[8,12,4],"uv":[0,0]}]},
                    {"name":"rightarm","parent":"body","pivot":[5,22,0],"cubes":[{"origin":[4,10,-2],"size":[4,12,4],"uv":[0,0]}]},
                    {"name":"rightsleeve","parent":"rightarm","pivot":[5,22,0],"cubes":[{"origin":[4,10,-2],"size":[4,12,4],"uv":[0,0]}]},
                    {"name":"leftarm","parent":"body","pivot":[-5,22,0],"cubes":[{"origin":[-8,10,-2],"size":[4,12,4],"uv":[0,0]}]}]}]}
                """).getFirst();
        return humanoid ? BedrockGeometry.animatedModel(geometry, Map.of()) : BedrockGeometry.actorModel(geometry);
    }

    static ModelPart cube(final BedrockAnimatedModel model, final String bone) {
        final var body = model.model().root().getChild("body");
        final var part = switch (bone) {
            case "body" -> body;
            case "rightsleeve" -> body.getChild("rightarm").getChild("rightsleeve");
            default -> body.getChild(bone);
        };
        return part.getChild("cube_0");
    }

}
