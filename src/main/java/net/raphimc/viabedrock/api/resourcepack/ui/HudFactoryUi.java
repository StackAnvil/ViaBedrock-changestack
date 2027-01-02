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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.nio.charset.StandardCharsets;

/** Resolves native HUD factories from the bundled and accepted HUD definitions. */
public abstract class HudFactoryUi implements UiBindings {

    private final Map<String, JsonElement> values;

    private final String factoryName;
    private final String controlKey;

    protected HudFactoryUi(final String factoryName, final String controlKey, final Map<String, JsonElement> controllerValues) {
        this.factoryName = factoryName;
        this.controlKey = controlKey;
        final JsonArray collection = new JsonArray();
        collection.add(controlKey);
        final var values = new HashMap<>(controllerValues);
        values.put("#hud_visible", new JsonPrimitive(true));
        values.put("#hud_alpha", new JsonPrimitive(1));
        values.put("#hud_propagate_alpha", new JsonPrimitive(true));
        values.put("#collection_length", collection);
        // root_panel/chat_stack holds the chat panel, and packs mount persistent panels in it. Outside Editor
        // mode the native HUD controller (0x144b69350) shows the chat panel and applies no Editor offset or
        // layout. A paired 1.26.60.5 capture starts the first chat row 50 GUI units down: the paper doll
        // padding is visible (0x144b6d150) and the non-centered GUI padding is not (0x144b6d070).
        final JsonArray editorOffset = new JsonArray();
        editorOffset.add(0);
        editorOffset.add(0);
        values.put("#editor_chat_offset", editorOffset);
        values.put("#editor_chat_visible", new JsonPrimitive(true));
        values.put("#editor_chat_layout_active", new JsonPrimitive(false));
        values.put("#paper_doll_visible", new JsonPrimitive(true));
        values.put("#hud_visible_not_centered", new JsonPrimitive(false));
        this.values = Map.copyOf(values);
    }

    public JsonObject resolve(final JsonUiProgram program) {
        return this.resolveFactoryScene(program).scene();
    }

    /** Distinguish a hidden or omitted HUD factory from a scene the frontend cannot resolve. */
    public FactoryScene resolveFactoryScene(final JsonUiProgram program) {
        try {
            return this.resolveScene(program);
        } catch (final RuntimeException unsupported) {
            return new FactoryScene(null, false);
        }
    }

    private FactoryScene resolveScene(final JsonUiProgram program) {
        final JsonUiProgram.Resolution resolution = this.resolution(program, this.factoryName);
        final JsonObject root = this.factoryBranches(resolution.root());
        if (!resolution.missingTemplates().isEmpty()) {
            return new FactoryScene(null, false);
        }
        if (root == null) {
            return new FactoryScene(null, resolution.root() != null && program.customizes("ui/hud_screen.json"));
        }
        final JsonObject scene = new JsonObject();
        scene.addProperty("format", 1);
        scene.add("root", root);
        if (scene.toString().getBytes(StandardCharsets.UTF_8).length > JsonUiProgram.MAX_PAYLOAD_BYTES) {
            return new FactoryScene(null, false);
        }
        return new FactoryScene(scene, false);
    }

    /** HUD factories live in the HUD screen. Other overlay screens override where their factory is hosted. */
    protected JsonUiProgram.Resolution resolution(final JsonUiProgram program, final String factoryName) {
        return program.resolveHudFactory(factoryName, this);
    }

    private JsonObject factoryBranches(final JsonObject node) {
        if (node == null || node.has("ignored") && NativeUiExpressions.truth(node.get("ignored"))
                || node.has("visible") && !NativeUiExpressions.truth(node.get("visible"))) {
            return null;
        }
        final JsonArray children = node.getAsJsonArray("children");
        final boolean factory = this.factoryName.equals(node.has("factory_name") ? node.get("factory_name").getAsString() : "");
        // The program kept a stack panel's earlier siblings, which draw nothing, for the factory's position.
        final boolean stack = "stack_panel".equals(JsonUiProgram.string(node, "type"));
        final JsonArray selected = new JsonArray();
        final JsonArray before = new JsonArray();
        if (children != null) {
            for (final JsonElement child : children) {
                final JsonObject branch = factory ? visibleBranch(child.getAsJsonObject()) : this.factoryBranches(child.getAsJsonObject());
                if (branch != null) {
                    selected.addAll(before);
                    before.asList().clear();
                    // A standalone HUD factory creates controls in its parent. A panel with a factory still lays them out.
                    if (!factory && "factory".equals(JsonUiProgram.string(branch, "type"))
                            && this.factoryName.equals(JsonUiProgram.string(branch, "factory_name"))) {
                        selected.addAll(branch.getAsJsonArray("children"));
                    } else {
                        selected.add(branch);
                    }
                } else if (stack && !factory) {
                    before.add(child);
                }
            }
        }
        if (selected.isEmpty() && !factory) {
            return null;
        }
        final JsonObject result = node.deepCopy();
        result.add("children", selected);
        return result;
    }

    private static JsonObject visibleBranch(final JsonObject node) {
        if (node.has("ignored") && NativeUiExpressions.truth(node.get("ignored"))
                || node.has("visible") && !NativeUiExpressions.truth(node.get("visible"))) {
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
    public boolean ownsCollection(final String name) {
        return false;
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
        return this.controlKey;
    }

    @Override
    public void decorate(final JsonObject node, final JsonObject control, final Map<String, JsonElement> resolved, final Scope scope) {
    }

    public record FactoryScene(JsonObject scene, boolean omitted) {
    }

}
