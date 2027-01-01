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
package com.viaversion.viafabricplus.bedrock;

import com.viaversion.viafabricplus.bedrock.screen.ui.BedrockUiContext;
import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * Authored UI program fixtures for client tests. A test reads the flattened definitions of a program, edits them as
 * JSON, and rebuilds an equivalent program from ordinary UI documents. Published programs are the client's confirmed UI
 * context, so messages name a real generation.
 */
public final class UiProgramFixtures {

    private static JsonUiProgram defaults;
    private static int defaultContext;

    private UiProgramFixtures() {
    }

    /** The default program built from the bundled UI layer and the target's vanilla packs. */
    public static synchronized JsonUiProgram defaults() {
        if (defaults == null) {
            defaults = new ResourcePackStorage(List.of()).getJsonUiProgram();
        }
        return defaults;
    }

    /** The generation of the default program, republished when another test replaced the client context. */
    public static synchronized int defaultContext() {
        if (defaultContext == 0 || BedrockUiContext.program(defaultContext) != defaults()) {
            defaultContext = publish(defaults());
        }
        return defaultContext;
    }

    /** {@code {"definitions": {"namespace.name": {"parent", "value"}}, "globals": {...}}} for every definition. */
    @SuppressWarnings("unchecked")
    public static JsonObject definitions(final JsonUiProgram program) {
        try {
            final JsonObject definitions = new JsonObject();
            for (final Map.Entry<String, Object> entry : ((Map<String, Object>) field("definitions").get(program)).entrySet()) {
                final var record = entry.getValue().getClass();
                final var value = record.getDeclaredMethod("value");
                final var parent = record.getDeclaredMethod("parent");
                value.setAccessible(true);
                parent.setAccessible(true);
                final JsonObject definition = new JsonObject();
                definition.addProperty("parent", (String) parent.invoke(entry.getValue()));
                definition.add("value", ((JsonObject) value.invoke(entry.getValue())).deepCopy());
                definitions.add(entry.getKey(), definition);
            }
            final JsonObject globals = new JsonObject();
            ((Map<String, JsonElement>) field("globals").get(program)).forEach((key, value) -> globals.add(key, value.deepCopy()));
            final JsonObject result = new JsonObject();
            result.add("definitions", definitions);
            result.add("globals", globals);
            return result;
        } catch (final ReflectiveOperationException unavailable) {
            throw new IllegalStateException(unavailable);
        }
    }

    public static JsonUiProgram program(final JsonObject definitions) {
        return program(definitions, UnaryOperator.identity());
    }

    /** Rebuilds a program whose definitions and globals equal the given flattened snapshot. */
    public static JsonUiProgram program(final JsonObject snapshot, final UnaryOperator<String> translator) {
        final Map<String, JsonObject> documents = new LinkedHashMap<>();
        for (final Map.Entry<String, JsonElement> entry : snapshot.getAsJsonObject("definitions").entrySet()) {
            final int dot = entry.getKey().indexOf('.');
            final String namespace = entry.getKey().substring(0, dot);
            final JsonObject definition = entry.getValue().getAsJsonObject();
            final String parent = definition.has("parent") && !definition.get("parent").isJsonNull() ? definition.get("parent").getAsString() : "";
            documents.computeIfAbsent(namespace, name -> {
                final JsonObject created = new JsonObject();
                created.addProperty("namespace", name);
                return created;
            }).add(entry.getKey().substring(dot + 1) + (parent.isEmpty() ? "" : "@" + parent), definition.get("value").deepCopy());
        }
        final Map<String, byte[]> files = new LinkedHashMap<>();
        if (snapshot.has("globals")) {
            files.put("ui/_global_variables.json", snapshot.getAsJsonObject("globals").toString().getBytes(StandardCharsets.UTF_8));
        }
        documents.forEach((namespace, document) -> files.put("ui/" + namespace + ".json", document.toString().getBytes(StandardCharsets.UTF_8)));
        return new JsonUiProgram(List.of(files), translator);
    }

    /** A container view over a snapshot program; {@code native_actions} and a title global select its identity. */
    public static ContainerUi container(final JsonObject snapshot) {
        final boolean nativeActions = snapshot.has("native_actions") && snapshot.get("native_actions").getAsBoolean();
        final JsonObject globals = snapshot.has("globals") ? snapshot.getAsJsonObject("globals") : new JsonObject();
        final ContainerUi.Title title = globals.has("$container_title")
                ? new ContainerUi.Title(globals.get("$container_title").getAsString(), globals.has("$localize_title") && globals.get("$localize_title").getAsBoolean())
                : null;
        return ContainerUi.forContext(program(snapshot), title, nativeActions);
    }

    /** Publishes the program as the client's confirmed UI context and returns its generation. */
    public static int publish(final JsonUiProgram program) {
        return BedrockUiContext.publish("0".repeat(64), program);
    }

    private static Field field(final String name) throws NoSuchFieldException {
        final Field field = JsonUiProgram.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

}
