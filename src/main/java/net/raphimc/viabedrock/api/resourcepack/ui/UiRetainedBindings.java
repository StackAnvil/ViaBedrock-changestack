/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack.ui;

import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;

/**
 * State of a long-lived view between resolutions. Native UI evaluates a binding with
 * {@code "binding_condition": "visibility_changed"} only when its control's visibility changes, so the bound
 * property keeps its last value otherwise. Accepted HUD packs use this to remember the last title that matched
 * a panel while unrelated titles arrive. A {@code "once"} binding keeps its first evaluated value for the
 * control's lifetime. A new state object is a new set of controls.
 */
public final class UiRetainedBindings {

    static final int MAX_CONTROLS = 4096;
    static final int MAX_VALUES = 256;

    private final Map<String, Control> controls = new HashMap<>();

    Control get(final String key) {
        return this.controls.get(key);
    }

    void put(final String key, final Control control) {
        if (this.controls.size() >= MAX_CONTROLS && !this.controls.containsKey(key)) {
            return;
        }
        this.controls.put(key, control);
    }

    /** A snapshot of the retained state, so a frontend resolves the next scene from the same state as the backend. */
    public JsonObject toJson() {
        final JsonObject result = new JsonObject();
        this.controls.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            final JsonObject control = new JsonObject();
            control.addProperty("visible", entry.getValue().visible());
            final JsonObject values = new JsonObject();
            entry.getValue().values().entrySet().stream().sorted(Map.Entry.comparingByKey())
                    .forEach(value -> values.add(value.getKey(), value.getValue().deepCopy()));
            control.add("values", values);
            final JsonObject once = new JsonObject();
            entry.getValue().once().entrySet().stream().sorted(Map.Entry.comparingByKey())
                    .forEach(value -> once.add(value.getKey(), value.getValue().deepCopy()));
            control.add("once", once);
            result.add(entry.getKey(), control);
        });
        return result;
    }

    public static UiRetainedBindings fromJson(final JsonObject snapshot) {
        if (snapshot.size() > MAX_CONTROLS) {
            throw new IllegalArgumentException("Too many retained UI controls");
        }
        final UiRetainedBindings result = new UiRetainedBindings();
        for (final Map.Entry<String, JsonElement> entry : snapshot.entrySet()) {
            final JsonObject control = entry.getValue().getAsJsonObject();
            final Map<String, JsonElement> values = new HashMap<>();
            control.getAsJsonObject("values").entrySet().forEach(value -> values.put(value.getKey(), value.getValue().deepCopy()));
            final Map<String, JsonElement> once = new HashMap<>();
            final JsonObject evaluated = control.has("once") ? control.getAsJsonObject("once") : new JsonObject();
            if (values.size() > MAX_VALUES || evaluated.size() > MAX_VALUES) {
                throw new IllegalArgumentException("Too many retained UI values");
            }
            evaluated.entrySet().forEach(value -> once.put(value.getKey(), value.getValue().deepCopy()));
            result.controls.put(entry.getKey(), new Control(control.getAsJsonPrimitive("visible").getAsBoolean(), values, once));
        }
        return result;
    }

    /** The last evaluated visibility, visibility-conditioned values and consumed once values of a control. */
    record Control(boolean visible, Map<String, JsonElement> values, Map<String, JsonElement> once) {

        Control {
            values = Map.copyOf(values);
            once = Map.copyOf(once);
        }

        static Control created() {
            // A new control has not been shown, so its first visible evaluation is a visibility change.
            return new Control(false, new HashMap<>(), new HashMap<>());
        }

    }

}
