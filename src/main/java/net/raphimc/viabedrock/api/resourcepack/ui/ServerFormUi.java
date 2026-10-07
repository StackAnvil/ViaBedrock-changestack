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
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.zip.ZipInputStream;
import net.lenni0451.mcstructs_bedrock.text.utils.BedrockTranslator;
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
    private static final Set<String> CUSTOM_TYPES = Set.of("label", "header", "divider", "toggle", "input", "slider", "step_slider", "dropdown");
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
        UiTextures.load(builtin, this.textureFiles);
        for (final ResourcePack pack : storage.getPackStackBottomToTop()) {
            final Map<String, byte[]> files = new LinkedHashMap<>();
            for (final String path : loadedPaths(pack)) {
                final byte[] bytes = pack.content().get(path);
                if (bytes != null && bytes.length <= MAX_FILE_BYTES) {
                    files.put(path, bytes);
                }
            }
            this.loadFiles(files, storage.isServerPack(pack));
            final Map<String, byte[]> textures = new LinkedHashMap<>();
            for (final String path : pack.content().getFilesDeep("textures/ui/", "")) {
                if (safePath(path)) {
                    final byte[] bytes = pack.content().get(path);
                    if (bytes.length <= 16 * MAX_FILE_BYTES && textures.size() < 8192) {
                        textures.put(path, bytes);
                    }
                }
            }
            UiTextures.load(textures, this.textureFiles);
        }
    }

    /** Test and tooling entry point. Files have the same load order as a resource-pack stack. */
    public ServerFormUi(final List<Map<String, byte[]>> layers) {
        this(layers, UnaryOperator.identity(), Map.of());
    }

    /** Resolves the same resource-pack files with their language translations. */
    public ServerFormUi(final List<Map<String, byte[]>> layers, final UnaryOperator<String> translator) {
        this(layers, translator, Map.of());
    }

    private ServerFormUi(final List<Map<String, byte[]>> layers, final UnaryOperator<String> translator,
                         final Map<Character, Integer> formattingColors) {
        this.translator = translator;
        this.formattingColors = formattingColors;
        for (final Map<String, byte[]> files : layers) {
            this.loadFiles(files, true);
            UiTextures.load(files, this.textureFiles);
        }
    }

    public Map<String, byte[]> textures() {
        return Collections.unmodifiableMap(this.textureFiles);
    }

    public static ServerFormUi fromProgram(final JsonObject program) {
        if (program.toString().getBytes(StandardCharsets.UTF_8).length > NativeFormMessage.MAX_PAYLOAD_BYTES
                || !program.has("definitions") || !program.get("definitions").isJsonObject()) {
            throw new IllegalArgumentException("Invalid custom form program");
        }
        final JsonObject translations = program.has("translations") ? program.getAsJsonObject("translations") : new JsonObject();
        final Map<Character, Integer> colors = new HashMap<>();
        if (program.has("formatting_colors")) {
            program.getAsJsonObject("formatting_colors").entrySet().forEach(entry -> {
                if (entry.getKey().length() != 1) {
                    throw new IllegalArgumentException("Invalid custom form formatting color");
                }
                colors.put(entry.getKey().charAt(0), entry.getValue().getAsInt());
            });
        }
        final ServerFormUi ui = new ServerFormUi(List.of(),
                key -> translations.has(key) ? translations.get(key).getAsString() : key, Map.copyOf(colors));
        final JsonObject definitions = program.getAsJsonObject("definitions");
        if (definitions.size() > MAX_NODES) {
            throw new IllegalArgumentException("Too many custom form definitions");
        }
        for (final Map.Entry<String, JsonElement> entry : definitions.entrySet()) {
            final JsonObject definition = entry.getValue().getAsJsonObject();
            ui.definitions.put(entry.getKey(), new Definition(definition.getAsJsonObject("value").deepCopy(), string(definition, "parent")));
        }
        if (program.has("globals")) {
            program.getAsJsonObject("globals").entrySet().forEach(entry -> ui.globals.put(entry.getKey(), entry.getValue().deepCopy()));
        }
        if (program.has("texture_metadata")) {
            program.getAsJsonObject("texture_metadata").entrySet().forEach(entry -> {
                if (!safePath(entry.getKey())) {
                    throw new IllegalArgumentException("Invalid custom form texture metadata");
                }
                ui.textureFiles.put(entry.getKey(), entry.getValue().toString().getBytes(StandardCharsets.UTF_8));
            });
        }
        ui.customized = true;
        return ui;
    }

    public JsonObject resolve(final JsonObject form, final JsonArray values, final Set<Integer> expanded) {
        try {
            return this.resolveScene(form, values, expanded);
        } catch (final IllegalArgumentException | IllegalStateException | JsonParseException unsupported) {
            return null;
        }
    }

    public JsonObject resolve(final JsonObject form) {
        try {
            return this.resolveScene(form);
        } catch (final IllegalArgumentException | IllegalStateException | JsonParseException unsupported) {
            return null;
        }
    }

    JsonObject resolveScene(final JsonObject form) {
        return this.resolveScene(form, null, Set.of());
    }

    private JsonObject resolveScene(final JsonObject form, final JsonArray values, final Set<Integer> expanded) {
        final boolean custom = "custom_form".equals(string(form, "type"));
        final String collection = custom ? "content" : "elements";
        if (!this.customized || (!custom && !"form".equals(string(form, "type"))) || !form.has(collection)
                || !form.get(collection).isJsonArray() || form.getAsJsonArray(collection).size() > MAX_BUTTONS) {
            return null;
        }
        for (final JsonElement element : form.getAsJsonArray(collection)) {
            if (!element.isJsonObject() || !(custom ? CUSTOM_TYPES : Set.of("button", "header", "label", "divider"))
                    .contains(string(element.getAsJsonObject(), "type"))) {
                return null;
            }
        }
        if (custom && expanded.stream().anyMatch(index -> index < 0 || index >= form.getAsJsonArray(collection).size()
                || !"dropdown".equals(string(form.getAsJsonArray(collection).get(index).getAsJsonObject(), "type")))) {
            throw new IllegalArgumentException("Invalid expanded custom form input");
        }
        final Session session = new Session(form, custom ? responseValues(form, values) : null, expanded);
        final JsonObject host = this.template("server_form.third_party_server_screen", new HashSet<>());
        final String rootName = host == null ? "server_form.main_screen_content"
                : string(host, "$screen_content");
        final JsonObject root = session.expand(rootName.isEmpty() ? "server_form.main_screen_content" : rootName,
                new JsonObject(), session.initial, -1, 0);
        if (root == null || (!custom && session.actions.isEmpty())) {
            return null;
        }
        final JsonObject scene = new JsonObject();
        scene.addProperty("format", custom ? 2 : 1);
        scene.add("root", root);
        if (custom) {
            scene.add("inputs", session.inputs());
            scene.add("values", session.state.deepCopy());
            final JsonArray opened = new JsonArray();
            expanded.stream().sorted().forEach(opened::add);
            scene.add("expanded", opened);
            scene.add("program", this.program(form, session.requiredDefinitions));
        }
        final JsonObject fallback = new JsonObject();
        fallback.add("title", form.get("title"));
        final List<String> content = new ArrayList<>();
        content.add(string(form, "content"));
        final JsonArray fallbackButtons = new JsonArray();
        for (final JsonElement entry : form.getAsJsonArray(collection)) {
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

    public static JsonArray responseValues(final JsonObject form, final JsonArray values) {
        if (!"custom_form".equals(string(form, "type")) || !form.has("content") || !form.get("content").isJsonArray()
                || form.getAsJsonArray("content").size() > MAX_BUTTONS) {
            throw new IllegalArgumentException("Invalid custom form content");
        }
        final JsonArray content = form.getAsJsonArray("content");
        if (values != null && values.size() != content.size()) {
            throw new IllegalArgumentException("Custom form response length differs from its content");
        }
        final JsonArray result = new JsonArray();
        for (int index = 0; index < content.size(); index++) {
            final JsonObject element = content.get(index).getAsJsonObject();
            final String type = string(element, "type");
            if (!CUSTOM_TYPES.contains(type)) {
                throw new IllegalArgumentException("Unsupported custom form element");
            }
            final JsonElement value = values == null ? initialValue(element) : values.get(index);
            final boolean valid = switch (type) {
                case "label", "header", "divider" -> value.isJsonNull();
                case "toggle" -> value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean();
                case "input" -> value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() && value.getAsString().length() <= 100;
                case "slider" -> value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber() && Float.isFinite(value.getAsFloat());
                case "dropdown", "step_slider" -> value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()
                        && value.getAsDouble() == value.getAsInt() && value.getAsInt() >= 0
                        && value.getAsInt() < Math.max(1, options(element).size());
                default -> false;
            };
            if (!valid) {
                throw new IllegalArgumentException("Invalid custom form response value at " + index);
            }
            result.add(value.deepCopy());
        }
        return result;
    }

    private static JsonElement initialValue(final JsonObject element) {
        if (Set.of("label", "header", "divider").contains(string(element, "type"))) {
            return JsonNull.INSTANCE;
        }
        if (element.has("default")) {
            return element.get("default");
        }
        return switch (string(element, "type")) {
            case "toggle" -> new JsonPrimitive(false);
            case "input" -> new JsonPrimitive("");
            case "slider" -> element.get("min");
            default -> new JsonPrimitive(0);
        };
    }

    private static JsonArray options(final JsonObject element) {
        final String name = "step_slider".equals(string(element, "type")) ? "steps" : "options";
        return element.has(name) && element.get(name).isJsonArray() ? element.getAsJsonArray(name) : new JsonArray();
    }

    private JsonObject program(final JsonObject form, final Set<String> used) {
        final Set<String> closure = new LinkedHashSet<>(used);
        final List<String> pending = new ArrayList<>(used);
        for (int index = 0; index < pending.size(); index++) {
            final String name = pending.get(index);
            final Definition definition = this.definitions.get(name);
            if (definition == null) {
                continue;
            }
            final Set<String> referenced = new LinkedHashSet<>();
            referenced.add(definition.parent);
            this.references(definition.value, name.substring(0, name.indexOf('.')), referenced);
            for (final String reference : referenced) {
                if (this.definitions.containsKey(reference) && closure.add(reference)) {
                    pending.add(reference);
                }
            }
            if (closure.size() > MAX_NODES) {
                throw new IllegalArgumentException("Custom form definition closure exceeds limits");
            }
        }
        final JsonObject result = new JsonObject();
        result.add("form", form.deepCopy());
        final JsonObject definitions = new JsonObject();
        for (final String name : closure) {
            final Definition definition = this.definitions.get(name);
            if (definition != null) {
                final JsonObject value = new JsonObject();
                value.add("value", definition.value.deepCopy());
                value.addProperty("parent", definition.parent);
                definitions.add(name, value);
            }
        }
        result.add("definitions", definitions);
        final JsonObject translations = new JsonObject();
        this.translations(definitions, translations);
        this.translations(form, translations);
        translations.addProperty("gui.submit", this.translator.apply("gui.submit"));
        translations.addProperty("gui.close", this.translator.apply("gui.close"));
        translations.addProperty("options.sliderLabelFormat", this.translator.apply("options.sliderLabelFormat"));
        result.add("translations", translations);
        final JsonObject colors = new JsonObject();
        this.formattingColors.forEach((key, value) -> colors.addProperty(key.toString(), value));
        result.add("formatting_colors", colors);
        final JsonObject globals = new JsonObject();
        this.globals.forEach((key, value) -> globals.add(key, value.deepCopy()));
        result.add("globals", globals);
        final JsonObject metadata = new JsonObject();
        this.textureFiles.forEach((key, value) -> {
            if (key.endsWith(".json")) {
                metadata.add(key, JsonParser.parseString(new String(value, StandardCharsets.UTF_8)));
            }
        });
        result.add("texture_metadata", metadata);
        return result;
    }

    private void translations(final JsonElement value, final JsonObject translated) {
        if (value.isJsonObject()) {
            value.getAsJsonObject().entrySet().forEach(entry -> this.translations(entry.getValue(), translated));
        } else if (value.isJsonArray()) {
            value.getAsJsonArray().forEach(entry -> this.translations(entry, translated));
        } else if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
            final String key = value.getAsString();
            if (!key.isEmpty() && !"$#@(".contains(key.substring(0, 1))) {
                final String text = this.translator.apply(key);
                if (!text.equals(key)) {
                    translated.addProperty(key, text);
                }
            }
        }
    }

    private void references(final JsonElement value, final String namespace, final Set<String> result) {
        if (value.isJsonObject()) {
            value.getAsJsonObject().entrySet().forEach(entry -> {
                final String[] key = entry.getKey().split("@", 2);
                if (key.length == 2) {
                    result.add(key[1].contains(".") ? key[1] : namespace + "." + key[1]);
                }
                this.references(entry.getValue(), namespace, result);
            });
        } else if (value.isJsonArray()) {
            value.getAsJsonArray().forEach(entry -> this.references(entry, namespace, result));
        } else if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
            final String name = value.getAsString().replaceFirst("^@", "");
            if (this.definitions.containsKey(name)) {
                result.add(name);
            }
        }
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
        return this.template(name, active, null);
    }

    private JsonObject template(final String name, final Set<String> active, final Set<String> required) {
        final Definition definition = this.definitions.get(name);
        if (definition == null) {
            return null;
        }
        if (required != null) {
            required.add(name);
        }
        if (!active.add(name) || active.size() > 64) {
            throw new IllegalArgumentException("Recursive UI inheritance");
        }
        try {
            final JsonObject result;
            if (definition.parent.isEmpty()) {
                result = new JsonObject();
            } else {
                final JsonObject parent = this.template(definition.parent, active, required);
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
                if (entry.getValue().isJsonPrimitive() && key.equals(entry.getValue().getAsString())) {
                    continue; // A self-forwarding declaration retains its enclosing exact value or default.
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
                throw new IllegalArgumentException("Recursive UI variable " + text);
            }
            return resolveValue(source, values, depth + 1);
        }
        if (text.startsWith("(")) {
            return UiExpression.evaluate(text, key -> resolveValue(new JsonPrimitive(key), values, depth + 1));
        }
        return value;
    }

    private static String bindingName(final JsonObject binding, final String key, final Map<String, JsonElement> values) {
        String name = string(binding, key);
        for (int depth = 0; name.startsWith("$"); depth++) {
            if (depth >= 32) {
                throw new IllegalArgumentException("Recursive UI binding name");
            }
            final JsonElement value = values.containsKey(name) ? values.get(name) : values.get(name + "|default");
            name = UiExpression.text(value);
        }
        return name;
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
        // Include the UI image conversion revision so cached PNG-only conversions are not reused.
        return "2:" + Builtins.IDENTITY;
    }

    public static String textureId(final String path) {
        if (!safePath(path)) {
            throw new IllegalArgumentException("Invalid UI texture");
        }
        return "viabedrock:textures/server_ui/" + textureBasename(path) + ".png";
    }

    private static String textureBasename(final String path) {
        return path.replaceAll("\\.(png|jpg|tga)$", "");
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
        private final JsonArray elements;
        private final JsonArray state;
        private final boolean custom;
        private final Set<Integer> expanded;
        private final Set<String> requiredDefinitions = new LinkedHashSet<>();
        private final Map<String, JsonElement> initial = new HashMap<>(ServerFormUi.this.globals);
        private final Map<String, Map<String, JsonElement>> controls = new HashMap<>();
        private final Set<Integer> actions = new HashSet<>();
        private final int[] buttonIndices;
        private final Map<Integer, Map<String, JsonElement>> engineBindings = new HashMap<>();
        private final Set<String> missingTemplates = new LinkedHashSet<>();
        private int nodes;

        private Session(final JsonObject form, final JsonArray state, final Set<Integer> expanded) {
            this.custom = "custom_form".equals(string(form, "type"));
            this.elements = form.getAsJsonArray(this.custom ? "content" : "elements");
            this.state = state;
            this.expanded = Set.copyOf(expanded);
            final JsonArray elements = this.elements;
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
            this.initial.put("#form_button_length", new JsonPrimitive(elements.size()));
            if (this.custom) {
                this.initial.put("#custom_form_length", types);
                this.initial.put("#submit_text", new JsonPrimitive(ServerFormUi.this.translator.apply("gui.submit")));
                this.initial.put("#submit_button_visible", new JsonPrimitive(true));
            }
            this.initial.put("#is_using_gamepad", new JsonPrimitive(false));
            this.initial.put("$is_console", new JsonPrimitive(false));
            this.initial.put("#is_using_touch", new JsonPrimitive(false));
        }

        private JsonArray inputs() {
            final JsonArray inputs = new JsonArray();
            for (int index = 0; index < this.elements.size(); index++) {
                final JsonObject element = this.elements.get(index).getAsJsonObject();
                final JsonObject input = element.deepCopy();
                input.addProperty("index", index);
                input.add("value", this.state.get(index).deepCopy());
                if ("input".equals(string(element, "type"))) {
                    input.addProperty("max_length", 100);
                }
                if (Set.of("step_slider", "dropdown").contains(string(element, "type"))) {
                    input.add("options", options(element).deepCopy());
                }
                if ("slider".equals(string(element, "type"))) {
                    input.addProperty("step", element.has("step") ? element.get("step").getAsFloat() : 1F);
                    input.addProperty("max", Math.max(element.get("min").getAsFloat(), element.get("max").getAsFloat()));
                }
                inputs.add(input);
            }
            return inputs;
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
            final JsonObject base = ServerFormUi.this.template(baseName, new HashSet<>(), this.requiredDefinitions);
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
            if (control.has("collection_index") && !values.containsKey("$__option_index")) {
                if (!collectionIndex.isJsonPrimitive() || !collectionIndex.getAsJsonPrimitive().isNumber()
                        || collectionIndex.getAsDouble() != collectionIndex.getAsInt()) {
                    throw new IllegalArgumentException("Invalid UI collection index");
                }
                final int index = collectionIndex.getAsInt();
                selectedElement = index >= 0 && index < this.elements.size() ? index : -1;
            } else {
                selectedElement = button >= 0 && button < this.elements.size() ? button : -1;
            }
            final Map<String, JsonElement> engine = this.engine(selectedElement);
            for (final String property : List.of("#form_button_text", "#form_button_index", "#form_button_texture", "#form_button_texture_file_system")) {
                values.put(property, engine.get(property));
            }
            values.put("#visible", control.has("visible") ? resolveValue(control.get("visible"), values, 0) : new JsonPrimitive(true));
            values.put("#enabled", control.has("enabled") ? resolveValue(control.get("enabled"), values, 0) : new JsonPrimitive(true));
            if (this.custom) {
                engine.forEach((key, value) -> {
                    if (key.startsWith("#custom_") || key.equals("#dropdown_option_text")) {
                        values.put(key, value);
                    }
                });
            }
            this.bind(control, values, selectedElement);
            this.controls.put(name, new HashMap<>(values));
            if (UiExpression.truth(resolveValue(control.get("ignored"), values, 0))) {
                return null;
            }
            final boolean visible = parentVisible && UiExpression.truth(values.get("#visible"));
            final boolean stateBranch = UiExpression.truth(inherited.get("$__state_branch"));
            values.put("$__effective_visible", new JsonPrimitive(visible));
            final JsonObject node = new JsonObject();
            node.addProperty("name", name);
            for (final Map.Entry<String, JsonElement> entry : control.entrySet()) {
                if (entry.getKey().startsWith("$") || Set.of("bindings", "variables", "controls", "factory", "property_bag", "modifications").contains(entry.getKey())) {
                    continue;
                }
                node.add(entry.getKey(), resolveValue(entry.getValue(), values, 0));
            }
            for (final String property : List.of("text", "hover_text", "texture", "texture_file_system", "visible", "enabled", "collection_length", "maximum_grid_items", "toggle_state", "slider_value", "slider_steps", "slider_text", "text_edit_box_text")) {
                if (values.containsKey("#" + property)) {
                    final JsonElement value = values.get("#" + property);
                    node.add(property, property.equals("collection_length") && value.isJsonArray()
                            ? new JsonPrimitive(value.getAsJsonArray().size()) : value);
                }
            }
            node.addProperty("visible", visible);
            if (stateBranch) {
                node.addProperty("visible_when_active", UiExpression.truth(values.get("#visible")));
            }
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
                    final byte[] metadata = ServerFormUi.this.textureFiles.get(textureBasename(texture) + ".json");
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
                        animation = ServerFormUi.this.template(animationName, new HashSet<>(), this.requiredDefinitions);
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
            if (this.custom && selectedElement >= 0) {
                final String widget = string(node, "type");
                final String elementType = string(this.elements.get(selectedElement).getAsJsonObject(), "type");
                if (Set.of("toggle", "slider", "slider_box", "edit_box").contains(widget)) {
                    final JsonObject input = new JsonObject();
                    input.addProperty("index", selectedElement);
                    input.addProperty("type", elementType);
                    if (values.containsKey("$__option_index")) {
                        input.add("option", values.get("$__option_index"));
                    }
                    node.add("input", input);
                }
                if ("dropdown".equals(elementType) && "toggle".equals(widget) && !values.containsKey("$__option_index")) {
                    node.addProperty("command", "expand");
                }
            }
            if (this.custom && ("button".equals(string(node, "type")) || "toggle".equals(string(node, "type")))) {
                final String pressed = UiExpression.text(resolveValue(new JsonPrimitive("$pressed_button_name"), values, 0));
                if (pressed.equals("button.submit_custom_form")) {
                    node.addProperty("command", "submit");
                } else if (pressed.equals("button.menu_exit") || (node.has("action") && node.get("action").getAsInt() == -1)) {
                    node.addProperty("command", "cancel");
                }
            }
            final JsonArray children = new JsonArray();
            if (!visible && !stateBranch) {
                // Ordinary hidden controls do not activate their descendants.
                node.add("children", children);
                return node;
            }
            final JsonElement childControls = resolveValue(control.get("controls"), values, 0);
            if (childControls.isJsonArray()) {
                this.children(childControls.getAsJsonArray(), children, values, selectedElement, depth, stateControls(node));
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
                this.collection(UiExpression.text(resolveValue(control.get("grid_item_template"), values, 0)), children, values, selectedElement, string(node, "collection_name"), depth);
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
                              final int button, final int depth, final Set<String> stateControls) {
            for (final JsonElement element : input) {
                if (!element.isJsonObject()) {
                    throw new IllegalArgumentException("Invalid UI child");
                }
                for (final Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                    if (!entry.getValue().isJsonObject()) {
                        throw new IllegalArgumentException("Invalid UI control");
                    }
                    final String name = substitute(entry.getKey(), values).split("@", 2)[0];
                    final Map<String, JsonElement> context;
                    if (stateControls.contains(name)) {
                        context = new HashMap<>(values);
                        context.put("$__state_branch", new JsonPrimitive(true));
                    } else {
                        context = values;
                    }
                    final JsonObject child = this.expandChild(entry.getKey(), entry.getValue().getAsJsonObject(), context, button, depth + 1);
                    if (child != null) {
                        output.add(child);
                    }
                }
            }
        }

        private static Set<String> stateControls(final JsonObject node) {
            final List<String> properties = switch (string(node, "type")) {
                case "slider" -> List.of("default_control", "hover_control");
                case "slider_box" -> List.of("default_control", "hover_control", "locked_control", "indent_control");
                default -> List.of();
            };
            final Set<String> names = new HashSet<>();
            for (final String property : properties) {
                final String name = string(node, property);
                if (!name.isEmpty()) {
                    names.add(name);
                }
            }
            return names;
        }

        private void factory(final JsonObject factory, final JsonObject node, final JsonArray children,
                             final Map<String, JsonElement> values, final int button, final int depth) {
            if (factory.has("control_name")) {
                this.collection(UiExpression.text(resolveValue(factory.get("control_name"), values, 0)), children, values, button, string(node, "collection_name"), depth);
            } else if (factory.has("control_ids") && factory.get("control_ids").isJsonObject()) {
                final JsonObject ids = factory.getAsJsonObject("control_ids");
                if ("factory".equals(string(node, "type"))) {
                    final JsonElement selected = ids.get(this.custom ? "custom_form" : "long_form");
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
                                final int selectedElement, final String collection, final int depth) {
            if (template.isEmpty()) {
                throw new IllegalArgumentException("Empty UI collection template");
            }
            final boolean nested = this.custom && selectedElement >= 0 && Set.of("custom_dropdown", "custom_multiselect").contains(collection);
            final int count = nested ? options(this.elements.get(selectedElement).getAsJsonObject()).size() : this.elements.size();
            for (int index = 0; index < count; index++) {
                final Map<String, JsonElement> context = new HashMap<>(values);
                if (nested) {
                    context.put("$__option_index", new JsonPrimitive(index));
                    context.put("#collection_index", new JsonPrimitive(index));
                }
                final JsonObject child = this.expandChild(template, new JsonObject(), context, nested ? selectedElement : index, depth + 1);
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
                    final JsonObject element = this.elements.get(index).getAsJsonObject();
                    if (this.custom) {
                        final JsonElement value = this.state.get(index);
                        result.put("#custom_text", element.has("text") ? element.get("text") : new JsonPrimitive(""));
                        result.put("#custom_tooltip_text", element.has("tooltip") ? element.get("tooltip") : new JsonPrimitive(""));
                        result.put("#custom_toggle_state", value);
                        result.put("#custom_toggle_enabled", new JsonPrimitive(true));
                        result.put("#custom_input_text", value);
                        result.put("#custom_placeholder_text", element.has("placeholder") ? element.get("placeholder") : new JsonPrimitive(""));
                        result.put("#custom_input_enabled", new JsonPrimitive(true));
                        result.put("#custom_slider_enabled", new JsonPrimitive(true));
                        result.put("#custom_slider_timeout", new JsonPrimitive(0));
                        if ("slider".equals(string(element, "type"))) {
                            final float minimum = element.get("min").getAsFloat();
                            final float maximum = Math.max(minimum, element.get("max").getAsFloat());
                            if (!Float.isFinite(minimum) || !Float.isFinite(maximum) || maximum == minimum) {
                                throw new IllegalArgumentException("Custom slider has no finite range");
                            }
                            result.put("#custom_slider_value", new JsonPrimitive((value.getAsFloat() - minimum) / (maximum - minimum)));
                        } else {
                            result.put("#custom_slider_value", value);
                        }
                        if ("slider".equals(string(element, "type"))) {
                            final float step = element.has("step") ? element.get("step").getAsFloat() : 1F;
                            final String number = step == Math.floor(step)
                                    ? Integer.toString((int) Math.floor(value.getAsFloat())) : String.format(Locale.ROOT, "%f", value.getAsFloat());
                            result.put("#custom_slider_text", new JsonPrimitive(this.sliderCaption(element, number)));
                        }
                        result.put("#custom_slider_text_value", value);
                        result.put("#custom_slider_step_value", value);
                        result.put("#custom_slider_steps", new JsonPrimitive(options(element).size()));
                        final JsonElement caption = value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()
                                && value.getAsInt() >= 0 && value.getAsInt() < options(element).size() ? options(element).get(value.getAsInt()) : new JsonPrimitive("");
                        result.put("#custom_slider_step_text", new JsonPrimitive(this.sliderCaption(element, UiExpression.text(caption))));
                        result.put("#custom_slider_step_text_value", caption);
                        result.put("#dropdown_option_text", caption);
                        result.put("#custom_dropdown_length", new JsonPrimitive(options(element).size()));
                        result.put("#custom_dropdown", new JsonPrimitive(this.expanded.contains(index)));
                    }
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

        private String sliderCaption(final JsonObject element, final String value) {
            final String text = element.has("text") ? UiExpression.text(element.get("text")) : "";
            return BedrockTranslator.translate("options.sliderLabelFormat", ServerFormUi.this.translator::apply, new Object[]{text, value});
        }

        private void bind(final JsonObject control, final Map<String, JsonElement> values, final int button) {
            final JsonElement propertyBag = resolveValue(control.get("property_bag"), values, 0);
            if (propertyBag.isJsonObject()) {
                for (final Map.Entry<String, JsonElement> entry : propertyBag.getAsJsonObject().entrySet()) {
                    values.put(entry.getKey(), resolveValue(entry.getValue(), values, 0));
                }
            }
            final JsonElement bindings = control.has("bindings") && control.get("bindings").isJsonArray()
                    ? control.get("bindings") : resolveValue(control.get("bindings"), values, 0);
            if (!bindings.isJsonArray()) {
                return;
            }
            for (final JsonElement element : bindings.getAsJsonArray()) {
                final JsonObject binding = element.getAsJsonObject();
                final String bindingType = bindingName(binding, "binding_type", values);
                if (bindingType.equals("none") || UiExpression.truth(resolveValue(binding.get("ignored"), values, 0))) {
                    continue;
                }
                final String sourceControl = bindingName(binding, "source_control_name", values);
                final Map<String, JsonElement> source = sourceControl.isEmpty() ? values : this.controls.getOrDefault(sourceControl, values);
                final String expression = binding.has("source_property_name") ? bindingName(binding, "source_property_name", values) : bindingName(binding, "binding_name", values);
                if (expression.isEmpty()) {
                    continue;
                }
                final Map<String, JsonElement> engine = this.engine(button);
                final int option = values.containsKey("$__option_index") ? values.get("$__option_index").getAsInt() : -1;
                if (this.custom && button >= 0 && option >= 0 && option < options(this.elements.get(button).getAsJsonObject()).size()) {
                    engine.put("#custom_radio_text", options(this.elements.get(button).getAsJsonObject()).get(option));
                    engine.put("#custom_radio_toggled", new JsonPrimitive(this.state.get(button).getAsInt() == option));
                }
                final JsonElement value = !"view".equals(bindingType) && sourceControl.isEmpty() && engine.containsKey(expression)
                        ? engine.get(expression) : resolveValue(new JsonPrimitive(expression), source, 0);
                final String target = binding.has("target_property_name") ? bindingName(binding, "target_property_name", values)
                        : binding.has("binding_name_override") ? bindingName(binding, "binding_name_override", values) : expression;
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
