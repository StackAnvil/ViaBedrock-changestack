/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.util;

import org.junit.jupiter.api.Test;
import org.redlance.mocha.runtime.Scope;
import org.redlance.mocha.runtime.value.MutableObjectBinding;
import org.redlance.mocha.runtime.value.Function;
import org.redlance.mocha.runtime.value.Value;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MoLangEngineTest {

    @Test
    void comparesEnumPropertiesWithoutNumericCoercion() throws Exception {
        final Scope scope = scope();
        final MutableObjectBinding queries = new MutableObjectBinding();
        MoLangEngine.bindPropertyQueries(queries, Map.of("example:part", "middle", "example:enabled", true));
        scope.set("query", queries);
        scope.set("q", queries);
        assertFalse(MoLangEngine.eval(scope, "q.property('example:part') == 'left'").getAsBoolean());
        assertTrue(MoLangEngine.eval(scope, "q.property('example:part') == 'middle' && q.property('example:enabled')").getAsBoolean());
        assertTrue(MoLangEngine.eval(scope, "q.property('example:part') != 'left'").getAsBoolean());
        assertFalse(MoLangEngine.eval(scope, "'Middle' == 'middle'").getAsBoolean());
        assertFalse(MoLangEngine.eval(scope, "'0' == 0").getAsBoolean());
        assertTrue(MoLangEngine.eval(scope, "1 == 1 && 1 != 2").getAsBoolean());
    }

    @Test
    void assignsConditionalResultsAfterLogicalExpressions() throws Exception {
        final Scope scope = scope();
        assertEquals(2D, MoLangEngine.eval(scope, "v.frames = 1 && 1 ? 2 : 1; v.frames").getAsNumber());
        assertEquals(1D, MoLangEngine.eval(scope, "v.frames = 1 && 0 ? 2 : 1; v.frames").getAsNumber());
        assertEquals(2D, MoLangEngine.eval(scope, "v.animated = 1 && 1; v.frames = v.animated ? 2 : 1; v.frames").getAsNumber());
        assertEquals(3D, MoLangEngine.eval(scope, "v.a = v.b = 0 ? 2 : 3; v.a + v.b - 3").getAsNumber());
        assertEquals(4D, MoLangEngine.eval(scope, "v.a = 0 ? 2 : 0 ? 3 : 4; v.a").getAsNumber());
    }

    @Test
    void preservesExplicitAssignmentConditionsAndNestedBoundaries() throws Exception {
        final Scope scope = scope();
        scope.set("first", (Function<Object>) (context, arguments) -> arguments.next().eval());
        assertEquals(2D, MoLangEngine.eval(scope, "(v.a = 1) ? 2 : 3").getAsNumber());
        assertEquals(1D, MoLangEngine.eval(scope, "v.a").getAsNumber());
        assertEquals(3D, MoLangEngine.eval(scope, "v.a = first((v.b = 0 ? 2 : 3), 1); v.a").getAsNumber());
        assertEquals(2D, MoLangEngine.eval(scope, "1 ? v.a = 2 : v.a = 3; v.a").getAsNumber());
        assertEquals("a=b?:c", MoLangEngine.eval(scope, "v.text = 'a=b?:c'; v.text").getAsString());
    }

    @Test
    void appliesUnaryOperatorsToQueryResultsAndArrayElements() throws Exception {
        final Scope scope = scope();
        final MutableObjectBinding queries = new MutableObjectBinding();
        MoLangEngine.bindPropertyQueries(queries, Map.of("example:enabled", false, "example:amount", 3));
        scope.set("query", queries);
        scope.set("q", queries);
        final MutableObjectBinding arrays = new MutableObjectBinding();
        arrays.set("values", Value.of(new double[]{2, 0}));
        scope.set("array", arrays);
        assertTrue(MoLangEngine.eval(scope, "!q.property('example:enabled')").getAsBoolean());
        assertFalse(MoLangEngine.eval(scope, "!q.has_property('example:enabled')").getAsBoolean());
        assertEquals(-3D, MoLangEngine.eval(scope, "-q.property('example:amount')").getAsNumber());
        assertFalse(MoLangEngine.eval(scope, "!-q.property('example:amount')").getAsBoolean());
        assertTrue(MoLangEngine.eval(scope, "!array.values[1]").getAsBoolean());
    }

    @Test
    void roundsEachArithmeticOperationAndAssignedValueToFloat() throws Exception {
        final Scope scope = scope();
        assertEquals(0F, MoLangEngine.eval(scope, "16777216 + 1 - 16777216").getAsNumber());
        assertTrue(MoLangEngine.eval(scope, "(0.1 + 0.2) == 0.3").getAsBoolean());
        assertTrue(MoLangEngine.eval(scope, "16777217 == 16777216").getAsBoolean());
        assertEquals(0F, MoLangEngine.eval(scope, "v.number = 16777216; v.number = v.number + 1; v.number - 16777216").getAsNumber());
        final MutableObjectBinding queries = new MutableObjectBinding();
        MoLangEngine.bindPropertyQueries(queries, Map.of("example:amount", 16777217));
        scope.set("q", queries);
        assertEquals(0F, MoLangEngine.eval(scope, "q.property('example:amount') - 16777216").getAsNumber());
    }

    private static Scope scope() {
        final Scope scope = Scope.create();
        final MutableObjectBinding variables = new MutableObjectBinding();
        scope.set("variable", variables);
        scope.set("v", variables);
        return scope;
    }

}
