/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.api.model.entity;

import net.pistonmaster.cubeconverter.data.bedrock.controller.BedrockRenderController;
import net.pistonmaster.cubeconverter.molang.MoLangEngine;
import net.pistonmaster.cubeconverter.molang.runtime.Scope;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RenderArrayBindingTest {

    @Test
    void nestedTextureArraysFollowTheCurrentActorVariables() throws IOException {
        final Scope scope = Scope.standard();
        final MoLangEngine.CompiledExpressions expressions = new MoLangEngine.CompiledExpressions();
        final List<BedrockRenderController.Array> arrays = List.of(
                new BedrockRenderController.Array("Array.skins", List.of("'base'", "Array.extra")),
                new BedrockRenderController.Array("Array.extra", List.of("v.skin"))
        );

        final List<String> script = List.of("v.count = v.count + 1;", "v.skin = 'red';", "v.enabled ? {", "variable.skin = 'blue';", "};");
        expressions.eval(scope, "v.enabled = 0;");
        expressions.runPreAnimation(scope, script);
        scope.set("array", CustomEntity.getArrayBinding(expressions, scope, arrays));
        assertEquals("red", expressions.eval(scope, "array.skins[1]").getAsString());
        expressions.eval(scope, "v.enabled = 1;");
        expressions.runPreAnimation(scope, script);
        scope.set("array", CustomEntity.getArrayBinding(expressions, scope, arrays));
        assertEquals("blue", expressions.eval(scope, "array.skins[1]").getAsString());
    }

    @Test
    void cyclicRenderArraysFailBeforePublishingIncompleteBindings() {
        final var array = new BedrockRenderController.Array("Array.cycle", List.of("array.cycle"));
        assertThrows(IllegalArgumentException.class, () -> CustomEntity.getArrayBinding(
                new MoLangEngine.CompiledExpressions(), Scope.create(), List.of(array)));
    }

}
