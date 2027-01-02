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
package com.viaversion.viafabricplus.bedrock.screen.ui;

import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Arrays;
import java.util.UUID;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import java.nio.charset.StandardCharsets;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.api.resourcepack.ui.HudChatUi;
import net.raphimc.viabedrock.api.resourcepack.ui.HudPopupUi;
import net.raphimc.viabedrock.api.resourcepack.ui.ScoreboardUi;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.api.model.NativeHudMessage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class NativeHudOverlayStateTest {

    @Test
    void removingTheItemFactorySuppressesTheFallbackLabelUntilTheStockHudReturns() {
        final var popup = new HudPopupUi("Apple", false, true);
        final var pack = new InMemoryContent();
        pack.putString("manifest.json", """
                {"format_version":2,"header":{"name":"Picked","uuid":"00000000-0000-0000-0000-000000000001",
                "version":[1,0,0]}}
                """);
        pack.putString("ui/hud_screen.json", """
                {"namespace":"hud","exp_progress_bar_and_hotbar":{"type":"panel","controls":[{"hotbar@hud.hotbar_chooser":{}}]}}
                """);
        final var removed = new JsonUiProgram(List.of(new ResourcePack(pack)), _ -> true, key -> key);
        assertTrue(popup.resolveFactoryScene(removed).omitted());
        assertNull(popup.resolve(removed));
        assertNotNull(popup.resolve(new JsonUiProgram(List.of(), _ -> false, key -> key)));
    }

    @Test
    void pickedItemAnchorsToTheHostAndReadsItsOffsetOnlyWhenBound() {
        final var program = new JsonUiProgram(List.of(Map.of("ui/hud_screen.json", """
                {"namespace":"hud","root_panel":{"type":"panel","controls":[
                  {"item_text_factory":{"type":"factory","size":[230,80],"offset":[-80,-50],
                    "control_ids":{"item_text":"@hud.bound","jukebox_text":"@hud.authored"}}}]},
                 "authored":{"type":"label","text":"Test","size":[40,10],"offset":[0,-34],
                    "anchor_from":"bottom_middle","anchor_to":"bottom_middle"},
                 "bound@hud.authored":{"bindings":[{"binding_name":"#item_name_text_offset","binding_name_override":"#offset"}]}}
                """.getBytes(StandardCharsets.UTF_8))));
        for (final boolean jukebox : List.of(false, true)) {
            final var state = new NativeHudOverlayState(true);
            final var scene = new HudPopupUi("Test", jukebox, true).resolve(program);
            assertNotNull(scene);
            assertTrue(state.accept(new NativeHudMessage(scene.toString(), true, 50)));
            var box = state.layout(_ -> new NativeUiLayout.Size(40, 10), 640, 360, 0);
            while (!box.children().isEmpty()) {
                box = box.children().getFirst();
            }
            assertEquals(300F, box.bounds().x());
            assertEquals(jukebox ? 316F : 336F, box.bounds().y());
        }
    }

    @Test
    void leavingThePickedSlotRetiresItsPopupBeforeTheNextLabel() {
        final var popup = new NativeHudOverlayState();
        final var message = new NativeHudMessage(notifications(1), true, 40);
        popup.accept(message);
        popup.setPickedSlot(4);
        assertFalse(popup.selectItem(0));
        assertTrue(popup.selectItem(4));
        assertFalse(popup.selectItem(5));
        assertFalse(popup.active());
        assertFalse(popup.selectItem(4));

        popup.accept(message);
        assertFalse(popup.selectItem(4));
        assertTrue(popup.active());
    }

    @Test
    void addingChatNotificationsAfterExpirationDoesNotReviveCompletedCreations() {
        final var state = new NativeHudOverlayState(true);
        state.accept(new NativeHudMessage(notifications(1), false, NativeHudMessage.ANIMATION_LIFETIME));
        for (int tick = 0; tick < 4; tick++) {
            state.tick();
        }
        assertFalse(state.active());
        state.accept(new NativeHudMessage(notifications(1, 2), false, NativeHudMessage.ANIMATION_LIFETIME));
        assertTrue(state.active());
        final var children = state.scene().root().children();
        assertTrue(children.get(0).flag("ignored", false));
        assertFalse(children.get(1).flag("ignored", false));
        for (int tick = 0; tick < 3; tick++) {
            state.tick();
        }
        assertTrue(state.active());
        state.tick();
        assertFalse(state.active());
        state.clear();
        assertNull(state.scene());
    }

    @Test
    void anEmptyAuthoredSidebarOrChatKeepsReplacingTheJavaElementUntilCleared() {
        // The Hive removes and re-adds its sidebar rows every second, and empties it after a game
        final var state = new NativeHudOverlayState(true);
        state.accept(new NativeHudMessage(sidebar("Warmup 00:29"), true, NativeHudMessage.ANIMATION_LIFETIME));
        assertTrue(state.active());
        state.accept(new NativeHudMessage(sidebar(), true, NativeHudMessage.ANIMATION_LIFETIME));
        for (int tick = 0; tick < 20; tick++) {
            state.tick();
        }
        assertFalse(state.active());
        assertTrue(BedrockHudOverlays.occupies(NativeHudPayload.Kind.SCOREBOARD, state));
        assertTrue(BedrockHudOverlays.occupies(NativeHudPayload.Kind.CHAT, state));
        assertFalse(BedrockHudOverlays.occupies(NativeHudPayload.Kind.TITLE, state));
        state.accept(new NativeHudMessage(sidebar("Warmup 00:28"), true, NativeHudMessage.ANIMATION_LIFETIME));
        assertTrue(state.active());
        state.accept(new NativeHudMessage("", true, NativeHudMessage.ANIMATION_LIFETIME));
        assertFalse(BedrockHudOverlays.occupies(NativeHudPayload.Kind.SCOREBOARD, state));
    }

    @Test
    void onlyTheToastOverlayDrawsTheRecipeResultIcon() {
        final String scene = "{\"format\":1,\"root\":{\"type\":\"panel\",\"children\":[{\"type\":\"custom\","
                + "\"renderer\":\"inventory_item_renderer\",\"item\":\"minecraft:stick\"}]}}";
        final var toast = new NativeHudOverlayState(false, Set.of("inventory_item_renderer"));
        assertTrue(toast.accept(new NativeHudMessage(scene, true, 20)));
        assertEquals("minecraft:stick", toast.scene().root().children().get(0).string("item", ""));
        assertThrows(IllegalArgumentException.class,
                () -> new NativeHudOverlayState().accept(new NativeHudMessage(scene, true, 20)));
    }

    private static String sidebar(final String... rows) {
        final var program = new JsonUiProgram(List.of(Map.of("ui/scoreboards.json", """
                {"namespace":"scoreboard","scoreboard_sidebar":{"type":"panel","controls":[{"players":{"type":"stack_panel",
                  "collection_name":"scoreboard_players","factory":{"name":"player_list_factory","control_name":"scoreboard.row"},
                  "bindings":[{"binding_name":"#scoreboard_sidebar_size","binding_type":"global","binding_name_override":"#collection_length"}]}}]},
                 "row":{"type":"label","text":"#player_name_sidebar","bindings":[{"binding_name":"#player_name_sidebar",
                  "binding_type":"collection","binding_collection_name":"scoreboard_players"}]}}
                """.getBytes(StandardCharsets.UTF_8))));
        final var scene = new ScoreboardUi("support.playhive.com/ui",
                Arrays.stream(rows).map(row -> new ScoreboardUi.Row(row, 0)).toList()).resolve(program);
        assertNotNull(scene);
        return scene.toString();
    }

    private static String notifications(final int... ids) {
        final var program = new JsonUiProgram(List.of(Map.of("ui/hud_screen.json", """
                {"namespace":"hud","root_panel":{"type":"panel","factory":{
                  "name":"chat_item_factory","control_ids":{"chat_item":"hud.notification"}}},
                 "notification":{"type":"label","text":"#chat_text","alpha":"@hud.fade"},
                 "fade":{"anim_type":"alpha","from":1,"to":0,"duration":0.2,"destroy_at_end":"chat_grid_item"}}
                """.getBytes(StandardCharsets.UTF_8))));
        final var instances = IntStream.of(ids).mapToObj(id -> HudChatUi.instance(id, "Notification " + id)).toList();
        return new HudChatUi("", instances).resolve(program).toString();
    }

    @Test
    void retainsRenderedAnimationStateThroughBindingRefresh() {
        final var state = new NativeHudOverlayState();
        final var scene = JsonParser.parseString(scene()).getAsJsonObject();
        final var track = new JsonObject();
        track.addProperty("anim_type", "alpha");
        track.addProperty("from", 0);
        track.addProperty("to", 1);
        track.addProperty("duration", 1);
        track.addProperty("wait_until_rendered_to_play", true);
        final var tracks = new JsonArray();
        tracks.add(track);
        AnimationPrograms.attach(scene.getAsJsonObject("root"), tracks, false);
        state.accept(new NativeHudMessage(scene.toString(), true, NativeHudMessage.ANIMATION_LIFETIME));
        for (int i = 0; i < 5; i++) {
            state.tick();
        }
        state.animations().opacityAt(state.scene().root(), state.time(0));
        for (int i = 0; i < 5; i++) {
            state.tick();
        }
        assertEquals(.25F, state.animations().opacityAt(state.scene().root(), state.time(0)).current());
        scene.getAsJsonObject("root").addProperty("text", UUID.randomUUID().toString());
        state.accept(new NativeHudMessage(scene.toString(), false, NativeHudMessage.ANIMATION_LIFETIME));
        assertEquals(.25F, state.animations().opacityAt(state.scene().root(), state.time(0)).current());
        for (int i = 0; i < 5; i++) {
            state.tick();
        }
        assertEquals(.5F, state.animations().opacityAt(state.scene().root(), state.time(0)).current(), .000001F);
    }

    @Test
    void livePortraitsKeepTheAuthoredSidebarAcrossScoreUpdates() {
        final var sidebar = new NativeHudOverlayState(true);
        final String scene = """
                {"format":1,"root":{"type":"panel","name":"scores","children":[
                  {"type":"custom","name":"leader","renderer":"live_horse_renderer","property_bag":{"#entity_id":"%d"}},
                  {"type":"custom","name":"self","renderer":"live_player_renderer"}]}}
                """;
        for (final int leader : List.of(42, 75)) {
            assertTrue(sidebar.accept(new NativeHudMessage(scene.formatted(leader), leader == 42, 20)));
            assertTrue(BedrockHudOverlays.occupies(NativeHudPayload.Kind.SCOREBOARD, sidebar));
            final var root = sidebar.layout(_ -> new NativeUiLayout.Size(12, 12), 640, 360, 0);
            assertEquals(leader, NativeUiActorPortraits.uniqueId(root.children().getFirst().node()));
        }
        sidebar.clear();
        assertFalse(BedrockHudOverlays.occupies(NativeHudPayload.Kind.SCOREBOARD, sidebar));
    }

    @Test
    void reusesStaticLayoutUntilMetricsViewportImagesOrSceneChange() {
        final var state = new NativeHudOverlayState();
        final var measurements = new AtomicInteger();
        final NativeUiLayout.Metrics metrics = _ -> {
            measurements.incrementAndGet();
            return new NativeUiLayout.Size(40, 9);
        };
        state.accept(new NativeHudMessage(scene(), true, NativeHudMessage.ANIMATION_LIFETIME));
        final var initial = state.layout(metrics, 640, 320, 0);
        final int count = measurements.get();
        for (int i = 0; i < 100; i++) {
            state.tick();
            assertSame(initial, state.layout(metrics, 640, 320, 0));
        }
        assertEquals(count, measurements.get());
        final var resized = state.layout(metrics, 800, 400, 0);
        assertNotSame(initial, resized);
        final var imageReady = state.layout(metrics, 800, 400, 1);
        assertNotSame(resized, imageReady);
        final NativeUiLayout.Metrics newFont = _ -> new NativeUiLayout.Size(45, 10);
        final var reloaded = state.layout(newFont, 800, 400, 1);
        assertNotSame(imageReady, reloaded);
        state.accept(new NativeHudMessage(scene(), false, NativeHudMessage.ANIMATION_LIFETIME));
        assertNotSame(reloaded, state.layout(newFont, 800, 400, 1));
    }

    @Test
    void retainsStaticRootDecorationsAcrossTimedTitleExpirationAndClear() {
        final var root = new NativeHudOverlayState();
        final var title = new NativeHudOverlayState();
        root.accept(new NativeHudMessage(scene(), true, NativeHudMessage.ANIMATION_LIFETIME));
        title.accept(new NativeHudMessage(scene(), true, 20));
        for (int i = 0; i < 1000; i++) {
            root.tick();
            title.tick();
        }
        assertTrue(root.active());
        assertFalse(title.active());
        title.accept(new NativeHudMessage("", false, 0));
        assertTrue(root.active());
        assertEquals(50_000_000_000L, root.time(0));
        root.accept(new NativeHudMessage("", false, 0));
        assertFalse(root.active());
    }

    @Test
    void keepsIndependentClocksThroughReplacementExpirationAndClear() {
        final var title = new NativeHudOverlayState();
        final var actionbar = new NativeHudOverlayState();
        final String scene = scene();
        assertFalse(title.accept(new NativeHudMessage(scene, false, 100)));
        title.accept(new NativeHudMessage(scene, true, 100));
        actionbar.accept(new NativeHudMessage(scene, true, 60));
        for (int i = 0; i < 40; i++) {
            title.tick();
            actionbar.tick();
        }
        assertEquals(2_025_000_000L, title.time(.5F));
        title.accept(new NativeHudMessage(scene(), false, 100));
        assertEquals(2_000_000_000L, title.time(0));
        actionbar.accept(new NativeHudMessage(scene(), true, 60));
        assertEquals(0, actionbar.time(0));
        for (int i = 0; i < 60; i++) {
            title.tick();
            actionbar.tick();
        }
        assertFalse(title.active());
        assertFalse(actionbar.active());
        assertFalse(title.accept(new NativeHudMessage(scene, false, 100)));
        actionbar.accept(new NativeHudMessage(scene, true, 60));
        title.accept(new NativeHudMessage("", false, 0));
        assertTrue(actionbar.active());
        actionbar.accept(new NativeHudMessage("", false, 0));
        assertFalse(actionbar.active());
        assertNull(actionbar.scene());
        title.accept(new NativeHudMessage(scene, true, 0));
        assertFalse(title.active());
    }

    @Test
    void letsAuthoredDestructionControlExpirationAndRetainsPersistentScenes() {
        final var state = new NativeHudOverlayState();
        final var scene = JsonParser.parseString(scene()).getAsJsonObject();
        final var root = scene.getAsJsonObject("root");
        final String name = UUID.randomUUID().toString();
        root.addProperty("name", name);
        final var sequence = new JsonArray();
        final var wait = new JsonObject();
        wait.addProperty("anim_type", "wait");
        wait.addProperty("duration", 2);
        sequence.add(wait);
        final var fade = new JsonObject();
        fade.addProperty("anim_type", "alpha");
        fade.addProperty("duration", 6);
        fade.addProperty("destroy_at_end", name);
        sequence.add(fade);
        AnimationPrograms.attach(root, sequence, true);
        state.accept(new NativeHudMessage(scene.toString(), true, NativeHudMessage.ANIMATION_LIFETIME));
        for (int i = 0; i < 159; i++) {
            state.tick();
        }
        assertTrue(state.active());
        state.tick();
        assertFalse(state.active());
        fade.addProperty("destroy_at_end", "");
        state.accept(new NativeHudMessage(scene.toString(), true, NativeHudMessage.ANIMATION_LIFETIME));
        for (int i = 0; i < 1000; i++) {
            state.tick();
        }
        assertTrue(state.active());
        assertEquals(50_000_000_000L, state.time(0));
        state.accept(new NativeHudMessage("", false, 0));
        assertFalse(state.active());
    }

    private static String scene() {
        final var root = new JsonObject();
        root.addProperty("type", "label");
        root.addProperty("text", UUID.randomUUID().toString());
        final var scene = new JsonObject();
        scene.addProperty("format", 1);
        scene.add("root", root);
        return scene.toString();
    }

}
