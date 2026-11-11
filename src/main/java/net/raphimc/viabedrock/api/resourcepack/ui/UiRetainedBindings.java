/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack.ui;

import com.viaversion.viaversion.libs.gson.JsonElement;
import java.util.HashMap;
import java.util.Map;

/**
 * State of a long-lived view between resolutions. Native UI evaluates a binding with
 * {@code "binding_condition": "visibility_changed"} only when its control's visibility changes, so the bound
 * property keeps its last value otherwise. Accepted HUD packs use this to remember the last title that matched
 * a panel while unrelated titles arrive.
 */
public final class UiRetainedBindings {

    static final int MAX_CONTROLS = 4096;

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

    /** The last evaluated visibility and the values of the control's visibility-conditioned bindings. */
    record Control(boolean visible, Map<String, JsonElement> values) {

        Control {
            values = Map.copyOf(values);
        }

        static Control created() {
            // A new control has not been shown, so its first visible evaluation is a visibility change.
            return new Control(false, new HashMap<>());
        }

    }

}
