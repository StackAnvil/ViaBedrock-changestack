/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack.ui;

import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonNull;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viaversion.libs.gson.JsonParseException;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.zip.ZipInputStream;
import net.raphimc.viabedrock.api.model.NativeFormMessage;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

/** Resolves loaded JSON UI controls against an individual server form, without server-specific templates. */
public final class ServerFormUi {

    public static final int MAX_NODES = 8192;
    public static final int MAX_BUTTONS = 1024;
    private static final int MAX_FILE_BYTES = 1 << 20;
    private static final Set<String> HOST_FILES = Set.of("ui/server_form.json", "ui/ui_common.json", "ui/_global_variables.json");
    private final Map<String, Definition> definitions = new LinkedHashMap<>();
    private final Map<String, JsonElement> globals = new HashMap<>();
    private final Map<String, byte[]> textureFiles = new LinkedHashMap<>();
    private boolean customized;
    private final UnaryOperator<String> translator;
    private final Map<Character, Integer> formattingColors;

    public ServerFormUi(final ResourcePackStorage storage) {
        this.translator = storage.getTexts()::translate;
        this.formattingColors = storage.getTextFormatting().colors();
        final Map<String, byte[]> builtin = Builtins.FILES;
        this.loadFiles(builtin, false);
        builtin.forEach((path, bytes) -> {
            if (path.startsWith("textures/ui/")) {
                this.textureFiles.put(path, bytes);
            }
        });
        for (final ResourcePack pack : storage.getPackStackBottomToTop()) {
            final Map<String, byte[]> files = new LinkedHashMap<>();
            for (final String path : loadedPaths(pack)) {
                final byte[] bytes = pack.content().get(path);
                if (bytes != null && bytes.length <= MAX_FILE_BYTES) {
                    files.put(path, bytes);
                }
            }
            this.loadFiles(files, storage.isServerPack(pack));
            for (final String path : pack.content().getFilesDeep("textures/ui/", "")) {
                if (safePath(path) && (path.endsWith(".png") || path.endsWith(".json"))) {
                    final byte[] bytes = pack.content().get(path);
                    if (bytes.length <= 16 * MAX_FILE_BYTES && this.textureFiles.size() < 8192) {
                        this.textureFiles.put(path, bytes);
                    }
                }
            }
        }
    }

    /** Test and tooling entry point. Files have the same load order as a resource-pack stack. */
    public ServerFormUi(final List<Map<String, byte[]>> layers) {
        this.translator = UnaryOperator.identity();
        this.formattingColors = Map.of();
        for (final Map<String, byte[]> files : layers) {
            this.loadFiles(files, true);
            files.forEach((path, bytes) -> {
                if (safePath(path) && path.startsWith("textures/ui/")
                        && (path.endsWith(".png") || path.endsWith(".json")) && bytes.length <= 16 * MAX_FILE_BYTES) {
                    this.textureFiles.put(path, bytes);
                }
            });
        }
    }

    public Map<String, byte[]> textures() {
        return Collections.unmodifiableMap(this.textureFiles);
    }

    public JsonObject resolve(final JsonObject form) {
        try {
            return this.resolveScene(form);
        } catch (final IllegalArgumentException | IllegalStateException | JsonParseException unsupported) {
            return null;
        }
    }

    JsonObject resolveScene(final JsonObject form) {
        if (!this.customized || !"form".equals(string(form, "type")) || !form.has("elements")
                || !form.get("elements").isJsonArray() || form.getAsJsonArray("elements").size() > MAX_BUTTONS) {
            return null;
        }
        for (final JsonElement element : form.getAsJsonArray("elements")) {
            if (!element.isJsonObject() || !Set.of("button", "header", "label", "divider")
                    .contains(string(element.getAsJsonObject(), "type"))) {
                return null;
            }
        }
        final Session session = new Session(form);
        final JsonObject host = this.template("server_form.third_party_server_screen", new HashSet<>());
        final String rootName = host == null ? "server_form.main_screen_content"
                : string(host, "$screen_content");
        final JsonObject root = session.expand(rootName.isEmpty() ? "server_form.main_screen_content" : rootName,
                new JsonObject(), session.initial, -1, 0);
        if (root == null || session.actions.isEmpty()) {
            return null;
        }
        final JsonObject scene = new JsonObject();
        scene.addProperty("format", 1);
        scene.add("root", root);
        final JsonObject fallback = new JsonObject();
        fallback.add("title", form.get("title"));
        final List<String> content = new ArrayList<>();
        content.add(string(form, "content"));
        final JsonArray fallbackButtons = new JsonArray();
        for (final JsonElement entry : form.getAsJsonArray("elements")) {
            final JsonObject element = entry.getAsJsonObject();
            if ("button".equals(string(element, "type"))) {
                fallbackButtons.add(element.deepCopy());
            } else if (!string(element, "text").isBlank()) {
                content.add(string(element, "text"));
            }
        }
        fallback.addProperty("content", String.join("\n", content));
        fallback.add("buttons", fallbackButtons);
        scene.add("fallback", fallback);
        final JsonArray missing = new JsonArray();
        session.missingTemplates.forEach(missing::add);
        scene.add("missing_templates", missing);
        if (scene.toString().getBytes(StandardCharsets.UTF_8).length > NativeFormMessage.MAX_PAYLOAD_BYTES) {
            throw new IllegalArgumentException("UI scene exceeds the payload limit");
        }
        return scene;
    }

    /** A Java dialog can reproduce resolved labels and source indices without the rendering channel. */
    public static Presentation presentation(final JsonObject scene) {
        final Map<Integer, String> labels = new LinkedHashMap<>();
        final List<String> prose = new ArrayList<>();
        project(scene.getAsJsonObject("root"), labels, prose);
        final String title = prose.isEmpty() ? string(scene.getAsJsonObject("fallback"), "title") : prose.removeFirst();
        return new Presentation(title, String.join("\n\n", prose), Collections.unmodifiableMap(labels));
    }

    private static void project(final JsonObject node, final Map<Integer, String> labels, final List<String> prose) {
        if (node.has("visible") && !UiExpression.truth(node.get("visible"))) {
            return;
        }
        if (node.has("action")) {
            final int index = node.get("action").getAsInt();
            if (index >= 0) {
                final List<String> text = new ArrayList<>();
                captions(node, text);
                final String caption = text.isEmpty() ? string(node, "tts_name") : String.join("\n", text);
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
        if (node.has("visible") && !UiExpression.truth(node.get("visible"))) {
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

    private void loadFiles(final Map<String, byte[]> files, final boolean server) {
        for (final Map.Entry<String, byte[]> file : files.entrySet()) {
            if (!safePath(file.getKey()) || file.getValue().length > MAX_FILE_BYTES || !file.getKey().endsWith(".json")) {
                continue;
            }
            try {
                final JsonElement parsed = JsonParser.parseString(new String(file.getValue(), StandardCharsets.UTF_8));
                if (!parsed.isJsonObject()) {
                    continue;
                }
                final JsonObject document = parsed.getAsJsonObject();
                if (file.getKey().equals("ui/_global_variables.json")) {
                    document.entrySet().forEach(entry -> this.globals.put(entry.getKey(), entry.getValue()));
                    continue;
                }
                final String namespace = string(document, "namespace");
                if (namespace.isEmpty() || namespace.length() > 128) {
                    continue;
                }
                for (final Map.Entry<String, JsonElement> entry : document.entrySet()) {
                    if (!entry.getValue().isJsonObject()) {
                        continue;
                    }
                    final String[] name = entry.getKey().split("@", 2);
                    if (this.definitions.size() >= 8192) {
                        throw new IllegalArgumentException("Too many UI definitions");
                    }
                    this.definitions.put(namespace + "." + name[0],
                            new Definition(entry.getValue().getAsJsonObject(), name.length == 2 ? (name[1].contains(".") ? name[1] : namespace + "." + name[1]) : ""));
                }
                this.customized |= server && file.getKey().equals("ui/server_form.json");
            } catch (final RuntimeException malformed) {
                // A malformed unrelated UI file cannot activate an unused control.
            }
        }
    }

    private JsonObject template(final String name, final Set<String> active) {
        final Definition definition = this.definitions.get(name);
        if (definition == null) {
            return null;
        }
        if (!active.add(name) || active.size() > 64) {
            throw new IllegalArgumentException("Recursive UI inheritance");
        }
        try {
            final JsonObject result;
            if (definition.parent.isEmpty()) {
                result = new JsonObject();
            } else {
                final JsonObject parent = this.template(definition.parent, active);
                if (parent == null) {
                    throw new MissingControlException(definition.parent);
                }
                result = parent.deepCopy();
            }
            merge(result, definition.value);
            return result;
        } finally {
            active.remove(name);
        }
    }

    private static void merge(final JsonObject target, final JsonObject source) {
        for (final Map.Entry<String, JsonElement> entry : source.entrySet()) {
            // Native controls arrays replace their inherited array. They are not concatenated.
            target.add(entry.getKey(), entry.getValue().deepCopy());
        }
    }

    private static void declarations(final JsonObject control, final Map<String, JsonElement> values) {
        for (final Map.Entry<String, JsonElement> entry : control.entrySet()) {
            if (entry.getKey().startsWith("$")) {
                final String key = entry.getKey();
                if (entry.getValue().isJsonPrimitive() && key.equals(entry.getValue().getAsString())
                        && values.containsKey(key)) {
                    continue; // A declaration that forwards itself retains its enclosing scope value.
                }
                // Keep defaults separate: an exact value in any enclosing scope takes precedence.
                values.put(key, entry.getValue());
            }
        }
        if (control.has("variables")) {
            final JsonElement variableSets = control.get("variables");
            final List<JsonElement> sets = variableSets.isJsonArray() ? variableSets.getAsJsonArray().asList() : List.of(variableSets);
            for (final JsonElement set : sets) {
                final JsonObject variables = set.getAsJsonObject();
                if (!variables.has("requires") || UiExpression.truth(resolveValue(variables.get("requires"), values, 0))) {
                    variables.entrySet().stream().filter(entry -> entry.getKey().startsWith("$"))
                            .forEach(entry -> values.put(entry.getKey(), entry.getValue()));
                }
            }
        }
    }

    private static JsonElement resolveValue(final JsonElement value, final Map<String, JsonElement> values, final int depth) {
        if (depth > 32) {
            throw new IllegalArgumentException("Recursive UI variable");
        }
        if (value == null || value.isJsonNull()) {
            return JsonNull.INSTANCE;
        }
        if (value.isJsonArray()) {
            final JsonArray result = new JsonArray();
            for (final JsonElement entry : value.getAsJsonArray()) {
                result.add(resolveValue(entry, values, depth + 1));
            }
            return result;
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            return value.deepCopy();
        }
        final String text = value.getAsString();
        if (text.startsWith("$") || text.startsWith("#")) {
            final JsonElement source = values.containsKey(text) ? values.get(text) : values.get(text + "|default");
            if (source == null) {
                return JsonNull.INSTANCE;
            }
            if (text.startsWith("#")) {
                return source; // Binding data is literal, even when a player label starts with an operator.
            }
            if (source == value) {
                throw new IllegalArgumentException("Recursive UI variable");
            }
            return resolveValue(source, values, depth + 1);
        }
        if (text.startsWith("(")) {
            return UiExpression.evaluate(text, key -> resolveValue(new JsonPrimitive(key), values, depth + 1));
        }
        return value;
    }

    private static String substitute(final String reference, final Map<String, JsonElement> values) {
        String result = reference;
        int search = 0;
        for (int count = 0; count < 32; count++) {
            final int start = result.indexOf('$', search);
            if (start < 0) {
                break;
            }
            int end = start + 1;
            while (end < result.length() && (Character.isLetterOrDigit(result.charAt(end)) || result.charAt(end) == '_')) {
                end++;
            }
            final String replacement = UiExpression.text(resolveValue(new JsonPrimitive(result.substring(start, end)), values, 0));
            if (replacement.isEmpty()) {
                // Instance names are opaque identities. An unresolved instance name does not change its explicit template.
                if (result.indexOf('@') >= end) {
                    search = end;
                    continue;
                }
                throw new IllegalArgumentException("Missing UI control variable " + result.substring(start, end));
            }
            result = result.substring(0, start) + replacement + result.substring(end);
            search = start;
        }
        return result.startsWith("@") ? result.substring(1) : result;
    }

    public static String builtinIdentity() {
        return Builtins.IDENTITY;
    }

    public static String textureId(final String path) {
        if (!safePath(path)) {
            throw new IllegalArgumentException("Invalid UI texture");
        }
        return "viabedrock:textures/server_ui/" + path.replaceAll("\\.png$", "") + ".png";
    }

    private static List<String> loadedPaths(final ResourcePack pack) {
        final Set<String> result = new LinkedHashSet<>(HOST_FILES);
        if (pack.content().contains("ui/_ui_defs.json") && pack.content().get("ui/_ui_defs.json").length <= MAX_FILE_BYTES) {
            try {
                final JsonArray paths = pack.content().getJson("ui/_ui_defs.json").getAsJsonArray("ui_defs");
                if (paths != null && paths.size() <= 512) {
                    for (final JsonElement path : paths) {
                        if (path.isJsonPrimitive() && safePath(path.getAsString()) && path.getAsString().startsWith("ui/")) {
                            result.add(path.getAsString());
                        }
                    }
                }
            } catch (final RuntimeException malformed) {
                // Invalid definitions never activate files through a directory scan.
            }
        }
        return List.copyOf(result);
    }

    private static Map<String, byte[]> builtinFiles() {
        final Map<String, byte[]> files = new LinkedHashMap<>();
        try (InputStream source = ServerFormUi.class.getResourceAsStream("/assets/viabedrock/builtin_ui.zip")) {
            if (source == null) {
                return files;
            }
            try (ZipInputStream zip = new ZipInputStream(source)) {
                int total = 0;
                for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                    if (entry.isDirectory() || !safePath(entry.getName()) || files.size() >= 4096) {
                        continue;
                    }
                    final byte[] bytes = zip.readNBytes(16 * MAX_FILE_BYTES + 1);
                    total += bytes.length;
                    if (bytes.length > 16 * MAX_FILE_BYTES || total > 64 * MAX_FILE_BYTES) {
                        throw new IOException("Bundled UI exceeds limits");
                    }
                    files.put(entry.getName(), bytes);
                }
            }
        } catch (final IOException malformed) {
            files.clear();
        }
        return files;
    }

    private static boolean safePath(final String path) {
        return path.matches("[A-Za-z0-9_./-]{1,256}") && !path.contains("..") && !path.startsWith("/");
    }

    private static String string(final JsonObject object, final String key) {
        final JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : "";
    }

    public record Presentation(String title, String content, Map<Integer, String> buttons) {
    }

    private final class Session {
        private final JsonObject form;
        private final Map<String, JsonElement> initial = new HashMap<>(ServerFormUi.this.globals);
        private final Map<String, Map<String, JsonElement>> controls = new HashMap<>();
        private final Set<Integer> actions = new HashSet<>();
        private final int[] buttonIndices;
        private final Map<Integer, Map<String, JsonElement>> engineBindings = new HashMap<>();
        private final Set<String> missingTemplates = new LinkedHashSet<>();
        private int nodes;

        private Session(final JsonObject form) {
            this.form = form;
            final JsonArray elements = form.getAsJsonArray("elements");
            this.buttonIndices = new int[elements.size()];
            final JsonArray types = new JsonArray();
            int buttonIndex = 0;
            for (int index = 0; index < elements.size(); index++) {
                final String type = string(elements.get(index).getAsJsonObject(), "type");
                types.add(type);
                this.buttonIndices[index] = type.equals("button") ? buttonIndex++ : -1;
            }
            this.initial.put("#form_button_contents", types);
            this.initial.put("#title_text", form.has("title") ? form.get("title") : new JsonPrimitive(""));
            this.initial.put("#form_text", form.has("content") ? form.get("content") : new JsonPrimitive(""));
            this.initial.put("#form_content_text", this.initial.get("#form_text"));
            this.initial.put("#form_button_length", new JsonPrimitive(form.getAsJsonArray("elements").size()));
            this.initial.put("#is_using_gamepad", new JsonPrimitive(false));
            this.initial.put("$is_console", new JsonPrimitive(false));
            this.initial.put("#is_using_touch", new JsonPrimitive(false));
        }

        private JsonObject expand(final String reference, final JsonObject overrides,
                                  final Map<String, JsonElement> inherited, final int button, final int depth) {
            if (++this.nodes > MAX_NODES || depth > 64) {
                throw new IllegalArgumentException("UI scene exceeds limits");
            }
            final String resolvedName = substitute(reference, inherited);
            final String[] parts = resolvedName.split("@", 2);
            final String name = parts[0];
            final String declaredBase = parts.length == 2 ? parts[1] : name;
            final String baseName = parts.length == 2 && !declaredBase.contains(".")
                    ? UiExpression.text(inherited.get("$__namespace")) + "." + declaredBase : declaredBase;
            final JsonObject base = ServerFormUi.this.template(baseName, new HashSet<>());
            if (base == null && parts.length == 2) {
                throw new MissingControlException(baseName);
            }
            final JsonObject control = base == null ? new JsonObject() : base;
            merge(control, overrides);
            final Map<String, JsonElement> values = new HashMap<>(inherited);
            if (base != null && baseName.contains(".")) {
                values.put("$__namespace", new JsonPrimitive(baseName.substring(0, baseName.indexOf('.'))));
            }
            values.put("#visible", new JsonPrimitive(true));
            final boolean parentVisible = !inherited.containsKey("$__effective_visible")
                    || UiExpression.truth(inherited.get("$__effective_visible"));
            values.put("#enabled", new JsonPrimitive(true));
            declarations(control, values);
            final JsonElement collectionIndex = resolveValue(control.get("collection_index"), values, 0);
            final int selectedElement;
            if (control.has("collection_index")) {
                if (!collectionIndex.isJsonPrimitive() || !collectionIndex.getAsJsonPrimitive().isNumber()
                        || collectionIndex.getAsDouble() != collectionIndex.getAsInt()) {
                    throw new IllegalArgumentException("Invalid UI collection index");
                }
                final int index = collectionIndex.getAsInt();
                selectedElement = index >= 0 && index < this.form.getAsJsonArray("elements").size() ? index : -1;
            } else {
                selectedElement = button >= 0 && button < this.form.getAsJsonArray("elements").size() ? button : -1;
            }
            final Map<String, JsonElement> engine = this.engine(selectedElement);
            for (final String property : List.of("#form_button_text", "#form_button_index", "#form_button_texture", "#form_button_texture_file_system")) {
                values.put(property, engine.get(property));
            }
            values.put("#visible", control.has("visible") ? resolveValue(control.get("visible"), values, 0) : new JsonPrimitive(true));
            values.put("#enabled", control.has("enabled") ? resolveValue(control.get("enabled"), values, 0) : new JsonPrimitive(true));
            this.bind(control, values, selectedElement);
            this.controls.put(name, new HashMap<>(values));
            if (UiExpression.truth(resolveValue(control.get("ignored"), values, 0))) {
                return null;
            }
            final boolean visible = parentVisible && UiExpression.truth(values.get("#visible"));
            values.put("$__effective_visible", new JsonPrimitive(visible));
            final JsonObject node = new JsonObject();
            node.addProperty("name", name);
            for (final Map.Entry<String, JsonElement> entry : control.entrySet()) {
                if (entry.getKey().startsWith("$") || Set.of("bindings", "variables", "controls", "factory", "property_bag", "modifications").contains(entry.getKey())) {
                    continue;
                }
                node.add(entry.getKey(), resolveValue(entry.getValue(), values, 0));
            }
            for (final String property : List.of("text", "hover_text", "texture", "texture_file_system", "visible", "enabled", "collection_length", "maximum_grid_items")) {
                if (values.containsKey("#" + property)) {
                    final JsonElement value = values.get("#" + property);
                    node.add(property, property.equals("collection_length") && value.isJsonArray()
                            ? new JsonPrimitive(value.getAsJsonArray().size()) : value);
                }
            }
            node.addProperty("visible", visible);
            if (!node.has("type")) {
                node.addProperty("type", "panel");
            }
            if (node.has("texture")) {
                final String texture = UiExpression.text(node.get("texture"));
                if (!texture.isEmpty() && "url".equals(string(node, "texture_file_system"))) {
                    final URI source = URI.create(texture);
                    if (texture.length() > 8192 || !"https".equalsIgnoreCase(source.getScheme())
                            || source.getHost() == null || source.getUserInfo() != null || source.getFragment() != null) {
                        throw new IllegalArgumentException("Unsupported UI texture URL");
                    }
                } else if (!texture.isEmpty() && safePath(texture)) {
                    node.addProperty("texture", textureId(texture));
                    final byte[] metadata = ServerFormUi.this.textureFiles.get(texture.replaceAll("\\.png$", "") + ".json");
                    if (metadata != null) {
                        final JsonElement parsed = JsonParser.parseString(new String(metadata, StandardCharsets.UTF_8));
                        if (parsed.isJsonObject()) {
                            for (final String property : List.of("nineslice_size", "base_size")) {
                                if (parsed.getAsJsonObject().has(property)) {
                                    node.add(property, parsed.getAsJsonObject().get(property));
                                }
                            }
                        }
                    }
                } else if (!texture.isEmpty()) {
                    throw new IllegalArgumentException("Unsupported UI texture path");
                }
            }
            if (node.has("anims") && node.get("anims").isJsonArray()) {
                final JsonArray tracks = new JsonArray();
                for (final JsonElement animationReference : node.getAsJsonArray("anims")) {
                    if (!animationReference.isJsonPrimitive() || !animationReference.getAsJsonPrimitive().isString() || tracks.size() >= 16) {
                        throw new IllegalArgumentException("Unsupported UI animation reference");
                    }
                    final String animationName = animationReference.getAsString().replaceFirst("^@", "");
                    final JsonObject animation;
                    try {
                        animation = ServerFormUi.this.template(animationName, new HashSet<>());
                    } catch (final MissingControlException missing) {
                        this.missingTemplates.add(missing.getMessage());
                        continue;
                    }
                    if (animation == null) {
                        this.missingTemplates.add(animationName);
                        continue;
                    }
                    final Map<String, JsonElement> animated = new HashMap<>(values);
                    declarations(animation, animated);
                    final JsonObject track = new JsonObject();
                    for (final Map.Entry<String, JsonElement> entry : animation.entrySet()) {
                        if (!entry.getKey().startsWith("$")) {
                            track.add(entry.getKey(), resolveValue(entry.getValue(), animated, 0));
                        }
                    }
                    tracks.add(track);
                }
                node.add("animation_tracks", tracks);
            }
            final String textProperty = "label".equals(string(node, "type")) ? "text"
                    : "custom".equals(string(node, "type")) && "hover_text_renderer".equals(string(node, "renderer")) ? "hover_text" : "";
            if (!textProperty.isEmpty() && node.has(textProperty) && !node.get(textProperty).isJsonNull()) {
                String text = UiExpression.text(node.get(textProperty));
                if (!node.has("localize") || UiExpression.truth(node.get("localize"))) {
                    text = ServerFormUi.this.translator.apply(text);
                }
                node.addProperty(textProperty, text);
                node.addProperty("localize", false);
                node.add(textProperty + "_component", TextUtil.textComponentToGson(TextUtil.stringToTextComponent(text, ServerFormUi.this.formattingColors)));
            }
            if (Set.of("button", "toggle").contains(string(node, "type"))) {
                String action = UiExpression.text(resolveValue(new JsonPrimitive("$pressed_button_name"), values, 0));
                if (action.isEmpty() && node.has("button_mappings") && node.get("button_mappings").isJsonArray()) {
                    for (final JsonElement mapping : node.getAsJsonArray("button_mappings")) {
                        if (mapping.isJsonObject()) {
                            final String target = string(mapping.getAsJsonObject(), "to_button_id");
                            if (target.equals("button.form_button_click") || target.equals("button.menu_exit")) {
                                action = target;
                                break;
                            }
                        }
                    }
                }
                if (action.equals("button.menu_exit")) {
                    node.addProperty("action", -1);
                } else if (action.equals("button.form_button_click") && selectedElement >= 0
                        && this.buttonIndices[selectedElement] >= 0) {
                    final int responseIndex = this.buttonIndices[selectedElement];
                    node.addProperty("action", responseIndex);
                    if (visible) {
                        this.actions.add(responseIndex);
                    }
                }
            }
            final JsonArray children = new JsonArray();
            if (!visible) {
                // Preserve this control's layout box without activating its invisible descendants.
                node.add("children", children);
                return node;
            }
            final JsonElement childControls = resolveValue(control.get("controls"), values, 0);
            if (childControls.isJsonArray()) {
                this.children(childControls.getAsJsonArray(), children, values, selectedElement, depth);
            } else if (!childControls.isJsonNull()) {
                throw new IllegalArgumentException("Invalid UI controls collection");
            }
            if (control.has("factory") && control.get("factory").isJsonObject()) {
                this.factory(control.getAsJsonObject("factory"), node, children, values, selectedElement, depth);
            }
            if ("factory".equals(string(control, "type")) && control.has("control_ids")) {
                this.factory(control, node, children, values, selectedElement, depth);
            }
            if ("grid".equals(string(control, "type")) && control.has("grid_item_template")) {
                this.collection(UiExpression.text(resolveValue(control.get("grid_item_template"), values, 0)), children, values, depth);
            }
            node.add("children", children);
            return node;
        }

        private JsonObject expandChild(final String reference, final JsonObject overrides,
                                       final Map<String, JsonElement> inherited, final int button, final int depth) {
            try {
                return this.expand(reference, overrides, inherited, button, depth);
            } catch (final MissingControlException missing) {
                // The native factory logs a missing base and returns an empty child, retaining its siblings.
                this.missingTemplates.add(missing.getMessage());
                return null;
            }
        }

        private void children(final JsonArray input, final JsonArray output, final Map<String, JsonElement> values,
                              final int button, final int depth) {
            for (final JsonElement element : input) {
                if (!element.isJsonObject()) {
                    throw new IllegalArgumentException("Invalid UI child");
                }
                for (final Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                    if (!entry.getValue().isJsonObject()) {
                        throw new IllegalArgumentException("Invalid UI control");
                    }
                    final JsonObject child = this.expandChild(entry.getKey(), entry.getValue().getAsJsonObject(), values, button, depth + 1);
                    if (child != null) {
                        output.add(child);
                    }
                }
            }
        }

        private void factory(final JsonObject factory, final JsonObject node, final JsonArray children,
                             final Map<String, JsonElement> values, final int button, final int depth) {
            if (factory.has("control_name")) {
                this.collection(UiExpression.text(resolveValue(factory.get("control_name"), values, 0)), children, values, depth);
            } else if (factory.has("control_ids") && factory.get("control_ids").isJsonObject()) {
                final JsonObject ids = factory.getAsJsonObject("control_ids");
                if ("factory".equals(string(node, "type"))) {
                    final JsonElement selected = ids.get("long_form");
                    if (selected != null) {
                        final JsonObject child = this.expandChild(UiExpression.text(resolveValue(selected, values, 0)), new JsonObject(), values, button, depth + 1);
                        if (child != null) {
                            children.add(child);
                        }
                    }
                } else {
                    final JsonElement collection = values.get("#collection_length");
                    final JsonElement entries = collection != null && collection.isJsonArray() ? collection
                            : values.get(UiExpression.text(collection));
                    if (entries != null && entries.isJsonArray()) {
                        int index = 0;
                        for (final JsonElement entry : entries.getAsJsonArray()) {
                            final int elementIndex = index++;
                            final JsonElement selected = ids.get(UiExpression.text(entry));
                            if (selected != null) {
                                final JsonObject child = this.expandChild(UiExpression.text(resolveValue(selected, values, 0)), new JsonObject(), values, elementIndex, depth + 1);
                                if (child != null) {
                                    children.add(child);
                                }
                            }
                        }
                    }
                }
            }
        }

        private void collection(final String template, final JsonArray children, final Map<String, JsonElement> values,
                                final int depth) {
            if (template.isEmpty()) {
                throw new IllegalArgumentException("Empty UI collection template");
            }
            for (int index = 0; index < this.form.getAsJsonArray("elements").size(); index++) {
                final JsonObject child = this.expandChild(template, new JsonObject(), values, index, depth + 1);
                if (child != null) {
                    children.add(child);
                }
            }
        }

        private Map<String, JsonElement> engine(final int button) {
            return this.engineBindings.computeIfAbsent(button, index -> {
                final Map<String, JsonElement> result = new HashMap<>(this.initial);
                result.put("#form_button_text", new JsonPrimitive(""));
                result.put("#form_button_index", new JsonPrimitive(-1));
                result.put("#form_button_texture", new JsonPrimitive(""));
                result.put("#form_button_texture_file_system", new JsonPrimitive("path"));
                if (index >= 0) {
                    final JsonObject element = this.form.getAsJsonArray("elements").get(index).getAsJsonObject();
                    result.put("#form_button_text", element.has("text") ? element.get("text") : new JsonPrimitive(""));
                    result.put("#form_button_index", new JsonPrimitive(this.buttonIndices[index]));
                    result.put("#collection_index", new JsonPrimitive(index));
                    final JsonObject image = element.has("image") && element.get("image").isJsonObject()
                            ? element.getAsJsonObject("image") : new JsonObject();
                    result.put("#form_button_texture", image.has("data") ? image.get("data") : new JsonPrimitive(""));
                    result.put("#form_button_texture_file_system", image.has("type") ? image.get("type") : new JsonPrimitive("path"));
                }
                return result;
            });
        }

        private void bind(final JsonObject control, final Map<String, JsonElement> values, final int button) {
            if (control.has("property_bag") && control.get("property_bag").isJsonObject()) {
                for (final Map.Entry<String, JsonElement> entry : control.getAsJsonObject("property_bag").entrySet()) {
                    values.put(entry.getKey(), resolveValue(entry.getValue(), values, 0));
                }
            }
            final JsonElement bindings = resolveValue(control.get("bindings"), values, 0);
            if (!bindings.isJsonArray()) {
                return;
            }
            for (final JsonElement element : bindings.getAsJsonArray()) {
                final JsonObject binding = element.getAsJsonObject();
                final String sourceControl = string(binding, "source_control_name");
                final Map<String, JsonElement> source = sourceControl.isEmpty() ? values : this.controls.getOrDefault(sourceControl, values);
                final String expression = binding.has("source_property_name") ? string(binding, "source_property_name") : string(binding, "binding_name");
                if (expression.isEmpty()) {
                    continue;
                }
                final Map<String, JsonElement> engine = this.engine(button);
                final JsonElement value = !"view".equals(string(binding, "binding_type")) && sourceControl.isEmpty() && engine.containsKey(expression)
                        ? engine.get(expression) : resolveValue(new JsonPrimitive(expression), source, 0);
                final String target = binding.has("target_property_name") ? string(binding, "target_property_name")
                        : binding.has("binding_name_override") ? string(binding, "binding_name_override") : expression;
                if (target.startsWith("#") && value != null) {
                    values.put(target, value);
                }
            }
        }
    }

    private static final class Builtins {
        private static final Map<String, byte[]> FILES = Collections.unmodifiableMap(builtinFiles());
        private static final String IDENTITY = identity();

        private static String identity() {
            try {
                final var digest = MessageDigest.getInstance("SHA-256");
                FILES.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
                    digest.update(entry.getKey().getBytes(StandardCharsets.UTF_8));
                    digest.update((byte) 0);
                    digest.update(ByteBuffer.allocate(4).putInt(entry.getValue().length).array());
                    digest.update(entry.getValue());
                });
                return HexFormat.of().formatHex(digest.digest());
            } catch (final NoSuchAlgorithmException impossible) {
                throw new IllegalStateException(impossible);
            }
        }
    }

    private static final class MissingControlException extends IllegalArgumentException {

        private MissingControlException(final String control) {
            super(control);
        }

    }

    private record Definition(JsonObject value, String parent) {
    }

}
