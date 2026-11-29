/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack.ui;

import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;

/**
 * Evaluates native data-driven UI root definitions ({@code ddui/root/*.json}) against the client data stores.
 * Bedrock 1.26.60 renders them on the OreUI {@code /gameplay/data-driven} route: {@code Context} selects
 * {@code $.<store>.<property>}, {@code Context.List} repeats its children for each list entry as {@code [index]},
 * {@code Visibility} hides its children, and {@code Form.*} components bind getters, setters and actions by path.
 */
public final class DataDrivenScreenUi {

    public static final String ROOT = "ddui/root/";
    private static final int MAX_DEPTH = 64;
    private static final int MAX_ELEMENTS = 512;
    private static final Set<String> CONTAINERS = Set.of("Form.Panel", "Form.ScrollView", "Form.HorizontalStack", "Panel");
    private static final Set<String> OPERATIONS = Set.of("getString", "getBoolean", "getNumber", "getObjectArray", "getObject",
            "setString", "setBoolean", "setNumber", "action", "closeAction");

    private final Map<String, JsonArray> definitions = new HashMap<>();

    /** Later layers replace earlier definitions with the same identifier, like a resource-pack stack. */
    public DataDrivenScreenUi(final List<Map<String, byte[]>> bottomToTop) {
        for (final Map<String, byte[]> files : bottomToTop) {
            files.forEach((path, bytes) -> {
                if (!path.startsWith(ROOT) || !path.endsWith(".json") || bytes.length > 1024 * 1024) {
                    return;
                }
                try {
                    final JsonObject root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8))
                            .getAsJsonObject().getAsJsonObject("minecraft:ui-root");
                    final String identifier = root.getAsJsonObject("description").get("identifier").getAsString();
                    this.definitions.put(identifier, root.getAsJsonObject("layout").getAsJsonArray("markup"));
                } catch (final RuntimeException malformed) {
                    // Native clients skip a definition that fails to parse.
                }
            });
        }
    }

    /** The built-in DDUI pack below the accepted resource packs. */
    public static DataDrivenScreenUi of(final Collection<ResourcePack> bottomToTop) {
        final List<Map<String, byte[]>> layers = new ArrayList<>();
        layers.add(JsonUiProgram.builtinFiles());
        for (final ResourcePack pack : bottomToTop) {
            final Map<String, byte[]> files = new LinkedHashMap<>();
            for (final String path : pack.content().getFilesDeep(ROOT, ".json")) {
                final byte[] bytes = pack.content().get(path);
                if (bytes != null) {
                    files.put(path, bytes);
                }
            }
            layers.add(files);
        }
        return new DataDrivenScreenUi(layers);
    }

    public boolean defines(final String screenId) {
        return this.definitions.containsKey(screenId);
    }

    /** Returns null when no pack defines the screen. */
    public Form resolve(final String screenId, final Long instanceId, final Values values, final UnaryOperator<String> text) {
        final JsonArray markup = this.definitions.get(screenId);
        if (markup == null) {
            return null;
        }
        final Evaluation evaluation = new Evaluation(instanceId, values, text);
        for (final JsonElement node : markup) {
            evaluation.node(node, "$", 0);
        }
        return new Form(evaluation.title, List.copyOf(evaluation.elements), evaluation.close);
    }

    public interface Values {
        Object get(String dataStore, String property, String path);
    }

    /** A setter or action path inside one data store property. */
    public record Binding(String dataStore, String property, String path) {
    }

    public record Form(String title, List<Element> elements, Binding close) {
    }

    public sealed interface Element permits Text, Divider, Spacing, Button, Toggle, Slider, Dropdown, TextField {
    }

    public record Text(String text, boolean header) implements Element {
    }

    public record Divider() implements Element {
    }

    public record Spacing() implements Element {
    }

    public record Button(String label, String tooltip, Binding action, boolean closes, boolean disabled) implements Element {
    }

    public record Toggle(String label, String description, Binding binding, boolean value, boolean disabled) implements Element {
    }

    public record Slider(String label, String description, Binding binding, double value, double min, double max, double step,
                         boolean disabled) implements Element {
    }

    public record Dropdown(String label, String description, Binding binding, double value, List<Option> options,
                           boolean disabled) implements Element {
    }

    public record Option(String label, double value) {
    }

    public record TextField(String label, String description, Binding binding, String value, boolean disabled) implements Element {
    }

    private record Reference(String dataStore, String property, String path, String operation) {
    }

    private static final class Evaluation {

        private final Long instanceId;
        private final Values values;
        private final UnaryOperator<String> text;
        private final List<Element> elements = new ArrayList<>();
        private String title = "";
        private Binding close;

        private Evaluation(final Long instanceId, final Values values, final UnaryOperator<String> text) {
            this.instanceId = instanceId;
            this.values = values;
            this.text = text;
        }

        private void node(final JsonElement element, final String context, final int depth) {
            if (depth > MAX_DEPTH || this.elements.size() >= MAX_ELEMENTS || !element.isJsonObject()) {
                return;
            }
            final JsonObject node = element.getAsJsonObject();
            final String component = node.has("component") ? node.get("component").getAsString() : "";
            final JsonObject attribs = node.has("attribs") && node.get("attribs").isJsonObject()
                    ? node.getAsJsonObject("attribs") : new JsonObject();
            final JsonArray children = node.has("children") && node.get("children").isJsonArray()
                    ? node.getAsJsonArray("children") : new JsonArray();
            switch (component) {
                case "Context" -> this.children(children, this.path(attribs.get("data"), context), depth);
                case "Context.List" -> {
                    final String list = this.path(attribs.get("data"), context);
                    final Reference reference = reference(list);
                    if (reference != null && this.values.get(reference.dataStore(), reference.property(),
                            reference.path()) instanceof List<?> entries) {
                        for (int index = 0; index < entries.size(); index++) {
                            this.children(children, list + "[" + index + "]", depth);
                        }
                    }
                }
                case "Visibility" -> {
                    if (truth(this.value(attribs, "visible", context))) {
                        this.children(children, context, depth);
                    }
                }
                case "Form.Text" -> {
                    final String value = this.string(attribs, "text", context);
                    final boolean header = "header".equals(this.value(attribs, "type", context));
                    if (header && this.title.isEmpty() && this.elements.isEmpty()) {
                        this.title = value;
                    } else {
                        this.elements.add(new Text(value, header));
                    }
                }
                case "Form.CloseButton" -> this.close = this.binding(attribs, "onClick", context);
                case "Form.Spacing", "Panel.Spacing" -> this.elements.add(new Spacing());
                case "Form.Divider" -> this.elements.add(new Divider());
                case "Form.Button" -> {
                    final Reference action = this.reference(attribs, "onClick", context);
                    this.elements.add(new Button(this.string(attribs, "label", context), this.string(attribs, "tooltip", context),
                            action == null ? null : new Binding(action.dataStore(), action.property(), action.path()),
                            action != null && action.operation().equals("closeAction"), truth(this.value(attribs, "disabled", context))));
                }
                case "Form.Switch" -> this.elements.add(new Toggle(this.string(attribs, "title", context),
                        this.string(attribs, "description", context), this.binding(attribs, "onChange", context),
                        truth(this.value(attribs, "value", context)), truth(this.value(attribs, "disabled", context))));
                case "Form.Slider" -> {
                    // OreUI defaults a missing range to 0..100 and a missing or zero step to 1.
                    final double step = number(this.value(attribs, "step", context), 1);
                    this.elements.add(new Slider(this.string(attribs, "title", context), this.string(attribs, "description", context),
                            this.binding(attribs, "onChange", context), number(this.value(attribs, "value", context), 0),
                            number(this.value(attribs, "minValue", context), 0), number(this.value(attribs, "maxValue", context), 100),
                            step == 0 ? 1 : step, truth(this.value(attribs, "disabled", context))));
                }
                case "Form.Dropdown" -> {
                    final List<Option> options = new ArrayList<>();
                    if (this.value(attribs, "options", context) instanceof List<?> entries) {
                        for (int index = 0; index < entries.size(); index++) {
                            if (entries.get(index) instanceof Map<?, ?> option) {
                                options.add(new Option(this.text.apply(option.get("label") instanceof String label ? label : ""),
                                        number(option.get("value"), index)));
                            }
                        }
                    }
                    this.elements.add(new Dropdown(this.string(attribs, "label", context), this.string(attribs, "description", context),
                            this.binding(attribs, "onChange", context), number(this.value(attribs, "value", context), 0),
                            List.copyOf(options), truth(this.value(attribs, "disabled", context))));
                }
                case "Form.TextField" -> this.elements.add(new TextField(this.string(attribs, "label", context),
                        this.string(attribs, "description", context), this.binding(attribs, "onChange", context),
                        this.string(attribs, "value", context), truth(this.value(attribs, "disabled", context))));
                default -> {
                    if (CONTAINERS.contains(component)) {
                        this.children(children, context, depth);
                    }
                }
            }
        }

        private void children(final JsonArray children, final String context, final int depth) {
            if (context == null) {
                return;
            }
            for (final JsonElement child : children) {
                this.node(child, context, depth + 1);
            }
        }

        private String path(final JsonElement data, final String context) {
            if (data == null || !data.isJsonObject()) {
                return null;
            }
            final JsonObject object = data.getAsJsonObject();
            if (object.has("$path")) {
                final String path = object.get("$path").getAsString();
                return this.instanceId == null ? path : path.replace("{instanceId}", Long.toString(this.instanceId));
            }
            if (object.has("$relativePath") && context != null) {
                return context + object.get("$relativePath").getAsString().substring(1);
            }
            return null;
        }

        private Object value(final JsonObject attribs, final String name, final String context) {
            return this.evaluate(attribs.get(name), context);
        }

        private Object evaluate(final JsonElement value, final String context) {
            if (value == null || value.isJsonNull()) {
                return null;
            }
            if (value.isJsonPrimitive()) {
                final JsonPrimitive primitive = value.getAsJsonPrimitive();
                return primitive.isBoolean() ? primitive.getAsBoolean()
                        : primitive.isNumber() ? primitive.getAsDouble() : primitive.getAsString();
            }
            if (value.isJsonObject() && value.getAsJsonObject().has("$not")) {
                return !truth(this.evaluate(value.getAsJsonObject().get("$not"), context));
            }
            final Reference reference = reference(this.path(value, context));
            if (reference == null || !reference.operation().startsWith("get")) {
                return null;
            }
            return this.values.get(reference.dataStore(), reference.property(), reference.path());
        }

        private String string(final JsonObject attribs, final String name, final String context) {
            return this.value(attribs, name, context) instanceof String value ? this.text.apply(value) : "";
        }

        private Reference reference(final JsonObject attribs, final String name, final String context) {
            final Reference reference = reference(this.path(attribs.get(name), context));
            return reference == null || reference.operation().startsWith("get") ? null : reference;
        }

        private Binding binding(final JsonObject attribs, final String name, final String context) {
            final Reference reference = this.reference(attribs, name, context);
            return reference == null ? null : new Binding(reference.dataStore(), reference.property(), reference.path());
        }

        private static Reference reference(final String path) {
            if (path == null || !path.startsWith("$.")) {
                return null;
            }
            final String[] parts = path.substring(2).split("\\.", -1);
            if (parts.length < 2) {
                return null;
            }
            int end = parts.length;
            String operation = "";
            if (end > 2 && OPERATIONS.contains(parts[end - 1])) {
                operation = parts[--end];
            }
            return new Reference(parts[0], parts[1], String.join(".", List.of(parts).subList(2, end)), operation);
        }

        private static boolean truth(final Object value) {
            return value instanceof Boolean bool ? bool : value instanceof Number number && number.doubleValue() != 0;
        }

        private static double number(final Object value, final double fallback) {
            return value instanceof Number number ? number.doubleValue() : fallback;
        }

    }

}
