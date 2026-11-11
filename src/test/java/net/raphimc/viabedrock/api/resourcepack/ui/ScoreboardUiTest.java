/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack.ui;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ScoreboardUiTest {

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

}
