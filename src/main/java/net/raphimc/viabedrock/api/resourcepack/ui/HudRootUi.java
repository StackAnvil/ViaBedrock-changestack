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

import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Persistent accepted-pack HUD decorations independent of title and actionbar lifetimes.
 * The native HUD controller publishes active boss bars as the {@code boss_bars} collection, so
 * authored decorations can bind to it as well as the native boss health grid.
 */
public sealed class HudRootUi extends HudFactoryUi permits ScoreboardUi {

    public static final String BOSS_BARS = "boss_bars";
    public static final String SIDEBAR_PLAYERS = "scoreboard_players";
    // The native sidebar draws names and scores as two parallel collections over the same rows.
    private static final String SIDEBAR_SCORES = "scoreboard_scores";
    private static final int MAX_BOSS_BARS = 64;

    private final List<Map<String, JsonElement>> bossBars;
    private final List<Map<String, JsonElement>> sidebarRows;
    private final UiRetainedBindings retained;

    public HudRootUi() {
        this(List.of());
    }

    public HudRootUi(final List<String> bossNames) {
        this(bossNames, Collections.nCopies(bossNames.size(), 1F));
    }

    public HudRootUi(final List<String> bossNames, final List<Float> progress) {
        this(bossNames, progress, "", "", null);
    }

    /**
     * The native HUD controller also publishes the current title strings to persistent controls. Accepted packs
     * read them to present prefixed titles in their own panels; the retained state carries their
     * visibility_changed bindings between resolutions.
     */
    public HudRootUi(final List<String> bossNames, final List<Float> progress, final String title, final String subtitle,
                     final UiRetainedBindings retained) {
        this(bossNames, progress, title, subtitle, retained, null);
    }

    /**
     * The HUD controller also publishes the sidebar objective it shows: its visibility, display name and row count as
     * globals, and its rows as the scoreboard_players collection. Mineville's Earth HUD reads these to replace the
     * sidebar with its own panels when the objective's name contains a marker.
     */
    public HudRootUi(final List<String> bossNames, final List<Float> progress, final String title, final String subtitle,
                     final UiRetainedBindings retained, final Sidebar sidebar) {
        this(bossNames, progress, title, subtitle, retained, sidebar, true);
    }

    public HudRootUi(final List<String> bossNames, final List<Float> progress, final String title, final String subtitle,
                     final UiRetainedBindings retained, final Sidebar sidebar, final boolean survival) {
        super("", "", controller(bossNames, title, subtitle, sidebar, survival));
        this.retained = retained;
        this.sidebarRows = sidebar == null ? List.of() : sidebar.rows().stream().map(row -> Map.<String, JsonElement>of(
                "#player_name_sidebar", new JsonPrimitive(row.name()),
                "#player_score_sidebar", new JsonPrimitive(row.score()))).toList();
        if (progress.size() != bossNames.size()) {
            throw new IllegalArgumentException("Boss bar progress must match its names");
        }
        final List<Map<String, JsonElement>> rows = new ArrayList<>();
        for (int index = 0; index < Math.min(bossNames.size(), MAX_BOSS_BARS); index++) {
            final float value = progress.get(index);
            if (!Float.isFinite(value)) {
                throw new IllegalArgumentException("Invalid boss bar progress");
            }
            // Native filled_progress_bar binds this value directly to the fraction clipped off the image.
            rows.add(Map.of("#bossName", new JsonPrimitive(bossNames.get(index)), "#bar_visible", new JsonPrimitive(true),
                    "#progress_percentage", new JsonPrimitive(1F - Math.clamp(value, 0F, 1F))));
        }
        this.bossBars = List.copyOf(rows);
    }

    private static Map<String, JsonElement> controller(final List<String> bossNames, final String title, final String subtitle,
                                                       final Sidebar sidebar, final boolean survival) {
        final JsonArray dimensions = new JsonArray();
        dimensions.add(1);
        dimensions.add(Math.min(bossNames.size(), MAX_BOSS_BARS));
        final Map<String, JsonElement> values = new HashMap<>();
        values.put("#boss_grid_dimension", dimensions);
        // The Java client presents its own death screen and touch controls.
        values.put("#on_new_death_screen", new JsonPrimitive(false));
        values.put("#interact_visible", new JsonPrimitive(false));
        // The client does not report the native XP-bar offset; keep the authored anchor at its native rest position.
        values.put("#exp_bar_and_text_offset_y", new JsonPrimitive(0));
        values.put("#hud_title_text_string", new JsonPrimitive(title));
        values.put("#hud_subtitle_text_string", new JsonPrimitive(subtitle));
        // The Java client keeps the HUD visible whenever these decorations are drawn.
        values.put("#hud_visible", new JsonPrimitive(true));
        // Classic uses the centered keyboard panel. The other hosts reference the same hotbar.
        values.put("#hud_visible_centered", new JsonPrimitive(true));
        values.put("#hud_visible_centered_touch", new JsonPrimitive(false));
        values.put("#hotbar_visible_not_centered", new JsonPrimitive(false));
        values.put("#show_survival_ui", new JsonPrimitive(survival));
        // At the default 0.6 text opacity, the 1.26.60.5 sidebar lets 0.52 of the sky through the
        // body, and 0.21 through the title above it. Without both bindings SunRealms draws opaque black.
        values.put("#objective_background_opacity", new JsonPrimitive(0.48));
        values.put("#scoreboard_objective_background_opacity", new JsonPrimitive(0.6));
        values.put("#scoreboard_sidebar_visible", new JsonPrimitive(sidebar != null));
        values.put("#objective_sidebar_name", new JsonPrimitive(sidebar == null ? "" : sidebar.title()));
        values.put("#scoreboard_sidebar_size", new JsonPrimitive(sidebar == null ? 0 : sidebar.rows().size()));
        return values;
    }

    JsonUiProgram.Resolution resolveRoot(final JsonUiProgram program) {
        return program.resolveHudDecorations(this);
    }

    @Override
    public final JsonObject resolve(final JsonUiProgram program) {
        try {
            final var resolution = this.resolveRoot(program);
            if (resolution == null || resolution.root() == null || !resolution.missingTemplates().isEmpty()) {
                return null;
            }
            final var scene = new JsonObject();
            scene.addProperty("format", 1);
            scene.add("root", resolution.root());
            return scene.toString().getBytes(StandardCharsets.UTF_8).length <= JsonUiProgram.MAX_PAYLOAD_BYTES ? scene : null;
        } catch (final RuntimeException unsupported) {
            return null;
        }
    }

    /**
     * Evaluates the native boss health grid for each boss bar. An authored panel can hide a bar's name and
     * progress, for example when another HUD control presents that bar. Unresolved grids keep every bar visible.
     */
    public static List<Boolean> bossBarVisibility(final JsonUiProgram program, final List<String> bossNames) {
        final List<Boolean> visible = new ArrayList<>(Collections.nCopies(bossNames.size(), true));
        if (bossNames.isEmpty() || bossNames.size() > MAX_BOSS_BARS) {
            return visible;
        }
        try {
            final var resolution = program.resolve("hud.boss_health_grid", new HudRootUi(bossNames));
            if (resolution.root() == null || !resolution.missingTemplates().isEmpty()) {
                return visible;
            }
            final JsonArray cells = resolution.root().getAsJsonArray("children");
            if (cells == null || cells.size() != bossNames.size()) {
                return visible;
            }
            final JsonObject decorations = new HudRootUi(bossNames).resolve(program);
            final JsonObject presented = decorations == null ? null : bossGrid(decorations.getAsJsonObject("root"));
            final JsonArray presentedCells = presented == null ? null : presented.getAsJsonArray("children");
            for (int i = 0; i < cells.size(); i++) {
                final boolean authored = presentedCells != null && presentedCells.size() == cells.size()
                        && drawsContent(presentedCells.get(i).getAsJsonObject());
                visible.set(i, !authored && drawsContent(cells.get(i).getAsJsonObject()));
            }
        } catch (final RuntimeException unsupported) {
            Collections.fill(visible, true);
        }
        return visible;
    }

    /** The decoration selector includes the native boss grid only when an accepted pack replaces its presentation. */
    private static JsonObject bossGrid(final JsonObject node) {
        final String name = node.has("name") ? node.get("name").getAsString() : "";
        if (name.equals("boss_health_grid") || name.equals("hud.boss_health_grid")) {
            return node;
        }
        final JsonArray children = node.getAsJsonArray("children");
        if (children != null) {
            for (final JsonElement child : children) {
                final JsonObject found = bossGrid(child.getAsJsonObject());
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static boolean drawsContent(final JsonObject node) {
        if (node.has("visible") && !node.get("visible").getAsBoolean()) {
            return false;
        }
        final String type = node.has("type") ? node.get("type").getAsString() : "";
        if (type.equals("label") && node.has("text") && !NativeUiExpressions.text(node.get("text")).isEmpty()
                || type.equals("image") && node.has("texture") && !NativeUiExpressions.text(node.get("texture")).isEmpty()) {
            return true;
        }
        final JsonArray children = node.getAsJsonArray("children");
        if (children != null) {
            for (final JsonElement child : children) {
                if (drawsContent(child.getAsJsonObject())) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public UiRetainedBindings retainedBindings() {
        return this.retained;
    }

    @Override
    public boolean ownsCollection(final String name) {
        return this.rows(name) != null;
    }

    @Override
    public Collection collection(final String name, final Scope parent) {
        final List<Map<String, JsonElement>> rows = this.rows(name);
        return rows != null ? new Collection(rows, this.globals()) : super.collection(name, parent);
    }

    @Override
    public Map<String, JsonElement> bindings(final Scope scope) {
        final List<Map<String, JsonElement>> rows = scope == null ? null : this.rows(scope.collection());
        if (rows == null || scope.index() < 0 || scope.index() >= rows.size()) {
            return super.bindings(scope);
        }
        final Map<String, JsonElement> values = new HashMap<>(this.globals());
        values.putAll(rows.get(scope.index()));
        return values;
    }

    private List<Map<String, JsonElement>> rows(final String collection) {
        if (BOSS_BARS.equals(collection)) {
            return this.bossBars;
        }
        return SIDEBAR_PLAYERS.equals(collection) || SIDEBAR_SCORES.equals(collection) ? this.sidebarRows : null;
    }

    /** The sidebar objective's display name and rows in display order. */
    public record Sidebar(String title, List<ScoreboardUi.Row> rows) {
        public Sidebar {
            if (rows.size() > ServerFormUi.MAX_BUTTONS) {
                throw new IllegalArgumentException("Too many sidebar rows");
            }
            rows = List.copyOf(rows);
        }
    }

}
