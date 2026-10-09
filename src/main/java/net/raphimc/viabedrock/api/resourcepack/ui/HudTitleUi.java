/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack.ui;

import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import java.util.List;
import java.util.Map;
import java.nio.charset.StandardCharsets;

/** Resolves native title factories from the bundled and accepted HUD definitions. */
public final class HudTitleUi implements UiBindings {

    private final Map<String, JsonElement> values;

    public HudTitleUi(final String title, final String subtitle, final int fadeIn, final int stay, final int fadeOut) {
        final JsonArray collection = new JsonArray();
        collection.add("hud_title_text");
        this.values = Map.ofEntries(
                Map.entry("#hud_title_text_string", new JsonPrimitive(title)),
                Map.entry("#hud_subtitle_text_string", new JsonPrimitive(subtitle)),
                Map.entry("#hud_visible", new JsonPrimitive(true)),
                Map.entry("#hud_alpha", new JsonPrimitive(1)),
                Map.entry("#hud_propagate_alpha", new JsonPrimitive(true)),
                Map.entry("#collection_length", collection),
                Map.entry("$title_text", new JsonPrimitive(title)),
                Map.entry("$subtitle_text", new JsonPrimitive(subtitle)),
                Map.entry("$subtitle_initially_visible", new JsonPrimitive(!subtitle.isEmpty())),
                Map.entry("$title_alpha", new JsonPrimitive(0.6)),
                Map.entry("$title_shadow", new JsonPrimitive(false)),
                Map.entry("$title_fade_in_time", new JsonPrimitive(fadeIn / 20D)),
                Map.entry("$title_stay_time", new JsonPrimitive(stay / 20D)),
                Map.entry("$title_fade_out_time", new JsonPrimitive(fadeOut / 20D)));
    }

    public JsonObject resolve(final JsonUiProgram program) {
        try {
            return this.resolveTitle(program);
        } catch (final RuntimeException unsupported) {
            return null;
        }
    }

    private JsonObject resolveTitle(final JsonUiProgram program) {
        final JsonUiProgram.Resolution resolution = program.resolveFactory("hud.root_panel", "hud_title_text_factory", this);
        final JsonObject root = titleBranches(resolution.root());
        if (root == null || !resolution.missingTemplates().isEmpty()) {
            return null;
        }
        final JsonObject scene = new JsonObject();
        scene.addProperty("format", 1);
        scene.add("root", root);
        if (scene.toString().getBytes(StandardCharsets.UTF_8).length > JsonUiProgram.MAX_PAYLOAD_BYTES) {
            return null;
        }
        return scene;
    }

    private static JsonObject titleBranches(final JsonObject node) {
        if (node == null || node.has("ignored") && node.get("ignored").getAsBoolean()
                || node.has("visible") && !node.get("visible").getAsBoolean()) {
            return null;
        }
        final JsonArray children = node.getAsJsonArray("children");
        final boolean factory = "hud_title_text_factory".equals(node.has("factory_name") ? node.get("factory_name").getAsString() : "");
        final JsonArray selected = new JsonArray();
        if (children != null) {
            for (final JsonElement child : children) {
                final JsonObject branch = factory ? visibleBranch(child.getAsJsonObject()) : titleBranches(child.getAsJsonObject());
                if (branch != null) {
                    selected.add(branch);
                }
            }
        }
        if (selected.isEmpty()) {
            return null;
        }
        final JsonObject result = node.deepCopy();
        result.add("children", selected);
        return result;
    }

    private static JsonObject visibleBranch(final JsonObject node) {
        if (node.has("ignored") && node.get("ignored").getAsBoolean()
                || node.has("visible") && !node.get("visible").getAsBoolean()) {
            return null;
        }
        return node;
    }

    @Override
    public Map<String, JsonElement> globals() {
        return this.values;
    }

    @Override
    public String defaultCollection() {
        return "";
    }

    @Override
    public Collection collection(final String name, final Scope parent) {
        return new Collection(List.of(), Map.of());
    }

    @Override
    public Map<String, JsonElement> variables(final Scope scope) {
        return this.values;
    }

    @Override
    public Map<String, JsonElement> bindings(final Scope scope) {
        return this.values;
    }

    @Override
    public String factoryKey() {
        return "hud_title_text";
    }

    @Override
    public void decorate(final JsonObject node, final JsonObject control, final Map<String, JsonElement> resolved, final Scope scope) {
    }

}
