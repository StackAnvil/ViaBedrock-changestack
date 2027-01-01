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

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;
import net.raphimc.viabedrock.protocol.model.ItemAnimationData;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class BedrockActorAnimationTest {

    private static JsonObject json(final String value) {
        return JsonParser.parseString(value).getAsJsonObject();
    }

    @Test
    void appliesEquippedParentSetupAfterEveryOwnerResetAndRemovesItOnUnequip() throws IOException {
        final var actor = BedrockActorAnimation.read(json("""
            {"animations":{"pose":"animation.pose"},"scripts":{"pre_animation":["v.layer=1;"],"animate":["pose"]}}
            """), Map.of(), json("""
            {"animation.pose":{"loop":true,"bones":{"head":{"position":["v.layer",0,0]}}}}
            """), new JsonObject(), "1.10.0").playback();
        final var frame = new BedrockActorAnimation.Frame(Map.of(), Map.of());
        final var equipped = frame.withParentSetup(List.of(new BedrockActorAnimation.ParentSetup(
                List.of("v.layer = context.layer;"), Map.of("layer", 7))));
        assertEquals(7F, actor.sample(0, equipped).get("head").position().x());
        assertEquals(7F, actor.sample(1, equipped).get("head").position().x());
        assertEquals(1F, actor.sample(2, frame).get("head").position().x());
    }

    @Test
    void recoversMissingBoneQueriesWithoutResettingPlaybackOrMolangDefaults() throws IOException {
        final var graph = BedrockActorAnimation.read(json("""
            {"animations":{"pose":"animation.pose"},"scripts":{"animate":["pose"]}}
            """), Map.of(), json("""
            {"animation.pose":{"animation_length":2,"loop":true,"bones":{"head":{"position":["q.unavailable",0,0],"rotation":[0,0,"q.anim_time*10"]}}}}
            """), new JsonObject(), "1.10.0");
        final var supported = graph.playback();
        assertEquals(8F, supported.sample(0, new BedrockActorAnimation.Frame(Map.of("unavailable", 8F), Map.of())).get("head").position().x());
        assertTrue(supported.hasCompleteQueries());
        final var unsupported = graph.playback();
        assertEquals(0F, unsupported.sample(0, new BedrockActorAnimation.Frame(Map.of(), Map.of())).get("head").position().x());
        assertFalse(unsupported.hasCompleteQueries());
        assertTrue(supported.hasCompleteQueries());
        assertTrue(unsupported.fork().hasCompleteQueries());
        unsupported.sample(.5F, new BedrockActorAnimation.Frame(Map.of(), Map.of()));
        assertFalse(unsupported.hasCompleteQueries());
        final var resumed = unsupported.sample(1.25F, new BedrockActorAnimation.Frame(Map.of("unavailable", 14F), Map.of()));
        assertTrue(unsupported.hasCompleteQueries());
        assertEquals(14F, resumed.get("head").position().x());
        assertEquals(12.5F, resumed.get("head").rotation().z());
    }

    @Test
    void retainsEffectBindingsWithoutAnimationOrScriptSections() throws IOException {
        for (final boolean animations : List.of(false, true)) {
            for (final boolean scripts : List.of(false, true)) {
                final var entity = json("""
                        {"sound_effects":{"clang":"emote.clang"},
                         "particle_effects":{"spark":"test:spark"}}
                        """);
                if (animations) {
                    entity.add("animations", new JsonObject());
                }
                if (scripts) {
                    entity.add("scripts", new JsonObject());
                }
                final var playback = BedrockActorAnimation.read(entity, Map.of(),
                        new JsonObject(), new JsonObject(), "1.10.0").playback();
                assertTrue(playback.sample(1, new BedrockActorAnimation.Frame(Map.of(), Map.of())).isEmpty());
                final var sound = new BedrockAnimationSound(0, "clang", "hand");
                final var resolvedSound = playback.soundCue(sound);
                assertEquals(entity.getAsJsonObject("sound_effects").get(sound.effect()).getAsString(),
                        resolvedSound.event());
                assertEquals(sound.locator(), resolvedSound.locator());
                final var particle = new BedrockAnimationParticle(0, "spark", "head", false,
                        BedrockMolang.Program.parse(null, 0));
                final var resolvedParticle = playback.particleCue(
                        new BedrockAnimationParticle.Cue(particle, new BedrockMolang()));
                assertEquals(entity.getAsJsonObject("particle_effects").get(particle.effect()).getAsString(),
                        resolvedParticle.event());
                assertEquals(particle.locator(), resolvedParticle.locator());
                assertEquals(particle.attached(), resolvedParticle.attached());
                assertNull(playback.soundCue(new BedrockAnimationSound(0, "unknown", "")));
            }
        }
    }

    @Test
    void resolvesAnimationOverridesWithoutAnEntityAliasSection() throws IOException {
        final var graph = BedrockActorAnimation.read(
                json("{\"scripts\":{\"animate\":[\"root\"]}}"),
                Map.of("root", "animation.root"),
                json("{\"animation.root\":{\"bones\":{\"head\":{\"position\":[2,0,0]}}}}"),
                new JsonObject(), "1.10.0");
        final var pose = graph.playback().sample(0, new BedrockActorAnimation.Frame(Map.of(), Map.of()));
        assertEquals(2, pose.get("head").position().x());
    }

    @Test
    void evaluatesLongScriptFragmentsWithinTheAggregateBudget() throws IOException {
        final var molang = new BedrockMolang();
        final var script = BedrockMolang.Program.script(List.of(
                "v.counter=0;" + "v.counter=v.counter+1;".repeat(240),
                "return v.counter;"));
        assertEquals(240, molang.value(script).getAsNumber());
        assertThrows(IOException.class, () -> BedrockMolang.Program.script(List.of(" ".repeat(65537))));
        assertThrows(IOException.class, () -> BedrockMolang.Program.script(List.of(" ".repeat(32769), " ".repeat(32769))));
    }

    @Test
    void sharesVariablesAcrossOrderedAnimationsAndKeepsActorStateIndependent() throws IOException {
        final var graph =
                BedrockActorAnimation.read(
                        json(
                                """
                                {"animations":{"a":"animation.a","b":"animation.b"},"scripts":{
                                  "initialize":["variable.counter=0;"], "pre_animation":["variable.counter=variable.counter+1;"],"animate":["a",{"b":0.5}]}}
                                """),
                        Map.of(),
                        json(
                                """
                                {"animation.a":{"loop":true,"bones":{"arm":{"rotation":["variable.counter",0,0],"position":[1,0,0]}}},
                                 "animation.b":{"loop":true,"bones":{"arm":{"rotation":[2,0,0],"position":[0,3,0]}}}}
                                """),
                        new JsonObject(),
                        "1.10.0");
        final var frame = new BedrockActorAnimation.Frame(Map.of(), Map.of());
        final var actor = graph.playback();
        final var first = actor.sample(0, frame).get("arm");
        assertEquals(new BedrockBoneAnimation.Vector(1, 1.5F, 0), first.position());
        assertEquals(2, first.rotation().x());
        assertEquals(3, actor.sample(0.5F, frame).get("arm").rotation().x());
        assertEquals(2, graph.playback().sample(0, frame).get("arm").rotation().x());
    }

    @Test
    void evaluatesEveryWeightedAnimationInGroupedRootAndControllerReferences() throws IOException {
        final var graph = BedrockActorAnimation.read(json("""
                {"animations":{"root":"controller.animation.root","a":"animation.a",
                  "b":"animation.b","extra":"animation.extra"},
                 "scripts":{"animate":[{"root":1,"extra":0.25}]}}
                """), Map.of(), json("""
                {"animation.a":{"loop":true,"bones":{"arm":{"position":[4,0,0]}}},
                 "animation.b":{"loop":true,"bones":{"arm":{"position":[0,12,0]}}},
                 "animation.extra":{"loop":true,"bones":{"arm":{"position":[0,0,8]}}}}
                """), json("""
                {"controller.animation.root":{"states":{"default":{"animations":[
                  {"a":"query.is_baby ? 0 : 0.5","b":"query.is_baby ? 1 : 0.25"}]}}}}
                """), "1.10.0");
        final var actor = graph.playback();
        final var adult = actor.sample(0, new BedrockActorAnimation.Frame(Map.of("is_baby", false), Map.of()));
        final var baby = actor.sample(.05F, new BedrockActorAnimation.Frame(Map.of("is_baby", true), Map.of()));
        assertEquals(new BedrockBoneAnimation.Vector(2, 3, 2), adult.get("arm").position());
        assertEquals(new BedrockBoneAnimation.Vector(0, 12, 2), baby.get("arm").position());
    }

    @Test
    void evaluatesChannelThisAgainstEarlierWeightedTracksWithoutInheritingMissingChannels()
            throws IOException {
        final var actor =
                BedrockActorAnimation.read(
                                json(
                                        """
                                        {"animations":{"base":"animation.base","relative":"animation.relative"},
                                         "scripts":{"animate":["base",{"relative":0.5}]}}
                                        """),
                                Map.of(),
                                json(
                                        """
                                        {"animation.base":{"loop":true,"bones":{"arm":{
                                          "position":[2,4,6],"rotation":[10,20,30],"scale":[2,3,4]}}},
                                         "animation.relative":{"loop":true,"bones":{"arm":{
                                          "position":["-this",0,0],"rotation":["-60-this",0,0],
                                          "scale":["1/this",1,1]}}}}
                                        """),
                                new JsonObject(),
                                "1.10.0")
                        .playback();
        final var frame = new BedrockActorAnimation.Frame(Map.of(), Map.of());
        for (final float time : new float[] {0, 0.1F}) {
            final var arm = actor.sample(time, frame).get("arm");
            assertEquals(new BedrockBoneAnimation.Vector(1, 4, 6), arm.position());
            assertEquals(new BedrockBoneAnimation.Vector(-25, 20, 30), arm.rotation());
            assertEquals(new BedrockBoneAnimation.Vector(1.5F, 3, 4), arm.scale());
        }
    }

    @Test
    void usesStringQueriesTransitionOrderNestedControllersAndEmptyOverrides() throws IOException {
        final var graph =
                BedrockActorAnimation.read(
                        json(
                                """
                                {"animations":{"root":"controller.animation.root","child":"controller.animation.child","idle":"animation.idle","selected":"animation.selected","removed":"animation.missing"},
                                 "scripts":{"animate":["root"]}}
                                """),
                        Map.of("removed", ""),
                        json(
                                """
                                {"animation.idle":{"loop":true,"bones":{"arm":{"rotation":1}}},"animation.selected":{"loop":true,"bones":{"arm":{"rotation":9}}}}
                                """),
                        json(
                                """
                                {"controller.animation.root":{"initial_state":"idle","states":{
                                   "idle":{"animations":["idle"],"transitions":[{"first":"query.get_equipped_item_name == 'bow'"},{"second":"query.enabled"}]},
                                   "first":{"animations":["child","removed"]},"second":{"animations":["idle"]}}},
                                 "controller.animation.child":{"initial_state":"default","states":{"default":{"animations":[{"selected":"query.get_equipped_item_name('off_hand') != 'bow'"}]}}}}
                                """),
                        "1.10.0");
        final BedrockActorAnimation.Query items = arguments -> arguments.isEmpty() ? "bow" : "map";
        final var selected = graph.playback();
        selected.sample(0, new BedrockActorAnimation.Frame(Map.of(), Map.of()));
        assertEquals(
                9,
                selected.sample(
                                0.1F,
                                new BedrockActorAnimation.Frame(
                                        Map.of("get_equipped_item_name", items, "enabled", 1F),
                                        Map.of()))
                        .get("arm")
                        .rotation()
                        .x());
        assertEquals(
                1,
                graph.playback()
                        .sample(
                                0,
                                new BedrockActorAnimation.Frame(
                                        Map.of("get_equipped_item_name", "map", "enabled", 1F),
                                        Map.of()))
                        .get("arm")
                        .rotation()
                        .x());
    }

    @Test
    void sharesTimelineWritesWithLaterTracksAndControllerTransitions() throws IOException {
        final var graph =
                BedrockActorAnimation.read(
                        json(
                                """
                                {"animations":{"writer":"animation.writer","root":"controller.animation.root",
                                   "before":"animation.before","after":"animation.after"},
                                 "scripts":{"animate":["writer","root"]}}
                                """),
                        Map.of(),
                        json(
                                """
                                {"animation.writer":{"animation_length":2,"timeline":{"0.5":"v.ready=1;"}},
                                 "animation.before":{"loop":true,"bones":{"head":{"position":["v.ready??0",0,0]}}},
                                 "animation.after":{"loop":true,"bones":{"head":{"position":[2,0,0]}}}}
                                """),
                        json(
                                """
                                {"controller.animation.root":{"states":{
                                   "default":{"animations":["before"],"transitions":[{"ready":"v.ready"}]},
                                   "ready":{"animations":["after"]}}}}
                                """),
                        "1.10.0");
        final var actor = graph.playback();
        final var frame = new BedrockActorAnimation.Frame(Map.of(), Map.of());
        assertEquals(0, actor.sample(0, frame).get("head").position().x());
        assertEquals(2, actor.sample(0.5F, frame).get("head").position().x());
        assertEquals(2, actor.sample(1, frame).get("head").position().x());
        assertEquals(0, graph.playback().sample(0, frame).get("head").position().x());
    }

    @Test
    void restartsClocksWhenTheStateReentersAndEvaluatesEntryExitScripts() throws IOException {
        final var graph =
                BedrockActorAnimation.read(
                        json(
                                """
                                {"animations":{"root":"controller.animation.root","move":"animation.move"},"scripts":{"initialize":["variable.count=0;"],"animate":["root"]}}
                                """),
                        Map.of(),
                        json(
                                """
                                {"animation.move":{"animation_length":2,"bones":{"arm":{"rotation":{"0":[0,0,0],"2":[20,0,0]},"position":["variable.count",0,0]}}}}
                                """),
                        json(
                                """
                                {"controller.animation.root":{"initial_state":"on","states":{"on":{"on_entry":["variable.count=variable.count+1;"],"on_exit":["variable.count=variable.count+10;"],
                                 "animations":["move"],"transitions":[{"off":"!query.enabled"}]},"off":{"transitions":[{"on":"query.enabled"}]}}}}
                                """),
                        "1.10.0");
        final var actor = graph.playback();
        final var on = new BedrockActorAnimation.Frame(Map.of("enabled", 1F), Map.of());
        assertEquals(0, actor.sample(0, on).get("arm").rotation().x());
        assertEquals(5, actor.sample(0.5F, on).get("arm").rotation().x());
        assertTrue(actor.sample(1, new BedrockActorAnimation.Frame(Map.of(), Map.of())).isEmpty());
        final var restarted = actor.sample(1.5F, on).get("arm");
        assertEquals(5, restarted.rotation().x());
        assertEquals(12, restarted.position().x());
    }

    @Test
    void aMissingInitialStateStartsInTheAlphabeticallyFirstStateLikeNative() throws IOException {
        // Dedicated Server 1.26.66.1 starts such a controller in state 0, the alphabetically first name, rather than
        // the first one in the file. The Hive's bux_store controller has neither initial_state nor a default state.
        final var graph =
                BedrockActorAnimation.read(
                        json(
                                """
                                {"animations":{"root":"controller.animation.root","zeta":"animation.zeta","alpha":"animation.alpha"},"scripts":{"animate":["root"]}}
                                """),
                        Map.of(),
                        json(
                                """
                                {"animation.zeta":{"loop":true,"bones":{"arm":{"rotation":[30,0,0]}}},
                                 "animation.alpha":{"loop":true,"bones":{"arm":{"rotation":[10,0,0]}}}}
                                """),
                        json(
                                """
                                {"controller.animation.root":{"states":{"zeta":{"animations":["zeta"]},"alpha":{"animations":["alpha"]}}}}
                                """),
                        "1.10.0");
        assertEquals(10, graph.playback().sample(0, new BedrockActorAnimation.Frame(Map.of(), Map.of())).get("arm").rotation().x());
    }

    @Test
    void readsTheNestedControllerWeightAgainBeforeApplyingItsTracks() throws IOException {
        final var actor = BedrockActorAnimation.read(json("""
            {"animations":{"root":"controller.animation.root","child":"controller.animation.child","arm":"animation.arm"},
             "scripts":{"pre_animation":["v.n=0;"],"animate":[{"root":"0.5"}]}}
            """), Map.of(), json("""
            {"animation.arm":{"loop":true,"bones":{"arm":{"rotation":[16,0,0]}}}}
            """), json("""
            {"controller.animation.root":{"states":{"default":{"animations":[{"child":"v.n=v.n+1;return v.n==1?0.25:0.5;"}]}}},
             "controller.animation.child":{"states":{"default":{"animations":["arm"]}}}}
            """), "1.21.0").playback();
        final var frame = new BedrockActorAnimation.Frame(Map.of(), Map.of());
        assertEquals(.5F, actor.sample(0, frame).get("arm").rotation().x());
        assertEquals(.5F, actor.sample(.5F, frame).get("arm").rotation().x());
    }

    @Test
    void scopesRemappedVariablesAcrossNestedControllersAndPreservesQuotedFloatSuffixes()
            throws IOException {
        final var graph =
                BedrockActorAnimation.read(
                        json(
                                """
                                {"animations":{"parent":"controller.animation.parent","child":"controller.animation.child","pose":"animation.pose","after":"animation.after"},
                                 "scripts":{"initialize":["variable.level=9;"],"animate":["parent","after"]}}
                                """),
                        Map.of(),
                        json(
                                """
                                {"animation.pose":{"loop":true,"bones":{"arm":{"rotation":["variable.level",0,0]}}},
                                 "animation.after":{"loop":true,"bones":{"body":{"rotation":["variable.level",0,"query.get_equipped_item_name == '1.0f' ? 2.0f : 0.0f"]}}}}
                                """),
                        json(
                                """
                                {"controller.animation.parent":{"states":{"default":{"variables":{"level":{"input":"query.speed","remap_curve":{"0":2,"1":6}}},"animations":["child","pose"]}}},
                                 "controller.animation.child":{"states":{"default":{"variables":{"level":{"input":3}},"animations":["pose"]}}}}
                                """),
                        "1.10.0");
        final var actor = graph.playback();
        final var frame =
                new BedrockActorAnimation.Frame(
                        Map.of("speed", 0.5F, "get_equipped_item_name", "1.0f"), Map.of());
        for (final float time : new float[] {0, 0.1F}) {
            final var pose = actor.sample(time, frame);
            assertEquals(7, pose.get("arm").rotation().x());
            assertEquals(new BedrockBoneAnimation.Vector(9, 0, 2), pose.get("body").rotation());
        }
    }

    @Test
    void keepsUnresolvedTracksInactiveWithoutCompletingControllerStates() throws IOException {
        final var entity =
                json(
                        """
                        {"animations":{"root":"controller.animation.root",
                          "missing":"animation.missing","missing_controller":"controller.animation.missing",
                          "finite":"animation.finite","observer":"animation.observer"},
                         "scripts":{"initialize":["v.stage=0; v.animation_weights=0; v.controller_weights=0;"],
                                    "animate":["root","observer"]}}
                        """);
        final var animations =
                json(
                        """
                        {"animation.finite":{"animation_length":0.25,"loop":"hold_on_last_frame",
                          "bones":{"arm":{"rotation":3}}},
                         "animation.observer":{"loop":true,"bones":{"head":{
                          "position":["v.stage",0,0],
                          "rotation":["v.animation_weights","v.controller_weights",0]}}}}
                        """);
        final var controllers =
                json(
                        """
                        {"controller.animation.root":{"states":{
                          "default":{"animations":[
                            {"missing":"v.animation_weights=v.animation_weights+1; return 1;"},
                            {"missing_controller":"v.controller_weights=v.controller_weights+1; return 1;"},"finite"],
                            "transitions":[{"all":"q.all_animations_finished"},{"any":"q.any_animation_finished"}]},
                          "any":{"on_entry":["v.stage=2;"],"animations":[
                            {"missing":"v.animation_weights=v.animation_weights+1; return 1;"},
                            {"missing_controller":"v.controller_weights=v.controller_weights+1; return 1;"}],
                            "transitions":[{"all":"q.all_animations_finished"}]},
                          "all":{"on_entry":["v.stage=1;"]}}}}
                        """);
        final var graph =
                BedrockActorAnimation.read(entity, Map.of(), animations, controllers, "1.10.0");
        final var actor = graph.playback();
        final var frame = new BedrockActorAnimation.Frame(Map.of(), Map.of());
        final var first = actor.sample(0, frame);
        assertEquals(3, first.get("arm").rotation().x());
        assertEquals(new BedrockBoneAnimation.Vector(0, 1, 0), first.get("head").rotation());
        assertEquals(0, actor.sample(0.25F, frame).get("head").position().x());
        final var any = actor.sample(0.5F, frame);
        assertEquals(2, any.get("head").position().x());
        assertEquals(new BedrockBoneAnimation.Vector(0, 3, 0), any.get("head").rotation());
        assertFalse(any.containsKey("arm"));
        assertEquals(2, actor.sample(1, frame).get("head").position().x());
        assertEquals(
                new BedrockBoneAnimation.Vector(0, 1, 0),
                actor.sample(0, frame).get("head").rotation());

        final var removed =
                BedrockActorAnimation.read(
                                entity,
                                Map.of("missing", "", "missing_controller", ""),
                                animations,
                                controllers,
                                "1.10.0")
                        .playback();
        removed.sample(0, frame);
        removed.sample(0.25F, frame);
        assertEquals(1, removed.sample(0.5F, frame).get("head").position().x());
    }

    @Test
    void rejectsCyclesAndMissingStateTargetsBeforePlayback() {
        final var entity =
                json(
                        "{\"animations\":{\"root\":\"controller.animation.root\"},\"scripts\":{\"animate\":[\"root\"]}}");
        assertThrows(
                IOException.class,
                () ->
                        BedrockActorAnimation.read(
                                entity,
                                Map.of(),
                                new JsonObject(),
                                json(
                                        "{\"controller.animation.root\":{\"states\":{\"default\":{\"animations\":[\"root\"]}}}}"),
                                "1.10.0"));
        assertThrows(
                IOException.class,
                () ->
                        BedrockActorAnimation.read(
                                entity,
                                Map.of(),
                                new JsonObject(),
                                json(
                                        "{\"controller.animation.root\":{\"states\":{\"default\":{\"transitions\":[{\"absent\":1}]}}}}"),
                                "1.10.0"));
    }

    @Test
    void suppliesSpecializedUseStatesToAuthoredAnimationTracksAndClearsThemAfterUse()
            throws Exception {
        final var actor =
                BedrockActorAnimation.read(
                                json(
                                        "{\"animations\":{\"use\":\"animation.use\"},\"scripts\":{\"animate\":[\"use\"]}}"),
                                Map.of(),
                                json(
                                        """
                                        {"animation.use":{"loop":true,"bones":{"arm":{"rotation":[
                                          "variable.is_holding_spyglass * 20",
                                          "variable.is_tooting_goat_horn * 40",
                                          "variable.is_using_brush * 60"]}}}}
                                        """),
                                new JsonObject(),
                                "1.10.0")
                        .playback();
        final var item = new BedrockItemAnimation.Item("fixture", 32, false, ItemAnimationData.EMPTY);
        float time = 0;
        for (final var action : BedrockItemAnimation.Action.values()) {
            final var variables = new BedrockItemAnimation.Use(item, item, 32, action).variables();
            final var rotation =
                    actor.sample(time, new BedrockActorAnimation.Frame(Map.of(), variables))
                            .get("arm")
                            .rotation();
            assertEquals(
                    new BedrockBoneAnimation.Vector(
                            action == BedrockItemAnimation.Action.SPYGLASS ? 20F : 0F,
                            action == BedrockItemAnimation.Action.GOAT_HORN ? 40F : 0F,
                            action == BedrockItemAnimation.Action.BRUSH ? 60F : 0F),
                    rotation);
            time += 0.1F;
        }
        final var stopped =
                new BedrockItemAnimation.Use(
                                BedrockItemAnimation.Item.EMPTY,
                                BedrockItemAnimation.Item.EMPTY,
                                0,
                                BedrockItemAnimation.Action.BRUSH)
                        .variables();
        assertEquals(
                new BedrockBoneAnimation.Vector(0, 0, 0),
                actor.sample(time, new BedrockActorAnimation.Frame(Map.of(), stopped))
                        .get("arm")
                        .rotation());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_OFFICIAL_PERSONA", matches = ".+")
    void drivesLicensedChargingPoseIndependentlyOfItemUse() throws Exception {
        final var files =
                NativeAssetFixture.read(Path.of(System.getenv("STACKANVIL_OFFICIAL_PERSONA")));
        final var actor =
                BedrockActorAnimation.read(
                                BedrockResourceLibrary.read(files),
                                new BedrockClassicOptions(Map.of("bob", ""), Map.of()))
                        .playback();
        final Map<String, Object> queries = new HashMap<>();
        queries.put("is_alive", true);
        queries.put("is_using_item", false);
        final Map<String, Float> variables =
                Map.of("gliding_speed_value", 1F, "is_holding_right", 1F, "charge_amount", 0.5F);
        final boolean[] charging = {false, true, false};
        for (int index = 0; index < charging.length; index++) {
            queries.put("is_charging", charging[index]);
            final var arm =
                    actor.sample(index / 10F, new BedrockActorAnimation.Frame(queries, variables))
                            .get("rightarm")
                            .rotation();
            assertEquals(charging[index] ? 11.25F : -18F, arm.x(), 0.0001F);
            assertEquals(0F, arm.y());
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_OFFICIAL_PERSONA", matches = ".+")
    void drivesLicensedFoodUseAndTridentChargeFromTheActiveStack() throws Exception {
        final var files =
                NativeAssetFixture.read(Path.of(System.getenv("STACKANVIL_OFFICIAL_PERSONA")));
        final var options = new BedrockClassicOptions(Map.of("bob", ""), Map.of());
        final var food = new BedrockItemAnimation.Item("apple", 32, false, ItemAnimationData.EMPTY);
        final var trident = new BedrockItemAnimation.Item("trident", 72000, false, ItemAnimationData.EMPTY);
        for (final var item : List.of(food, trident)) {
            final var actor =
                    BedrockActorAnimation.read(BedrockResourceLibrary.read(files), options)
                            .playback();
            for (final int elapsed : new int[] {0, 4, 8, 11, 16}) {
                final int remaining = item.maxUseTicks() - elapsed;
                final Map<String, Object> queries =
                        new HashMap<>(
                                new BedrockItemAnimation(
                                                item,
                                                BedrockItemAnimation.Item.EMPTY,
                                                item,
                                                BedrockItemAnimation.Item.EMPTY,
                                                remaining)
                                        .queries());
                queries.put("is_alive", true);
                final Map<String, Float> variables =
                        new HashMap<>(
                                new BedrockItemAnimation.Use(
                                                item,
                                                item,
                                                remaining,
                                                item == trident
                                                        ? BedrockItemAnimation.Action.TRIDENT
                                                        : BedrockItemAnimation.Action.OTHER)
                                        .variables());
                variables.put("gliding_speed_value", 1F);
                variables.put("is_holding_right", 1F);
                final var arm =
                        actor.sample(
                                        elapsed / 20F,
                                        new BedrockActorAnimation.Frame(queries, variables))
                                .get("rightarm")
                                .rotation();
                if (item == trident) {
                    assertEquals(-166.5F - 22.5F * Math.min(elapsed / 10F, 1), arm.x(), 0.0001F);
                    assertEquals(0F, arm.y());
                } else {
                    final float startup = Math.min(elapsed / 8F, 1);
                    final float interval = elapsed > 8 ? ((elapsed - 8) & 3) / 4F : 0;
                    assertEquals(-18F - 60F * startup + 11.25F * interval, arm.x(), 0.0001F);
                    assertEquals(-22.5F * startup + 11.25F * interval, arm.y(), 0.0001F);
                    assertEquals(-5.625F * startup + 11.25F * interval, arm.z(), 0.0001F);
                }
            }
            final Map<String, Object> queries =
                    new HashMap<>(
                            new BedrockItemAnimation(
                                            item,
                                            BedrockItemAnimation.Item.EMPTY,
                                            item,
                                            BedrockItemAnimation.Item.EMPTY,
                                            0)
                                    .queries());
            queries.put("is_alive", true);
            final Map<String, Float> variables =
                    new HashMap<>(
                            new BedrockItemAnimation.Use(
                                            BedrockItemAnimation.Item.EMPTY,
                                            BedrockItemAnimation.Item.EMPTY,
                                            0,
                                            BedrockItemAnimation.Action.OTHER)
                                    .variables());
            variables.put("gliding_speed_value", 1F);
            variables.put("is_holding_right", 1F);
            assertEquals(
                    -18F,
                    actor.sample(1, new BedrockActorAnimation.Frame(queries, variables))
                            .get("rightarm")
                            .rotation()
                            .x());
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_OFFICIAL_PERSONA", matches = ".+")
    void drivesLicensedCrossbowChargingHoldingAndReleaseFromItemQueries() throws Exception {
        final var files =
                NativeAssetFixture.read(Path.of(System.getenv("STACKANVIL_OFFICIAL_PERSONA")));
        final var actor =
                BedrockActorAnimation.read(
                                BedrockResourceLibrary.read(files),
                                new BedrockClassicOptions(Map.of("bob", ""), Map.of()))
                        .playback();
        final Map<String, Float> variables =
                Map.of("gliding_speed_value", 1F, "is_holding_right", 1F);
        final var crossbow = new BedrockItemAnimation.Item("crossbow", 25, false, ItemAnimationData.EMPTY);
        final var charged = new BedrockItemAnimation.Item("crossbow", 25, true, ItemAnimationData.EMPTY);
        final Map<String, Object> queries = new HashMap<>();
        queries.put("is_alive", true);
        queries.putAll(
                new BedrockItemAnimation(
                                crossbow,
                                BedrockItemAnimation.Item.EMPTY,
                                crossbow,
                                BedrockItemAnimation.Item.EMPTY,
                                25)
                        .queries());
        final var start = actor.sample(0, new BedrockActorAnimation.Frame(queries, variables));
        assertEquals(-65, start.get("leftarm").rotation().x());
        assertEquals(-60, start.get("rightarm").rotation().x());
        queries.putAll(
                new BedrockItemAnimation(
                                crossbow,
                                BedrockItemAnimation.Item.EMPTY,
                                crossbow,
                                BedrockItemAnimation.Item.EMPTY,
                                12)
                        .queries());
        final var pull = actor.sample(0.1F, new BedrockActorAnimation.Frame(queries, variables));
        assertEquals(-67.6F, pull.get("leftarm").rotation().x(), 0.0001F);
        assertEquals(15.6F, pull.get("leftarm").rotation().y(), 0.0001F);
        queries.putAll(
                new BedrockItemAnimation(
                                charged,
                                BedrockItemAnimation.Item.EMPTY,
                                charged,
                                BedrockItemAnimation.Item.EMPTY,
                                0)
                        .queries());
        final var hold = actor.sample(0.2F, new BedrockActorAnimation.Frame(queries, variables));
        assertEquals(-93, hold.get("leftarm").rotation().x());
        assertEquals(-93, hold.get("rightarm").rotation().x());
        queries.putAll(
                new BedrockItemAnimation(
                                crossbow,
                                BedrockItemAnimation.Item.EMPTY,
                                crossbow,
                                BedrockItemAnimation.Item.EMPTY,
                                0)
                        .queries());
        final var release = actor.sample(0.3F, new BedrockActorAnimation.Frame(queries, variables));
        assertEquals(0, release.get("leftarm").rotation().x());
        assertEquals(-18, release.get("rightarm").rotation().x());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_OFFICIAL_PERSONA", matches = ".+")
    void playsTheLicensedPlayerGraphWithClassicAliasesAndNativePostureLayers() throws Exception {
        final var files =
                NativeAssetFixture.read(Path.of(System.getenv("STACKANVIL_OFFICIAL_PERSONA")));
        final var graph =
                BedrockActorAnimation.read(
                        BedrockResourceLibrary.read(files),
                        new BedrockClassicOptions(
                                Map.of("move.arms", "animation.player.move.arms.zombie"),
                                Map.of()));
        final var actor = graph.playback();
        final var preview =
                actor.sample(
                        0,
                        new BedrockActorAnimation.Frame(
                                Map.of("is_alive", true),
                                Map.of("is_paperdoll", 1F, "gliding_speed_value", 1F)));
        assertEquals(-90, preview.get("leftarm").rotation().x());
        assertEquals(-90, preview.get("rightarm").rotation().x());
        final var riding =
                actor.sample(
                        0.1F,
                        new BedrockActorAnimation.Frame(
                                Map.of("is_riding", true, "is_alive", true),
                                Map.of("is_paperdoll", 0F, "gliding_speed_value", 1F)));
        assertEquals(-126, riding.get("leftarm").rotation().x());
        assertEquals(-126, riding.get("rightarm").rotation().x());

        for (final String flag
                : List.of(
                        "animationArmsDown",
                        "animationArmsOutFront",
                        "animationInvertedCrouch",
                        "animationStatueOfLibertyArms",
                        "animationSingleArmAnimation",
                        "animationNoHeadBob",
                        "animationSingleLegAnimation",
                        "animationStationaryLegs",
                        "animationUpsideDown")) {
            final var options =
                    BedrockClassicOptions.read(
                            new JsonObject(),
                            BedrockClassicModel.read(
                                    """
                                    {"format_version":"1.12.0","minecraft:geometry":[{
                                      "description":{"identifier":"geometry.probe","texture_width":64,"texture_height":64},
                                      "%s":true,"bones":[]}]}
                                    """
                                            .formatted(flag),
                                    "geometry.probe"));
            final var playback =
                    BedrockActorAnimation.read(BedrockResourceLibrary.read(files), options)
                            .playback();
            final var frame =
                    new BedrockActorAnimation.Frame(
                            Map.of("is_alive", true, "is_sneaking", true),
                            Map.of("is_paperdoll", 1F, "gliding_speed_value", 1F));
            assertFalse(playback.sample(0, frame).isEmpty(), flag);
            assertFalse(playback.sample(0.1F, frame).isEmpty(), flag);
        }
    }

}
