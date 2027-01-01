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

/**
 * Every chat line draws through the authored chat_item_factory, as the native HUD does. Java chat keeps
 * the lines that hud.chat_grid_item shows, so the chat screen still lists them.
 */
public final class HudChatUi extends HudFactoryUi {

    private final String text;
    private final List<UiFactoryInstances.Instance> instances;

    public HudChatUi(final String text, final List<UiFactoryInstances.Instance> instances) {
        // The native HUD supplies the chat duration option to chat_label animations. Bedrock 1.26.60.5
        // stores chat_message_duration index 1 by default, the 10-second choice of 3, 10 and 30 seconds.
        // The chat options supply the row style. By default the background opacity is 0.7, and the
        // default typeface draws at scale 1 with line spacing round(1.0 * 10) / 10 + 0.001.
        super("chat_item_factory", "chat_item", Map.of("#on_new_death_screen", new JsonPrimitive(false),
                "$chat_item_lifetime", new JsonPrimitive(10), "$chat_background_opacity", new JsonPrimitive(0.7F),
                "$chat_font_type", new JsonPrimitive("default"), "$chat_font_scale_factor", new JsonPrimitive(1F),
                "$chat_line_spacing", new JsonPrimitive(1.001F)));
        this.text = text;
        this.instances = List.copyOf(instances);
    }

    /** Unknown or incomplete chat declarations must retain the original message. */
    public boolean javaVisible(final JsonUiProgram program) {
        try {
            final var resolved = program.resolve("hud.chat_grid_item", new UiBindings() {

                @Override
                public boolean ownsCollection(final String name) {
                    return HudChatUi.this.ownsCollection(name);
                }

                @Override
                public String defaultCollection() {
                    return "chat_text_grid";
                }

                @Override
                public Collection collection(final String name, final Scope parent) {
                    return HudChatUi.this.collection(name, parent);
                }

                @Override
                public Map<String, JsonElement> globals() {
                    return HudChatUi.this.chatValues();
                }

                @Override
                public Map<String, JsonElement> variables(final Scope scope) {
                    return this.globals();
                }

                @Override
                public Map<String, JsonElement> bindings(final Scope scope) {
                    return this.globals();
                }

                @Override
                public String factoryKey() {
                    return "chat_item";
                }

                @Override
                public void decorate(final JsonObject node, final JsonObject control, final Map<String, JsonElement> values, final Scope scope) { }
            });
            return !resolved.requiredDefinitions().contains("hud.chat_grid_item") || resolved.root() == null
                    || !resolved.missingTemplates().isEmpty() || hasText(resolved.root());
        } catch (final RuntimeException unsupported) {
            return true;
        }
    }

    public static boolean hasContent(final JsonObject scene) {
        return scene != null && content(scene.getAsJsonObject("root"), false);
    }

    private static boolean hasText(final JsonObject node) {
        return content(node, true);
    }

    private static boolean content(final JsonObject node, final boolean textOnly) {
        if (node.has("ignored") && NativeUiExpressions.truth(node.get("ignored"))
                || node.has("visible") && !NativeUiExpressions.truth(node.get("visible"))) {
            return false;
        }
        if (JsonUiProgram.string(node, "type").equals("label") && node.has("text") && !NativeUiExpressions.text(node.get("text")).isEmpty()
                || !textOnly && JsonUiProgram.string(node, "type").equals("image") && !JsonUiProgram.string(node, "texture").isEmpty()) {
            return true;
        }
        final JsonArray children = node.getAsJsonArray("children");
        if (children != null) {
            for (final JsonElement child : children) {
                if (content(child.getAsJsonObject(), textOnly)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static UiFactoryInstances.Instance instance(final long id, final String text) {
        final JsonObject properties = new JsonObject();
        properties.addProperty("control_id", "chat_item");
        properties.addProperty("name", "chat_grid_item");
        properties.addProperty("$chat_text", text);
        properties.addProperty("#chat_text", text);
        // Like the ordinary chat row below, an authored event row reads the message as #text
        // even when its label replaces hud.chat_label's #chat_text binding with view filters.
        properties.addProperty("#text", text);
        return new UiFactoryInstances.Instance(id, properties);
    }

    @Override
    public List<UiFactoryInstances.Instance> factoryInstances(final String name, final Scope scope) {
        return name.equals("chat_item_factory") ? this.instances : null;
    }

    @Override
    public boolean ownsCollection(final String name) {
        return name.equals("chat_text_grid");
    }

    @Override
    public Collection collection(final String name, final Scope parent) {
        return name.equals("chat_text_grid") ? new Collection(List.of(this.chatValues()), Map.of()) : super.collection(name, parent);
    }

    private Map<String, JsonElement> chatValues() {
        final Map<String, JsonElement> values = new HashMap<>(this.globals());
        values.put("#chat_text", new JsonPrimitive(this.text));
        // hud.chat_label binds #chat_text to #text. A pack row that declares only its own
        // view bindings, such as MegaSMP's toast filter, still reads the message as #text.
        values.put("#text", new JsonPrimitive(this.text));
        return values;
    }

    @Override
    public Map<String, JsonElement> bindings(final Scope scope) {
        return scope != null && scope.collection().equals("chat_text_grid") ? this.chatValues() : super.bindings(scope);
    }

    @Override
    public Map<String, JsonElement> variables(final Scope scope) {
        // An event factory's property bag supplies its own text to every descendant.
        // The ordinary chat row has no factory event, and receives the current message here.
        return scope == null ? this.globals() : this.chatValues();
    }

}
