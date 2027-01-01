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

import com.viaversion.viaversion.libs.gson.JsonParser;
import net.pistonmaster.stackanvil.forms.ServerForms;
import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParseException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

/** Form response identities and presentation over the shared JSON UI program. */
public final class ServerFormUi {

    public static final int MAX_BUTTONS = ServerForms.MAX_BUTTONS;
    private static final int MAX_EXPANDED_BYTES = 16 << 20;
    private final JsonUiProgram program;

    public ServerFormUi(final ResourcePackStorage storage) {
        this(storage.getJsonUiProgram());
    }

    public ServerFormUi(final JsonUiProgram program) {
        this.program = program;
    }

    public ServerFormUi(final List<Map<String, byte[]>> layers) {
        this(new JsonUiProgram(layers));
    }

    public ServerFormUi(final List<Map<String, byte[]>> layers, final UnaryOperator<String> translator) {
        this(new JsonUiProgram(layers, translator));
    }

    public JsonObject resolve(final JsonObject form, final JsonArray values, final Set<Integer> expanded) {
        try {
            return this.resolveScene(form, values, expanded);
        } catch (final IllegalArgumentException | IllegalStateException | JsonParseException unsupported) {
            return null;
        }
    }

    public JsonObject resolve(final JsonObject form) {
        return this.resolve(form, url -> true);
    }

    /**
     * Resolves an action form whose URL button images are still loading where {@code loaded} rejects them. Native
     * forms publish {@code 'loading'} as the button texture until the download succeeds, and keep it after a failure.
     */
    public JsonObject resolve(final JsonObject form, final Predicate<String> loaded) {
        try {
            return this.resolveScene(form, null, Set.of(), loaded);
        } catch (final IllegalArgumentException | IllegalStateException | JsonParseException unsupported) {
            return null;
        }
    }

    JsonObject resolveScene(final JsonObject form) {
        return this.resolveScene(form, null, Set.of(), url -> true);
    }

    private JsonObject resolveScene(final JsonObject form, final JsonArray values, final Set<Integer> expanded) {
        return this.resolveScene(form, values, expanded, url -> true);
    }

    private static JsonObject confirmation(final JsonObject source) {
        final JsonObject form = source.deepCopy();
        final JsonArray buttons = new JsonArray();
        for (final String key : List.of("button1", "button2")) {
            final JsonObject button = new JsonObject();
            button.addProperty("type", "button");
            button.addProperty("text", string(source, key));
            buttons.add(button);
        }
        form.add("elements", buttons);
        return form;
    }

    private JsonObject resolveScene(final JsonObject source, final JsonArray values, final Set<Integer> expanded,
                                    final Predicate<String> loaded) {
        final boolean modal = "modal".equals(string(source, "type"));
        final JsonObject form = modal ? confirmation(source) : source;
        final boolean custom = "custom_form".equals(string(form, "type"));
        final String collection = custom ? "content" : "elements";
        if ((!modal && !custom && !"form".equals(string(form, "type"))) || !form.has(collection)
                || !form.get(collection).isJsonArray() || form.getAsJsonArray(collection).size() > MAX_BUTTONS) {
            return null;
        }
        for (final JsonElement element : form.getAsJsonArray(collection)) {
            if (!element.isJsonObject() || !(custom ? ServerForms.CUSTOM_TYPES : ServerForms.ACTION_TYPES)
                    .contains(string(element.getAsJsonObject(), "type"))) {
                return null;
            }
        }
        if (custom && expanded.stream().anyMatch(index -> index < 0 || index >= form.getAsJsonArray(collection).size()
                || !Set.of("dropdown", "multiselect").contains(string(form.getAsJsonArray(collection).get(index).getAsJsonObject(), "type")))) {
            throw new IllegalArgumentException("Invalid expanded custom form input");
        }
        final FormBindings bindings = new FormBindings(form, custom ? responseValues(form, values) : null, expanded, this.program::translate, loaded);
        final JsonUiProgram.Resolution resolution = modal
                ? this.program.resolveScreen("common.base_screen", "popup_dialog.modal_dialog_popup", bindings)
                : this.program.resolveScreen("server_form.third_party_server_screen", "server_form.main_screen_content", bindings);
        final JsonObject root = resolution.root();
        if (root == null || modal && !bindings.actions.equals(Set.of(0, 1))) {
            return null;
        }
        final JsonArray textInputs = bindings.actionTextInputs();
        if (!custom && bindings.actions.isEmpty()) {
            if (!resolution.missingTemplates().isEmpty() || !(onlyEmptySelections(root) || displayOnly(root)
                    || !textInputs.isEmpty() && hasTextSubmission(root))) {
                return null;
            }
            root.addProperty("empty_action_collection", true);
        }
        final JsonObject scene = new JsonObject();
        scene.addProperty("format", custom ? 2 : 1);
        scene.addProperty("force_render_below", resolution.forceRenderBelow());
        scene.add("root", root);
        if (!custom) {
            if (textInputs.isEmpty()) {
                removeActionTextControls(root);
            } else {
                for (final JsonElement input : textInputs) {
                    final JsonObject entry = input.getAsJsonObject();
                    final String placeholder = actionTextPlaceholder(root, entry.get("index").getAsInt());
                    entry.addProperty("placeholder", placeholder == null ? "" : placeholder);
                }
                scene.add("text_inputs", textInputs);
            }
        }
        if (custom) {
            scene.add("inputs", bindings.inputs());
            scene.add("values", bindings.state.deepCopy());
            final JsonArray opened = new JsonArray();
            expanded.stream().sorted().forEach(opened::add);
            scene.add("expanded", opened);
        }
        final JsonObject fallback = new JsonObject();
        fallback.add("title", form.get("title"));
        final List<String> content = new ArrayList<>();
        content.add(string(form, "content"));
        final JsonArray fallbackButtons = new JsonArray();
        for (final JsonElement entry : form.getAsJsonArray(collection)) {
            final JsonObject element = entry.getAsJsonObject();
            if ("button".equals(string(element, "type"))) {
                final JsonObject button = element.deepCopy();
                button.addProperty("text", this.program.translate(string(element, "text")));
                fallbackButtons.add(button);
            } else if (!string(element, "text").isBlank()) {
                content.add(string(element, "text"));
            }
        }
        fallback.addProperty("content", String.join("\n", content));
        fallback.add("buttons", fallbackButtons);
        scene.add("fallback", fallback);
        final JsonArray missing = new JsonArray();
        resolution.missingTemplates().forEach(missing::add);
        scene.add("missing_templates", missing);
        final int expandedBytes = scene.toString().getBytes(StandardCharsets.UTF_8).length;
        if (expandedBytes > MAX_EXPANDED_BYTES) {
            throw new IllegalArgumentException("UI scene exceeds the local expansion limit");
        }
        return scene;
    }

    // A pack can replace the response collection with a static display that the player closes with Escape.
    // Do not mistake a failed or hidden response selector for such a layout.
    private static boolean displayOnly(final JsonObject root) {
        final var pending = new ArrayDeque<JsonObject>();
        pending.push(root);
        boolean content = false;
        while (!pending.isEmpty()) {
            final JsonObject node = pending.pop();
            if (node.has("collection_name") || node.has("factory_name") || node.has("collection_index")
                    || node.has("visible") && !node.get("visible").getAsBoolean()) {
                return false;
            }
            switch (string(node, "type")) {
                case "panel", "stack_panel", "screen" -> { }
                case "input_panel" -> {
                    if (!panoramaPanel(node)) {
                        return false;
                    }
                }
                case "custom", "image", "label" -> content = true;
                default -> {
                    return false;
                }
            }
            if (node.has("children")) {
                for (final JsonElement child : node.getAsJsonArray("children")) {
                    pending.push(child.getAsJsonObject());
                }
            }
        }
        return content;
    }

    private static boolean panoramaPanel(final JsonObject panel) {
        final String name = string(panel, "name");
        final String button = string(panel, "gesture_tracking_button");
        if (name.isEmpty() || button.isEmpty() || !panel.has("children") || !panel.has("button_mappings")
                || !panel.get("button_mappings").isJsonArray() || panel.getAsJsonArray("button_mappings").size() != 1) {
            return false;
        }
        final JsonElement entry = panel.getAsJsonArray("button_mappings").get(0);
        if (!entry.isJsonObject()) {
            return false;
        }
        final JsonObject mapping = entry.getAsJsonObject();
        if (!"button.menu_select".equals(string(mapping, "from_button_id")) || !button.equals(string(mapping, "to_button_id"))
                || !"pressed".equals(string(mapping, "mapping_type")) || mapping.has("ignored") && mapping.get("ignored").getAsBoolean()) {
            return false;
        }
        for (final JsonElement child : panel.getAsJsonArray("children")) {
            final JsonObject image = child.getAsJsonObject();
            if ("panorama_renderer".equals(string(image, "renderer")) && name.equals(string(image, "gesture_source"))) {
                return true;
            }
        }
        return false;
    }

    // Each selected layout must account for its missing actions. Reject unknown selectors
    // and missing branches even if a sibling has an intentionally empty list.
    private static boolean onlyEmptySelections(final JsonObject root) {
        final var pending = new ArrayDeque<JsonObject>();
        pending.push(root);
        boolean selected = false;
        while (!pending.isEmpty()) {
            final JsonObject node = pending.pop();
            if (node.has("visible") && !node.get("visible").getAsBoolean()) {
                continue;
            }
            if ("collection_panel".equals(string(node, "type")) && node.has("factory_name")) {
                final JsonObject properties = node.getAsJsonObject("property_bag");
                final JsonElement entries = properties == null ? null : properties.get(string(node, "collection_length"));
                if (entries == null || !entries.isJsonArray()) {
                    return false;
                }
                final JsonArray children = node.getAsJsonArray("children");
                if (entries.getAsJsonArray().size() != (children == null ? 0 : children.size())) {
                    return false;
                }
                if (children != null) {
                    for (final JsonElement child : children) {
                        if (!onlyEmptySelections(child.getAsJsonObject())) {
                            return false;
                        }
                    }
                }
                selected = true;
                continue;
            }
            if ("form_buttons".equals(string(node, "collection_name")) && node.has("empty_action_collection")
                    && node.get("empty_action_collection").getAsBoolean()) {
                selected = true;
            }
            if (node.has("children")) {
                for (final JsonElement child : node.getAsJsonArray("children")) {
                    pending.push(child.getAsJsonObject());
                }
            }
        }
        return selected;
    }

    private static boolean hasTextSubmission(final JsonObject root) {
        final var pending = new ArrayDeque<JsonObject>();
        pending.push(root);
        boolean field = false;
        boolean submit = false;
        while (!pending.isEmpty()) {
            final JsonObject node = pending.pop();
            if (node.has("visible") && !NativeUiExpressions.truth(node.get("visible"))
                    || node.has("enabled") && !NativeUiExpressions.truth(node.get("enabled"))) {
                continue;
            }
            field |= "edit_box".equals(string(node, "type")) && node.has("input");
            submit |= "submit".equals(string(node, "command"));
            if (field && submit) {
                return true;
            }
            if (node.has("children")) {
                for (final JsonElement child : node.getAsJsonArray("children")) {
                    pending.push(child.getAsJsonObject());
                }
            }
        }
        return false;
    }

    /** Without one unambiguous submitted value, action-form edit boxes and submit controls stay inert. */
    private static void removeActionTextControls(final JsonObject node) {
        if ("edit_box".equals(string(node, "type"))) {
            node.remove("input");
        }
        if ("submit".equals(string(node, "command"))) {
            node.remove("command");
        }
        if (node.has("children")) {
            for (final JsonElement child : node.getAsJsonArray("children")) {
                removeActionTextControls(child.getAsJsonObject());
            }
        }
    }

    /** The authored placeholder label text of the edit box that holds an action-form text value. */
    private static String actionTextPlaceholder(final JsonObject node, final int index) {
        if ("edit_box".equals(string(node, "type")) && node.has("input")
                && node.getAsJsonObject("input").get("index").getAsInt() == index) {
            final JsonObject label = descendant(node, string(node, "place_holder_control"));
            return label == null ? "" : string(label, "text");
        }
        if (node.has("children")) {
            for (final JsonElement child : node.getAsJsonArray("children")) {
                final String placeholder = actionTextPlaceholder(child.getAsJsonObject(), index);
                if (placeholder != null) {
                    return placeholder;
                }
            }
        }
        return null;
    }

    private static JsonObject descendant(final JsonObject node, final String name) {
        if (name.isEmpty() || !node.has("children")) {
            return null;
        }
        for (final JsonElement entry : node.getAsJsonArray("children")) {
            final JsonObject child = entry.getAsJsonObject();
            if (name.equals(string(child, "name"))) {
                return child;
            }
            final JsonObject found = descendant(child, name);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /**
     * The length limit of each submitted action-form text value, in response order. An empty list means that the
     * action form responds only with button ordinals.
     */
    public static List<Integer> actionTextLimits(final JsonObject scene) {
        if (scene == null || !scene.has("text_inputs")) {
            return List.of();
        }
        final JsonArray inputs = scene.getAsJsonArray("text_inputs");
        final List<Integer> limits = new ArrayList<>();
        for (int index = 0; index < inputs.size(); index++) {
            final JsonObject input = inputs.get(index).getAsJsonObject();
            final int maxLength = input.get("max_length").getAsInt();
            if (input.get("index").getAsInt() != index || maxLength < 0 || maxLength > FormBindings.MAX_ACTION_TEXT_LENGTH) {
                throw new IllegalArgumentException("Invalid action form text inputs");
            }
            if (!input.has("local") || !input.get("local").getAsBoolean()) {
                limits.add(maxLength);
            }
        }
        return List.copyOf(limits);
    }

    public static JsonArray responseValues(final JsonObject form, final JsonArray values) {
        // ViaVersion shades Gson. Keep its JSON types at the protocol boundary.
        final String result = ServerForms.responseValues(form.toString(), values == null ? null : values.toString());
        return JsonParser.parseString(result).getAsJsonArray();
    }

    public static Presentation presentation(final JsonObject scene) {
        final Map<Integer, String> labels = new LinkedHashMap<>();
        final List<String> prose = new ArrayList<>();
        final JsonObject root = scene.getAsJsonObject("root");
        validateProjection(root, 0, new int[1]);
        project(root, labels, prose);
        final JsonArray buttons = scene.getAsJsonObject("fallback").getAsJsonArray("buttons");
        labels.replaceAll((index, caption) -> caption.isBlank() && index < buttons.size()
                ? string(buttons.get(index).getAsJsonObject(), "text") : caption);
        final String title = prose.isEmpty() ? string(scene.getAsJsonObject("fallback"), "title") : prose.removeFirst();
        return new Presentation(title, String.join("\n\n", prose), Collections.unmodifiableMap(labels));
    }

    private static void validateProjection(final JsonObject node, final int depth, final int[] count) {
        if (depth > 64 || ++count[0] > JsonUiProgram.MAX_NODES) {
            throw new IllegalArgumentException("Form projection exceeds scene limits");
        }
        if (node.has("children")) {
            for (final JsonElement child : node.getAsJsonArray("children")) {
                validateProjection(child.getAsJsonObject(), depth + 1, count);
            }
        }
    }

    private static void project(final JsonObject node, final Map<Integer, String> labels, final List<String> prose) {
        if (node.has("visible") && !NativeUiExpressions.truth(node.get("visible"))) {
            return;
        }
        if (node.has("action")) {
            final int index = node.get("action").getAsInt();
            if (index >= 0) {
                final List<String> text = new ArrayList<>();
                captions(node, text);
                final String caption = String.join("\n", text);
                labels.merge(index, caption, (earlier, later) -> earlier.isBlank() ? later : earlier);
            }
            return;
        }
        if ("label".equals(string(node, "type")) && !string(node, "text").isBlank()) {
            prose.add(string(node, "text"));
        }
        if (node.has("children")) {
            for (final JsonElement child : node.getAsJsonArray("children")) {
                project(child.getAsJsonObject(), labels, prose);
            }
        }
    }

    private static void captions(final JsonObject node, final List<String> text) {
        if (node.has("visible") && !NativeUiExpressions.truth(node.get("visible"))) {
            return;
        }
        if ("label".equals(string(node, "type")) && !string(node, "text").isBlank()) {
            final String caption = string(node, "text");
            if (!text.contains(caption)) {
                text.add(caption);
            }
        }
        if (node.has("children")) {
            for (final JsonElement child : node.getAsJsonArray("children")) {
                captions(child.getAsJsonObject(), text);
            }
        }
    }

    private static String string(final JsonObject object, final String key) {
        return JsonUiProgram.string(object, key);
    }

    public record Presentation(String title, String content, Map<Integer, String> buttons) { }

}
