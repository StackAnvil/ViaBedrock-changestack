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
package net.raphimc.viabedrock.api.resourcepack.ui;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.IntPredicate;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ScoreboardUiTest {

    @Test
    void sidebarReadsBossNamesAndProgressIndependentlyOfPlayerRows() {
        final var program = new JsonUiProgram(List.of(Map.of("ui/scoreboards.json", """
                {"namespace":"scoreboard","scoreboard_sidebar":{"type":"grid","collection_name":"boss_bars",
                  "grid_dimension_binding":"#boss_grid_dimension","grid_item_template":"scoreboard.points"},
                 "points":{"type":"label","text":"#bossName","bindings":[
                  {"binding_type":"collection","binding_collection_name":"boss_bars","binding_name":"#bossName"},
                  {"binding_type":"collection","binding_collection_name":"boss_bars","binding_name":"#progress_percentage",
                   "binding_name_override":"#alpha"}]}}
                """.getBytes(StandardCharsets.UTF_8))));
        final var rows = List.of(new ScoreboardUi.Row("Player", 1));
        final var scene = new ScoreboardUi("Standings", rows, List.of("First", "Second"), List.of(.25F, .5F)).resolve(program);
        assertNotNull(scene);
        final var points = scene.getAsJsonObject("root").getAsJsonArray("children");
        assertEquals(2, points.size());
        assertEquals("Second", points.get(1).getAsJsonObject().get("text").getAsString());
        assertEquals(.75F, points.get(0).getAsJsonObject().get("alpha").getAsFloat());
        final var cleared = new ScoreboardUi("Standings", rows).resolve(program);
        assertTrue(cleared.getAsJsonObject("root").getAsJsonArray("children").isEmpty());
    }

    @Test
    void rawObjectiveAndRowsReachAuthoredBindingsBeforeFormatting() {
        final var program = new JsonUiProgram(List.of(Map.of("ui/scoreboards.json", """
                {"namespace":"scoreboard","scoreboard_sidebar":{"type":"panel","controls":[
                 {"title":{"type":"label","text":"(#objective_sidebar_name - '<title>')"}},
                 {"players":{"type":"stack_panel","collection_name":"scoreboard_players",
                   "bindings":[{"binding_name":"#scoreboard_sidebar_size","binding_name_override":"#collection_length"}],
                   "factory":{"name":"player_list_factory","control_name":"scoreboard.row"}}}]},
                 "row":{"type":"label","text":"(#player_name_sidebar - '<value>')",
                 "bindings":[{"binding_type":"collection","binding_collection_name":"scoreboard_players",
                 "binding_name":"#player_name_sidebar"}] }}
                """.getBytes(StandardCharsets.UTF_8))));
        final var scene = new ScoreboardUi("<title>Sidebar", List.of(new ScoreboardUi.Row("<value>First", 5),
                new ScoreboardUi.Row("<value>§bSecond", 3))).resolve(program);
        assertNotNull(scene);
        final var children = scene.getAsJsonObject("root").getAsJsonArray("children");
        assertEquals("Sidebar", children.get(0).getAsJsonObject().get("text").getAsString());
        final var rows = children.get(1).getAsJsonObject().getAsJsonArray("children");
        assertEquals(2, rows.size());
        assertEquals("First", rows.get(0).getAsJsonObject().get("text").getAsString());
        assertEquals("§bSecond", rows.get(1).getAsJsonObject().get("text").getAsString());
        final var cleared = new ScoreboardUi("", List.of()).resolve(program);
        assertTrue(cleared.getAsJsonObject("root").getAsJsonArray("children").get(1).getAsJsonObject()
                .getAsJsonArray("children").isEmpty());
    }

    @Test
    void aPackThatReplacesTheHudSidebarControlPresentsItsOwnSidebar() {
        // HugoSMP replaces hud.root_panel's sidebar and picks a row icon from prefixes such as "i3;"
        final var host = Map.of("ui/hud_screen.json", """
                {"namespace":"hud","root_panel":{"type":"panel","controls":[
                  {"sidebar@scoreboard.scoreboard_sidebar":{}}]}}
                """.getBytes(StandardCharsets.UTF_8), "ui/scoreboards.json", """
                {"namespace":"scoreboard","scoreboard_sidebar":{"type":"label","text":"vanilla"}}
                """.getBytes(StandardCharsets.UTF_8));
        final var pack = Map.of("ui/hud_screen.json", """
                {"namespace":"hud","root_panel":{"modifications":[{"control_name":"sidebar","operation":"replace",
                  "value":{"custom_sidebar@scoreboard.icon_sidebar":{}}}]}}
                """.getBytes(StandardCharsets.UTF_8), "ui/scoreboards.json", """
                {"namespace":"scoreboard","icon_sidebar":{"type":"stack_panel","collection_name":"scoreboard_players",
                  "bindings":[{"binding_name":"#scoreboard_sidebar_size","binding_name_override":"#collection_length"}],
                  "factory":{"name":"player_list_factory","control_name":"scoreboard.icon_row"}},
                 "icon_row":{"type":"panel","controls":[{"dollar":{"type":"label","text":"$",
                   "bindings":[{"binding_name":"#player_name_sidebar","binding_type":"collection","binding_collection_name":"scoreboard_players"},
                    {"binding_type":"view","source_property_name":"(not ((#player_name_sidebar - 'i3;') = #player_name_sidebar))",
                     "target_property_name":"#visible"}]}}]}}
                """.getBytes(StandardCharsets.UTF_8));
        final var program = new JsonUiProgram(List.of(host, pack));
        assertEquals("scoreboard.icon_sidebar", program.hudSidebarTemplate());
        final var scene = new ScoreboardUi("kui", List.of(new ScoreboardUi.Row("§ai3;§fGeld 1,00k", 13),
                new ScoreboardUi.Row("§di1;§fGems 0", 12))).resolve(program);
        assertNotNull(scene);
        assertEquals("scoreboard.icon_sidebar", scene.getAsJsonObject("root").get("name").getAsString());
        final var rows = scene.getAsJsonObject("root").getAsJsonArray("children");
        assertEquals(2, rows.size());
        final IntPredicate icon = row -> rows.get(row).getAsJsonObject().getAsJsonArray("children")
                .get(0).getAsJsonObject().get("visible").getAsBoolean();
        assertTrue(icon.test(0));
        assertFalse(icon.test(1));
        assertEquals("scoreboard.scoreboard_sidebar", new JsonUiProgram(List.of(host)).hudSidebarTemplate());
    }

    @Test
    void theVanillaSidebarShowsScoresFromItsScoreCollection() {
        // Native scoreboard_sidebar_score binds the scoreboard_scores collection; Minehut's sidebar showed no scores.
        final var program = new JsonUiProgram(List.of(Map.of("ui/scoreboards.json", """
                {"namespace":"scoreboard","scoreboard_sidebar":{"type":"panel","controls":[
                  {"scores":{"type":"stack_panel","collection_name":"scoreboard_scores",
                    "factory":{"name":"player_score_factory","control_name":"scoreboard.score"},
                    "bindings":[{"binding_name":"#scoreboard_sidebar_size","binding_name_override":"#collection_length"}]}}]},
                 "score":{"type":"label","text":"#player_score_sidebar","bindings":[{"binding_name":"#player_score_sidebar",
                   "binding_type":"collection","binding_collection_name":"scoreboard_scores"}]}}
                """.getBytes(StandardCharsets.UTF_8))));
        final var scene = new ScoreboardUi("MINEHUT", List.of(new ScoreboardUi.Row("Players: 3349", 13))).resolve(program);
        assertNotNull(scene);
        assertTrue(scene.toString().contains("\"text\":\"13\""), scene.toString());
    }

    @Test
    void theVanillaSidebarBackgroundIsTranslucentLikeNative() {
        // SunRealms' Geyser pack only resizes sidebar rows, which routes the vanilla template here.
        final var program = new JsonUiProgram(List.of(Map.of("ui/scoreboards.json", """
                {"namespace":"scoreboard","scoreboard_sidebar":{"type":"panel","controls":[
                 {"main":{"type":"image","texture":"textures/ui/Black","alpha":"#alpha",
                   "bindings":[{"binding_name":"#objective_background_opacity","binding_name_override":"#alpha"}]}},
                 {"title_background":{"type":"image","texture":"textures/ui/Black","alpha":"#alpha",
                   "bindings":[{"binding_name":"#scoreboard_objective_background_opacity","binding_name_override":"#alpha"}]}}]}}
                """.getBytes(StandardCharsets.UTF_8))));
        final var scene = new ScoreboardUi("SunRealms", List.of(new ScoreboardUi.Row("Ping: 0", 7))).resolve(program);
        assertNotNull(scene);
        final var children = scene.getAsJsonObject("root").getAsJsonArray("children");
        assertEquals(0.48, children.get(0).getAsJsonObject().get("alpha").getAsDouble(), 1E-6);
        assertEquals(0.6, children.get(1).getAsJsonObject().get("alpha").getAsDouble(), 1E-6);
    }

    @Test
    void aSidebarBoundToItsVisibilityIsShown() {
        // Lifeboat's scoreboard_sidebar binds #visible to #scoreboard_sidebar_visible; it resolved hidden.
        final var program = new JsonUiProgram(List.of(Map.of("ui/scoreboards.json", """
                {"namespace":"scoreboard","scoreboard_sidebar":{"type":"panel","bindings":[
                  {"binding_name":"#scoreboard_sidebar_visible","binding_type":"global","binding_name_override":"#visible"}],
                  "controls":[{"title":{"type":"label","text":"#objective_sidebar_name"}}]}}
                """.getBytes(StandardCharsets.UTF_8))));
        final var scene = new ScoreboardUi("Skywars", List.of(new ScoreboardUi.Row("Team: Lime", 1))).resolve(program);
        assertNotNull(scene);
        assertTrue(scene.getAsJsonObject("root").get("visible").getAsBoolean());
    }

    @Test
    void anInlineAnimationObjectInAnUnusedBannerKeepsTheAuthoredSidebar() {
        // Galaxite declares a winner banner with an inline flip-book object in its anims array.
        final var program = new JsonUiProgram(List.of(Map.of("ui/scoreboards.json", """
                {"namespace":"scoreboard","scoreboard_sidebar":{"type":"panel","controls":[
                 {"players":{"type":"stack_panel","collection_name":"scoreboard_players",
                   "bindings":[{"binding_name":"#scoreboard_sidebar_size","binding_name_override":"#collection_length"}],
                   "factory":{"name":"player_list_factory","control_name":"scoreboard.row"}}}]},
                 "row":{"type":"panel","controls":[
                   {"gems":{"type":"label","text":"(#player_name_sidebar - '[1]' - '<gems>')"}},
                   {"winner":{"type":"panel","visible":false,
                     "anims":[{"flipbook":{"anim_type":"flip_book","easing":"linear","fps":10,"frame_count":0}}]}}],
                 "bindings":[{"binding_type":"collection","binding_collection_name":"scoreboard_players",
                 "binding_name":"#player_name_sidebar"}] }}
                """.getBytes(StandardCharsets.UTF_8))));
        final var scene = new ScoreboardUi("<galaxite>", List.of(new ScoreboardUi.Row("[1]<gems>70", 0))).resolve(program);
        assertNotNull(scene, "An unsupported animation entry must not return the raw sidebar to Java");
        final var row = scene.getAsJsonObject("root").getAsJsonArray("children").get(0).getAsJsonObject()
                .getAsJsonArray("children").get(0).getAsJsonObject();
        assertEquals("70", row.getAsJsonArray("children").get(0).getAsJsonObject().get("text").getAsString());
    }

}
