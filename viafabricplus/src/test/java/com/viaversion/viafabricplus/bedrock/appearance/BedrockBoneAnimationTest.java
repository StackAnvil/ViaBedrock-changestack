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

import org.joml.Matrix3f;
import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;

final class BedrockBoneAnimationTest {

    private static BedrockBoneAnimation animation(final String json) throws IOException {
        return BedrockBoneAnimation.parse(JsonParser.parseString(json).getAsJsonObject());
    }

    @Test
    void compiledChannelsUseActorQueriesOnBothSidesOfTheJump() throws Exception {
        final var playback = animation("""
                {"animation_length":2,"bones":{"head":{"position":{
                  "0":[0,0,0],"1":{"pre":["q.speed",0,0],"post":["q.speed * 3",0,0]}}}}}
                """).playback();
        assertEquals(2F, playback.sample(.5F, Map.of("speed", 4F)).get("head").position().x());
        assertEquals(15F, playback.sample(1F, Map.of("speed", 5F)).get("head").position().x());
    }

    @Test
    void interpolatesIncomingPreAndOutgoingPostWithAnExactDiscontinuity() throws Exception {
        final var playback =
                animation(
                                """
                                {"animation_length":2,"bones":{"head":{"position":{
                                  "0":[0,0,0],"1":{"pre":[2,4,6],"post":[10,20,30]},"2":[12,24,36]
                                }}}}
                                """)
                        .playback();
        assertEquals(
                new BedrockBoneAnimation.Vector(1, 2, 3),
                playback.sample(.5F, Map.of()).get("head").position());
        assertEquals(
                new BedrockBoneAnimation.Vector(10, 20, 30),
                playback.sample(1, Map.of()).get("head").position());
        assertEquals(
                new BedrockBoneAnimation.Vector(11, 22, 33),
                playback.sample(1.5F, Map.of()).get("head").position());
    }

    @Test
    void exposesTheKeyframeSegmentFractionToKeyframeExpressions() throws Exception {
        final var playback =
                animation(
                                """
                                {"animation_length":2,"bones":{"head":{"position":{
                                  "0":{"post":["q.key_frame_lerp_time * 10",0,0]},"2":{"pre":["q.key_frame_lerp_time * 10",0,0]}
                                }}}}
                                """)
                        .playback();
        // Both ends read the same fraction, so the interpolated value equals it times 10.
        assertEquals(2.5F, playback.sample(.5F, Map.of()).get("head").position().x(), 1.0E-5F);
    }

    @Test
    void composesRotationListsInOrderLikeTheNativeSquid() throws Exception {
        final var playback =
                animation(
                                """
                                {"loop":true,"bones":{"body":{"rotation":[{"y":"180.0 - this"},{"x":30},{"y":45}]}}}
                                """)
                        .playback();
        final var rotation = playback.sample(0, Map.of()).get("body").rotation();
        final var euler = new Matrix3f().rotateZYX((float) Math.toRadians(rotation.z()),
                (float) Math.toRadians(rotation.y()), (float) Math.toRadians(rotation.x()));
        final var steps = new Matrix3f().rotateY((float) Math.toRadians(180)).rotateX((float) Math.toRadians(30))
                .rotateY((float) Math.toRadians(45));
        assertTrue(euler.equals(steps, 1.0E-5F), "the Euler angles reproduce the ordered steps");
    }

    @Test
    void samplesSplineControlPointsAndScaleWithoutExtendingThePlaybackLength() throws Exception {
        final var playback =
                animation(
                                """
                                {"animation_length":2,"bones":{"body":{"position":{
                                  "0":{"post":[8,0,0],"lerp_mode":"catmullrom"},"1":[0,0,0],
                                  "2":{"post":[8,0,0],"lerp_mode":"catmullrom"},"3":[8,0,0]
                                },"scale":2}}}
                                """)
                        .playback();
        assertEquals(3, playback.sample(.5F, Map.of()).get("body").position().x());
        assertEquals(0, playback.sample(1.5F, Map.of()).get("body").position().x());
        assertEquals(
                new BedrockBoneAnimation.Vector(2, 2, 2),
                playback.sample(2, Map.of()).get("body").scale());
    }

    @Test
    void splineControlsUseCompiledConstantsAndIgnoreRuntimeQueries() throws Exception {
        final var playback = animation("""
                {"animation_length":2,"bones":{"head":{
                  "position":{"0":{"post":[0,0,0],"lerp_mode":"catmullrom"},
                              "1":["math.sin(30) * 16",0,0],"2":[0,0,0]},
                  "rotation":{"0":{"post":[0,0,0],"lerp_mode":"catmullrom"},
                              "1":["q.speed",0,0],"2":[0,0,0]}
                }}}
                """).playback();
        final var head = playback.sample(.5F, Map.of("speed", 8F)).get("head");
        assertEquals(5, head.position().x(), 0.0001F);
        assertEquals(0, head.rotation().x());
    }

    @Test
    void keepsVariablesActorLocalAndExposesAnimationTimeQueries() throws Exception {
        final var definition =
                animation(
                        """
                        {"animation_length":5,"anim_time_update":"q.anim_time + q.delta_time * 2", "bones":{
                          "head":{"position":["v.calls = (v.calls ?? 0) + 1; return v.calls;","q.anim_time","q.custom"]}
                        }}
                        """);
        final var first = definition.playback();
        assertEquals(
                new BedrockBoneAnimation.Vector(1, 1, 7),
                first.sample(.5F, Map.of("custom", 7F)).get("head").position());
        assertEquals(
                new BedrockBoneAnimation.Vector(2, 2, 0),
                first.sample(1, Map.of()).get("head").position());
        assertEquals(1, definition.playback().sample(1, Map.of()).get("head").position().x());
    }

    @Test
    void wrapsLoopsAndBlendsScaleFromOne() throws Exception {
        final var playback =
                animation(
                                """
                                {"loop":true,"animation_length":2,"blend_weight":0.5,
                                 "bones":{"head":{"rotation":["q.anim_time * 90",0,0],"scale":3}}}
                                """)
                        .playback();
        final var transform = playback.sample(2.5F, Map.of()).get("head");
        assertEquals(22.5F, transform.rotation().x());
        assertEquals(new BedrockBoneAnimation.Vector(2, 2, 2), transform.scale());
    }

    @Test
    void waitsForTheInitialDelayAndRetainsOnlyAnOvershootingFramesRemainder() throws Exception {
        final var definition =
                animation(
                        """
                        {"animation_length":2,"start_delay":"v.starts=(v.starts??0)+1;return 0.75;",
                         "bones":{"head":{"position":["q.anim_time","v.starts","q.delta_time"]}}}
                        """);
        final var player = definition.playback();
        assertTrue(player.sample(0, Map.of()).isEmpty());
        assertTrue(player.sample(0.5F, Map.of()).isEmpty());
        assertFalse(player.completed());
        assertEquals(new BedrockBoneAnimation.Vector(0.25F, 1, 0.25F),
                player.sample(1, Map.of()).get("head").position());
        assertEquals(new BedrockBoneAnimation.Vector(0.5F, 1, 0.25F),
                player.sample(1.25F, Map.of()).get("head").position());
        assertEquals(1, definition.playback().sample(1, Map.of()).get("head").position().y());
    }

    @Test
    void preservesNativeExactDelayAndLoopBoundariesAndPersistentCompletion() throws Exception {
        final var player =
                animation(
                                """
                                {"loop":true,"animation_length":1,"start_delay":0.5,
                                 "loop_delay":"v.loops=(v.loops??0)+1;return 0.5;",
                                 "bones":{"head":{"position":["q.anim_time","v.loops??0","q.delta_time"]}}}
                                """)
                        .playback();
        assertTrue(player.sample(0, Map.of()).isEmpty());
        assertEquals(new BedrockBoneAnimation.Vector(0.5F, 0, 0.5F),
                player.sample(0.5F, Map.of()).get("head").position());
        assertEquals(new BedrockBoneAnimation.Vector(1, 1, 0.5F),
                player.sample(1, Map.of()).get("head").position());
        assertTrue(player.completed());
        assertFalse(player.stopped());
        assertTrue(player.sample(1.25F, Map.of()).isEmpty());
        final var restarted = player.sample(1.75F, Map.of()).get("head").position();
        assertEquals(0.25F, restarted.x());
        assertEquals(2, restarted.y());
        assertEquals(0.25F, restarted.z());
        assertTrue(player.sample(2, Map.of()).isEmpty());
        assertEquals(3, player.sample(2.5F, Map.of()).get("head").position().y());
    }

    @Test
    void usesTheWrappedClockForMolangAndDoesNotAdvanceRepeatedRenderPasses() throws Exception {
        final var player =
                animation(
                                """
                                {"loop":true,"animation_length":1,"anim_time_update":"q.anim_time+q.delta_time*2",
                                 "bones":{"head":{"position":["q.anim_time","v.frames=(v.frames??0)+1;return v.frames;",0]}}}
                                """)
                        .playback();
        assertEquals(0.5F, player.sample(0.25F, Map.of()).get("head").position().x());
        final var boundary = player.sample(0.5F, Map.of());
        assertEquals(1, boundary.get("head").position().x());
        assertSame(boundary, player.sample(0.5F, Map.of()));
        assertEquals(new BedrockBoneAnimation.Vector(0.5F, 3, 0),
                player.sample(0.75F, Map.of()).get("head").position());
        assertEquals(1, player.sample(1, Map.of()).get("head").position().x());
    }

    @Test
    void freezesTheClockAndDelayWhileTheTrackHasNoBlendWeight() throws Exception {
        final var player =
                animation(
                                """
                                {"animation_length":2,"blend_weight":"q.enabled","start_delay":0.25,
                                 "bones":{"head":{"position":["q.anim_time",0,0]}}}
                                """)
                        .playback();
        assertTrue(player.sample(1, Map.of()).isEmpty());
        assertTrue(player.sample(1.125F, Map.of("enabled", 1)).isEmpty());
        assertTrue(player.sample(2, Map.of()).isEmpty());
        assertEquals(0.125F, player.sample(2.25F, Map.of("enabled", 1))
                .get("head").position().x());
    }

    @Test
    void stopsAfterTheFinalFrameButKeepsHeldTracksAndReevaluatesDelaysOnRestart() throws Exception {
        final var player =
                animation(
                                """
                                {"animation_length":1,"start_delay":"v.starts=(v.starts??0)+1;return 0.25;",
                                 "bones":{"head":{"position":["q.anim_time","v.starts",0]}}}
                                """)
                        .playback();
        assertEquals(1, player.sample(1.25F, Map.of()).get("head").position().x());
        assertTrue(player.completed());
        assertFalse(player.stopped());
        assertTrue(player.sample(1.5F, Map.of()).isEmpty());
        assertTrue(player.stopped());
        assertTrue(player.sample(0, Map.of()).isEmpty());
        assertFalse(player.completed());
        assertFalse(player.stopped());
        assertEquals(2, player.sample(0.5F, Map.of()).get("head").position().y());
        final var held =
                animation(
                                """
                                {"loop":"hold_on_last_frame","animation_length":1,
                                 "bones":{"head":{"position":["q.anim_time",0,0]}}}
                                """)
                        .playback();
        assertEquals(1, held.sample(2, Map.of()).get("head").position().x());
        assertTrue(held.completed());
        assertFalse(held.stopped());
        assertEquals(1, held.sample(3, Map.of()).get("head").position().x());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_ANIMATION_CLOCK_RESULT", matches = ".+")
    void matchesIndependentTargetGameClockExecution() throws Exception {
        final var cases = JsonParser.parseString(Files.readString(
                Path.of(System.getenv("STACKANVIL_ANIMATION_CLOCK_RESULT")))).getAsJsonArray();
        for (final var element : cases) {
            final var data = element.getAsJsonObject();
            final var config = data.getAsJsonObject("config");
            final var source =
                    JsonParser.parseString(
                                    """
                                    {"animation_length":1,"bones":{"head":{"position":["q.anim_time","v.starts","v.loops??0"]}}}
                                    """)
                            .getAsJsonObject();
            source.addProperty("start_delay", "v.starts=(v.starts??0)+1;return "
                    + (config.has("start") ? config.get("start").getAsFloat() : 0) + ";");
            source.addProperty("loop_delay", "v.loops=(v.loops??0)+1;return "
                    + (config.has("loop_delay") ? config.get("loop_delay").getAsFloat() : 0) + ";");
            source.addProperty("anim_time_update", "q.anim_time+q.delta_time*"
                    + (config.has("speed") ? config.get("speed").getAsFloat() : 1));
            final int mode = config.has("loop") ? config.get("loop").getAsInt() : 0;
            if (mode == 2) {
                source.addProperty("loop", "hold_on_last_frame");
            } else {
                source.addProperty("loop", mode == 1);
            }
            final var player = BedrockBoneAnimation.parse(source).playback();
            float elapsed = 0;
            for (final var frame : data.getAsJsonArray("steps")) {
                final var expected = frame.getAsJsonObject();
                elapsed += expected.get("delta").getAsFloat();
                final var pose = player.sample(elapsed, Map.of());
                assertEquals(expected.get("completed").getAsInt() == 1, player.completed());
                assertEquals(expected.get("sampled").getAsBoolean(), !pose.isEmpty());
                if (pose.isEmpty()) {
                    continue;
                }
                final var position = pose.get("head").position();
                assertEquals(expected.get("clock").getAsFloat(), position.x(), 0.000001F);
                final var calls = expected.getAsJsonObject("calls");
                assertEquals(calls.get("start").getAsInt(), position.y());
                assertEquals(calls.get("loop").getAsInt(), position.z());
            }
        }
    }

    @Test
    void preservesNativeLoopCountsAndBoundsNestedExecution() throws Exception {
        final var definition =
                animation(
                        """
                        {"bones":{"head":{"position":[
                          "v.n=0;loop(1025,{v.n=v.n+1;});return v.n;",
                          "loop(1024,{loop(1024,{v.n=v.n+1;});});return v.n;",
                          "1/0"
                        ]}}}
                        """);
        assertTimeoutPreemptively(
                Duration.ofSeconds(2),
                () -> {
                    assertEquals(
                            new BedrockBoneAnimation.Vector(1025, 0, 0),
                            definition.playback().sample(0, Map.of()).get("head").position());
                });
    }

    @Test
    void sortsTimelineScriptsStablyAndRunsThemAfterBonesInTheCurrentFrameContext()
            throws Exception {
        final var molang = new BedrockMolang();
        final var definition =
                animation(
                        """
                        {"timeline":{"0.75":"v.order=v.order*10+4;",
                           "0":["v.order=1;return 0;","v.order=v.order*10+2;"],
                           "0.0":"v.order=v.order*10+3;",
                           "2":"v.event_time=q.anim_time;v.event_delta=q.delta_time;"},
                         "bones":{"head":{"position":["v.order??0","v.event_time??0","v.event_delta??0"]}}}
                        """);
        assertEquals(2, definition.length());
        final var player = definition.playback(molang);
        assertEquals(
                new BedrockBoneAnimation.Vector(0, 0, 0),
                player.sample(0, Map.of()).get("head").position());
        assertEquals(123, player.sample(0.5F, Map.of()).get("head").position().x());
        assertEquals(123, player.sample(0.75F, Map.of()).get("head").position().x());
        assertEquals(1234, player.sample(2, Map.of()).get("head").position().x());
        assertEquals(
                2,
                molang.evaluate(
                        BedrockMolang.Program.parse(JsonParser.parseString("\"v.event_time\""), 0),
                        0));
        assertEquals(
                1.25F,
                molang.evaluate(
                        BedrockMolang.Program.parse(JsonParser.parseString("\"v.event_delta\""), 0),
                        0));
    }

    @Test
    void resetsTheTimelineCursorOnReplayAndRunsEventOnlyAnimations() throws Exception {
        final var molang = new BedrockMolang();
        final var player =
                animation(
                                """
                                {"timeline":{"0":"v.starts=(v.starts??0)+1;",
                                   "1":"v.ends=(v.ends??0)+1;"}}
                                """)
                        .playback(molang);
        final var starts = BedrockMolang.Program.parse(JsonParser.parseString("\"v.starts\""), 0);
        final var ends = BedrockMolang.Program.parse(JsonParser.parseString("\"v.ends??0\""), 0);
        assertTrue(player.sample(0, Map.of()).isEmpty());
        assertEquals(1, molang.evaluate(starts, 0));
        player.sample(0, Map.of());
        assertEquals(1, molang.evaluate(starts, 0));
        player.sample(1, Map.of());
        assertEquals(1, molang.evaluate(ends, 0));
        player.sample(2, Map.of());
        assertTrue(player.stopped());
        player.sample(0, Map.of());
        assertFalse(player.completed());
        assertEquals(2, molang.evaluate(starts, 0));
        assertEquals(1, molang.evaluate(ends, 0));
    }

    @Test
    void retainsThePoseAndLaterTimelineScriptsAfterAnInvalidExpression() throws Exception {
        final var playback =
                animation(
                                """
                                {"animation_length":1,"loop":"hold_on_last_frame",
                                 "timeline":{"0":["v.height=8;","mm:Pet_Step_SFX;","v.height=32;"],
                                             "0.1":"v.height=48;"},
                                 "bones":{"root":{"position":[0,"v.height??0",0]}}}
                                """)
                        .playback();
        assertEquals(0, playback.sample(0, Map.of()).get("root").position().y());
        assertEquals(32, playback.sample(0.1F, Map.of()).get("root").position().y());
        assertEquals(48, playback.sample(0.2F, Map.of()).get("root").position().y());
        assertEquals(48, playback.sample(2, Map.of()).get("root").position().y());
    }

    @Test
    void rejectsInvalidAndOversizedTimelinesBeforePlayback() {
        for (final String timeline
                : new String[] {
                    "[]", "{\"NaN\":\"v.a=1;\"}", "{\"-1\":\"v.a=1;\"}",
                    "{\"601\":\"v.a=1;\"}", "{\"0\":null}", "{\"0\":[1]}",
                    "{\"0\":{\"event\":\"attack\"}}"
                }) {
            assertThrows(IOException.class, () -> animation("{\"timeline\":" + timeline + "}"));
        }
        final var source = new JsonObject();
        final var timeline = new JsonObject();
        final var scripts = new JsonArray();
        for (int i = 0; i < 4097; i++) {
            scripts.add("v.a=1;");
        }
        timeline.add("0", scripts);
        source.add("timeline", timeline);
        assertThrows(IOException.class, () -> BedrockBoneAnimation.parse(source));
        timeline.addProperty("0", "v.a=1;".repeat(600));
        assertThrows(IOException.class, () -> BedrockBoneAnimation.parse(source));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_ANIMATION_TIMELINE_RESULT", matches = ".+")
    void matchesIndependentTargetGameTimelineNormalizationAndPlayback() throws Exception {
        final var cases =
                JsonParser.parseString(
                                Files.readString(
                                        Path.of(
                                                System.getenv(
                                                        "STACKANVIL_ANIMATION_TIMELINE_RESULT"))))
                        .getAsJsonArray();
        for (final var element : cases) {
            final var data = element.getAsJsonObject();
            final var config = data.getAsJsonObject("config");
            final var source =
                    JsonParser.parseString(
                                    """
                                    {"animation_length":1,"bones":{"head":{"position":["v.events??0","q.anim_time",0]}}}
                                    """)
                            .getAsJsonObject();
            for (final String field : new String[] {"start_delay", "loop_delay"}) {
                final String key = field.equals("start_delay") ? "start" : field;
                source.addProperty(field, config.has(key) ? config.get(key).getAsFloat() : 0);
            }
            source.addProperty(
                    "blend_weight", config.has("weight") ? config.get("weight").getAsFloat() : 1);
            source.addProperty(
                    "anim_time_update",
                    "q.override ? q.clock : q.anim_time+q.delta_time*"
                            + (config.has("speed") ? config.get("speed").getAsFloat() : 1));
            final int mode = config.has("loop") ? config.get("loop").getAsInt() : 0;
            if (mode == 2) {
                source.addProperty("loop", "hold_on_last_frame");
            } else {
                source.addProperty("loop", mode == 1);
            }
            final var timeline = new JsonObject();
            final var entries = data.getAsJsonArray("entries");
            for (int i = 0; i < entries.size(); i++) {
                final String key = Float.toString(entries.get(i).getAsFloat());
                if (!timeline.has(key)) {
                    timeline.add(key, new JsonArray());
                }
                timeline.getAsJsonArray(key)
                        .add(
                                "v.events=math.mod((v.events??0)*10+"
                                        + (i + 1)
                                        + ",30000);v.event_time=q.anim_time;v.event_delta=q.delta_time;");
            }
            source.add("timeline", timeline);
            final var molang = new BedrockMolang();
            final var player = BedrockBoneAnimation.parse(source).playback(molang);
            final var count =
                    BedrockMolang.Program.parse(JsonParser.parseString("\"v.events??0\""), 0);
            final var eventTime =
                    BedrockMolang.Program.parse(JsonParser.parseString("\"v.event_time??0\""), 0);
            final var eventDelta =
                    BedrockMolang.Program.parse(JsonParser.parseString("\"v.event_delta??0\""), 0);
            float elapsed = 0;
            float previous = Float.NaN;
            for (final var frame : data.getAsJsonArray("steps")) {
                final var expected = frame.getAsJsonObject();
                elapsed += expected.get("delta").getAsFloat();
                final var override = expected.get("clock_override");
                final var pose =
                        player.sample(
                                elapsed,
                                override.isJsonNull()
                                        ? Map.of()
                                        : Map.of("override", 1F, "clock", override.getAsFloat()));
                assertEquals(expected.get("value").getAsInt(), molang.evaluate(count, 0));
                assertEquals(expected.get("completed").getAsInt() == 1, player.completed());
                assertEquals(expected.get("sampled").getAsBoolean(), !pose.isEmpty());
                // Repeated Java render passes retain their already sampled pose.
                if (!pose.isEmpty() && elapsed != previous) {
                    assertEquals(
                            expected.get("pose_events").getAsInt(),
                            pose.get("head").position().x());
                    assertEquals(
                            expected.get("clock").getAsFloat(),
                            pose.get("head").position().y(),
                            0.000001F);
                }
                final var events = expected.getAsJsonArray("events");
                if (!events.isEmpty()) {
                    final var last = events.get(events.size() - 1).getAsJsonObject();
                    assertEquals(
                            last.get("clock").getAsFloat(),
                            molang.evaluate(eventTime, 0),
                            0.000001F);
                    assertEquals(
                            last.get("delta").getAsFloat(),
                            molang.evaluate(eventDelta, 0),
                            0.000001F);
                }
                previous = elapsed;
            }
        }
    }

    @Test
    void rejectsAmbiguousKeysAndInvalidPrograms() {
        assertThrows(
                IOException.class,
                () ->
                        animation(
                                """
                                {"bones":{"head":{"rotation":{"0":[0,0,0],"0.0":[1,2,3]}}}}
                                """));
        assertThrows(
                IOException.class,
                () ->
                        animation(
                                """
                                {"bones":{"head":{"rotation":"q.anim_time + )"}}}
                                """));
    }

}
