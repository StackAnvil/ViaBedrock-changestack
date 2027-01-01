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

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import net.pistonmaster.cubeconverter.molang.parser.ParseException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class BedrockMolangTest {

    private static float evaluate(final BedrockMolang context, final String expression)
            throws IOException {
        return context.evaluate(BedrockMolang.Program.parse(new JsonPrimitive(expression), 0), 0);
    }

    @Test
    void evaluatesBooleanAndVersionedParticleExpressions() throws IOException {
        final var context = new BedrockMolang();
        final var expression = JsonParser.parseString("""
                {"expression":"2 + 3","version":12}
                """);
        assertEquals(5F, context.evaluate(BedrockMolang.Program.parse(expression, 0), 0));
        assertEquals(1F, context.evaluate(BedrockMolang.Program.parse(new JsonPrimitive(true), 0), 0));
        assertThrows(IOException.class, () -> AnimationInput.parse(expression, 2, 1024));
    }

    @Test
    void readsTheOwnerQueriesOnlyWhileAnAttachableHasAnOwner() throws IOException {
        // Galaxite blasters pick their team texture, tier and reload slot from the holder this way.
        final var context = new BedrockMolang();
        context.queries(Map.of("variant", 3F, "is_sneaking", 1F, "mark_variant", 20000F));
        context.context(Map.of("owning_entity", 1F));
        assertEquals(3F, evaluate(context, "c.owning_entity->q.variant"));
        assertEquals(2F, evaluate(context, "context.owning_entity->query.mark_variant/10000"));
        assertEquals(67.7F, evaluate(context, "90 - c.owning_entity->q.is_sneaking * 22.3"), 1.0E-4F);
        assertEquals(0F, evaluate(context, "c.owning_entity->v.missing"));

        context.context(Map.of());
        assertEquals(0F, evaluate(context, "c.owning_entity->q.variant"));
    }

    @Test
    void readsTheHoldersVariablesInsteadOfTheAttachablesOwn() throws IOException {
        // Vanilla 1.26.60 armor reads c.owning_entity->v.use_dedicated_baby_armor and spears read nested owner state.
        final var holder = new BedrockMolang();
        holder.variables(Map.of("use_dedicated_baby_armor", 1F, "spear.rotation_z", 30F));
        final var attachable = new BedrockMolang();
        attachable.variables(Map.of("use_dedicated_baby_armor", 5F));
        attachable.context(Map.of("owning_entity", 1F, "owning_entity_variables", holder.variablesSnapshot()));
        assertEquals(1F, evaluate(attachable, "c.owning_entity->v.use_dedicated_baby_armor"));
        assertEquals(30F, evaluate(attachable, "context.owning_entity->variable.spear.rotation_z"));
        assertEquals(5F, evaluate(attachable, "v.use_dedicated_baby_armor"));

        // Parent setup runs in the holder's runtime, so its own variables are the owner's.
        holder.context(Map.of("owning_entity", 1F));
        assertEquals(1F, evaluate(holder, "c.owning_entity->v.use_dedicated_baby_armor"));
        holder.context(Map.of());
        assertEquals(0F, evaluate(holder, "c.owning_entity->v.use_dedicated_baby_armor"));
    }

    @Test
    void sharesGroupedTemporaryValuesAndRestoresIsolationAfterFailure() throws Exception {
        final var environment = new BedrockMolang();
        final var assign = BedrockMolang.Program.parse(new JsonPrimitive("t.a=2;return t.a;"), 0);
        final var increment = BedrockMolang.Program.parse(new JsonPrimitive("t.a=t.a+1;return t.a;"), 0);
        final var read = BedrockMolang.Program.parse(new JsonPrimitive("t.a??0"), 0);
        final var current = BedrockMolang.Program.parse(new JsonPrimitive("this+t.a"), 0);
        assertEquals(7, environment.evaluateGroup(() -> {
            assertEquals(2, environment.evaluate(assign, 0));
            assertEquals(3, environment.evaluateGroup(() -> environment.evaluate(increment, 0)));
            assertEquals(3, environment.value(read).getAsNumber());
            assertEquals(0, environment.copy().evaluate(read, 0));
            return environment.evaluate(current, 4);
        }));
        assertEquals(0, environment.evaluate(read, 0));
        assertThrows(IllegalStateException.class, () -> environment.evaluateGroup(() -> {
            environment.evaluate(assign, 0);
            throw new IllegalStateException();
        }));
        assertEquals(0, environment.evaluate(read, 0));
        assertEquals(0, environment.evaluateGroup(() -> environment.evaluate(read, 0)));
    }

    @Test
    void preservesFloatRoundingInConditionsAssignmentsAndQueryInputs() throws IOException {
        final var context = new BedrockMolang();
        assertEquals(0F, evaluate(context, "16777216 + 1 - 16777216"));
        assertEquals(1F, evaluate(context, "(0.1 + 0.2) == 0.3"));
        assertEquals(1F, evaluate(context, "16777217 == 16777216"));
        assertEquals(.75F, evaluate(context, ".5+.25F"));
        assertEquals(-.5F, evaluate(context, "-.5"));
        assertEquals(1F, evaluate(context, "1."));
        assertEquals(0F, evaluate(context, "v.a=16777216; v.a=v.a+1; return v.a-16777216;"));
        context.queries(Map.of("number", 16777217), 0, 0, 0);
        assertEquals(0F, evaluate(context, "q.number-16777216"));
    }

    @Test
    void preservesDirectedRotationsAndLargeFiniteValues() throws IOException {
        final var context = new BedrockMolang();
        assertEquals(67.5F, evaluate(context, "math.lerprotate(90,0,0.25)"));
        assertEquals(360F, evaluate(context, "math.lerprotate(350,10,0.5)"));
        assertEquals(-90F, evaluate(context, "math.lerprotate(0,180,0.5)"));
        assertEquals(-180F, evaluate(context, "math.min_angle(180)"));
        context.queries(Map.of("angle", 1E30F), 0, 0, 0);
        assertEquals(-60F, evaluate(context, "math.min_angle(q.angle)"));
        assertEquals(1E30F, evaluate(context, "q.angle"));
        assertEquals(40000F, evaluate(context, "40000"));
        assertEquals(Float.MAX_VALUE, context.evaluate(BedrockMolang.Program.parse(new JsonPrimitive(Float.MAX_VALUE), 0), 0));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_MOLANG_ANGLES", matches = ".+")
    void sharesCoreAngleSemanticsForNativeFloatCases() throws IOException {
        final var fixture = JsonParser.parseString(Files.readString(Path.of(System.getenv("STACKANVIL_MOLANG_ANGLES")))).getAsJsonObject();
        final var context = new BedrockMolang();
        final var angle = BedrockMolang.Program.parse(new JsonPrimitive("math.min_angle(q.a)"), 0);
        final var rotation = BedrockMolang.Program.parse(new JsonPrimitive("math.lerprotate(q.a,q.b,q.t)"), 0);
        for (var element : fixture.getAsJsonArray("cases")) {
            final var row = element.getAsJsonObject();
            final var args = row.getAsJsonArray("arguments");
            final boolean rotated = args.size() == 3;
            context.queries(Map.of("a", args.get(0).getAsFloat(), "b", rotated ? args.get(1).getAsFloat() : 0F,
                    "t", rotated ? args.get(2).getAsFloat() : 0F), 0, 0, 0);
            final float expected = Float.intBitsToFloat((int) row.get("resultBits").getAsLong());
            assertEquals(Float.isFinite(expected) ? (expected == 0F ? 0F : expected) : 0F,
                    context.evaluate(rotated ? rotation : angle, 0), row.toString());
        }
    }

    @Test
    void keepsNativeEndpointsOvershootExtrapolationAndInvalidArithmetic() throws IOException {
        final var context = new BedrockMolang();
        assertEquals(1F / 1024, evaluate(context, "math.ease_in_expo(0,1,0)"));
        assertEquals(1F - 1F / 1024, evaluate(context, "math.ease_out_expo(0,1,1)"));
        assertEquals(1F / 2048, evaluate(context, "math.ease_in_out_expo(0,1,0)"));
        assertEquals(1F - 1F / 2048, evaluate(context, "math.ease_in_out_expo(0,1,1)"));
        assertEquals(2, evaluate(context, "math.inverse_lerp(5,7,9)"));
        assertEquals(.25F, evaluate(context, "math.inverse_lerp(7,3,6)"));
        assertEquals(0, evaluate(context, "math.inverse_lerp(2,2,3)"));
        assertEquals(0, evaluate(context, "math.ease_in_circ(0,1,2)"));
        assertEquals(4, evaluate(context, "math.ease_in_quad(0,1,2)"));
        assertTrue(evaluate(context, "math.ease_in_back(0,1,0.25)") < 0);
        assertTrue(evaluate(context, "math.ease_out_back(0,1,0.75)") > 1);
        assertEquals(3, evaluate(context, "math.ease_in_out_elastic(3,7,0)"));
        assertEquals(7, evaluate(context, "math.ease_in_out_elastic(3,7,1)"));
        // Native in-out elastic uses the same 0.3 period as the in and out curves.
        assertEquals(-.0078125F, evaluate(context, "math.ease_in_out_elastic(0,1,0.25)"), 0.00001F);
    }

    @Test
    void evaluatesArgumentsInOrderAndPreservesStandardMath() throws IOException {
        final var context = new BedrockMolang();
        assertEquals(
                2,
                evaluate(
                        context,
                        "v.a=0; return Math.Ease_In_Quad(v.a=v.a+1,v.a=v.a+1,v.a=v.a+1) - v.a * v.a"
                                + " + 1;"));
        assertEquals(3, evaluate(context, "v.a"));
        assertEquals(1, evaluate(context, "math.sin(90)"), 0.000001F);
        assertEquals(2, evaluate(context, "math.sqrt(4)"));
        assertEquals(2, evaluate(context, "math.lerp(1,3,0.5)"));
    }

    @Test
    void preservesAssignmentTargetsParenthesesAndModernConditionalPrecedence() throws IOException {
        final var context = new BedrockMolang();
        context.queries(Map.of("max", 1000F, "remaining", 988.5F), 0, 0, 0);
        assertEquals(10.5F, evaluate(context, "v.a=q.max>0 ?q.max-(q.remaining+1):0; return v.a;"));
        assertEquals(0, evaluate(context, "v.a=false?5:0; return v.a;"));
        assertEquals(3, evaluate(context, "return (v.a=false)?2:3;"));
        assertEquals(0, evaluate(context, "v.a"));
        assertEquals(2, evaluate(context, "v.a=true?2:false?3:4; return v.a;"));
        assertEquals(3, evaluate(context, "v.a=false?2:true?3:4; return v.a;"));
        assertThrows(IOException.class, () -> evaluate(context, "v.a=v.b=7; return v.a;"));
        assertEquals(3, evaluate(context, "v.a"));
        assertEquals(0, evaluate(context, "v.b"));
        assertEquals(7, evaluate(context, "v.b=7;v.a=v.b;return v.a;"));
        assertEquals(7, evaluate(context, "v.b"));
        assertEquals(-2.5F, evaluate(context, "-math.ease_in_quad(0,10,0.5)"));
        assertThrows(
                IOException.class,
                () ->
                        BedrockMolang.Program.parse(
                                new JsonPrimitive("(".repeat(1024) + "1" + ")".repeat(1024)), 0));
    }

    @Test
    void samplesDeeplyNestedTextureFrameTables() throws IOException {
        final var context = new BedrockMolang();
        context.variable("frame", 1);
        assertEquals(7, evaluate(context, "(math.mod(v.frame,60)==0?0:".repeat(59) + "7" + ")".repeat(59)));
    }

    @Test
    void rejectsUnfinishedStatementsBeforeTheyCanChangeVariables() throws IOException {
        final var context = new BedrockMolang();
        context.variable("a", 7);
        for (final String expression : List.of(";", " ;2", "1;2", "v.a=2", "(v.a=2)?1:0")) {
            assertThrows(ParseException.class, () -> evaluate(context, expression));
        }
        assertEquals(7, evaluate(context, "v.a"));
        assertEquals(1, evaluate(context, "1==1"));
        assertEquals(1, evaluate(context, "1!=2"));
        assertEquals(1, evaluate(context, "1<=2"));
        assertEquals("a=b;c", context.value(BedrockMolang.Program.parse(new JsonPrimitive("'a=b;c'"), 0)).getAsString());
        assertEquals(2, evaluate(context, "v.a=2;return v.a; \n\t"));
    }

    @Test
    void sharesCoreStatementResultsForNumericAndStringConsumers() throws IOException {
        final var context = new BedrockMolang();
        assertEquals(0F, evaluate(context, "v.a=7;v.a+1;"));
        assertEquals(7F, evaluate(context, "v.a"));
        assertEquals(0F, evaluate(context, "1?2:3;"));
        assertEquals(2F, evaluate(context, "1?2:3"));
        assertEquals(0F, evaluate(context, "return 2"));
        assertEquals(2F, evaluate(context, "{return 2;};"));
        assertEquals("selected", context.value(BedrockMolang.Program.parse(new JsonPrimitive("return 'selected';"), 0)).getAsString());
        assertThrows(ParseException.class, () -> evaluate(context, "return 2;3;"));
        assertThrows(ParseException.class, () -> evaluate(context, "1?return 2:3;"));
        assertEquals(2F, evaluate(context, "1?v.a=2:v.a=3;return v.a;"));
    }

    @Test
    void sharesCoreJumpsAndFloatLoopsForAllConsumers() throws IOException {
        final var context = new BedrockMolang();
        assertEquals(2F, evaluate(context, "1?{1?{return 2;};return 3;};return 4;"));
        assertEquals("selected", context.value(BedrockMolang.Program.parse(new JsonPrimitive("loop(3,{1?{return 'selected';};});return 'later';"), 0)).getAsString());
        assertEquals(1F, evaluate(context, "v.n=0;loop(.5,{v.n=v.n+1;});return v.n;"));
        assertEquals(2F, evaluate(context, "v.n=0;loop(1.5,{v.n=v.n+1;});return v.n;"));
        assertEquals(1025F, evaluate(context, "v.n=0;loop(1025,{v.n=v.n+1;});return v.n;"));
        assertEquals(0F, evaluate(context, "v.n=0;loop(1000000,{v.n=v.n+1;});return v.n;"));
        assertEquals(16384F, evaluate(context, "v.n"));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_MOLANG_EASING", matches = ".+")
    void matchesNativeCurvesWithFloatInputsAcrossBranchesAndExtrapolation() throws IOException {
        final var fixture =
                JsonParser.parseString(
                                Files.readString(
                                        Path.of(System.getenv("STACKANVIL_MOLANG_EASING"))))
                        .getAsJsonObject();
        final var context = new BedrockMolang();
        final Map<String, BedrockMolang.Program> programs = new HashMap<>();
        for (final var element : fixture.getAsJsonArray("cases")) {
            final var row = element.getAsJsonObject();
            final String name = row.get("name").getAsString();
            var program = programs.get(name);
            if (program == null) {
                program =
                        BedrockMolang.Program.parse(
                                new JsonPrimitive(name + "(q.start,q.end,q.progress)"), 0);
                programs.put(name, program);
            }
            final var arguments = row.getAsJsonArray("arguments");
            final float start = arguments.get(0).getAsFloat();
            final float end = arguments.get(1).getAsFloat();
            final float progress = arguments.get(2).getAsFloat();
            context.queries(Map.of("start", start, "end", end, "progress", progress), 0, 0, 0);
            final float expected =
                    row.get("result").isJsonNull() ? 0 : row.get("result").getAsFloat();
            // Java regenerates the sine table; the target's CRT sine has small rounding
            // differences.
            final float tolerance = 8 * Math.ulp(expected) + .00001F;
            assertEquals(
                    expected,
                    context.evaluate(program, 0),
                    tolerance,
                    () -> name + "(" + start + "," + end + "," + progress + ")");
        }
        assertEquals(31, programs.size());
    }

}
