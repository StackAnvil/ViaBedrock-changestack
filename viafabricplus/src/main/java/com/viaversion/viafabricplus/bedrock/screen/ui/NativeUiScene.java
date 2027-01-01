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
package com.viaversion.viafabricplus.bedrock.screen.ui;

import net.pistonmaster.stackanvil.jsonui.UiScene;

import com.viaversion.viafabricplus.bedrock.json.GsonTrees;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Set;

/** Adapts the client renderer registry and the protocol's JSON trees to the layout engine. */
public final class NativeUiScene extends UiScene {

    // The retail web view is disabled. Debug and editor overlays need their own active
    // screens. GIFs use client-managed files for store and event art. A server form cannot
    // supply that file through a pack texture or grant access to a local path.
    private static final Set<String> INACTIVE_OVERLAYS = Set.of(
            "web_view_renderer", "debug_screen_renderer", "animated_gif_renderer",
            "editor_gizmo_renderer", "editor_compass_renderer", "editor_volume_highlight_renderer");

    public NativeUiScene(final Node root) {
        super(root);
    }

    public static NativeUiScene parse(final String json, final Set<String> renderers) {
        return parse(JsonParser.parseString(json).getAsJsonObject(), renderers);
    }

    /** Reads a scene resolved by ViaBedrock without serializing its shaded Gson tree to text and parsing it again. */
    public static NativeUiScene parse(final com.viaversion.viaversion.libs.gson.JsonObject scene, final Set<String> renderers) {
        return parse(GsonTrees.toMinecraft(scene).getAsJsonObject(), renderers);
    }

    private static NativeUiScene parse(final JsonObject scene, final Set<String> renderers) {
        return new NativeUiScene(UiScene.parse(scene, (name, properties) -> supported(name, properties, renderers)).root());
    }

    public static void validateVisibleControls(final Node node, final Set<String> renderers) {
        UiScene.validateVisibleControls(node, (name, properties) -> supported(name, properties, renderers));
    }

    private static boolean supported(final String renderer, final JsonObject properties, final Set<String> renderers) {
        return NativeUiRenderer.shared(renderer) || renderers.contains(renderer) || INACTIVE_OVERLAYS.contains(renderer)
                    || renderer.equals("profile_image_renderer") && emptyProfile(properties.get("property_bag"))
                    || renderer.equals(NativeUiItem.RENDERER) && NativeUiItem.packed(properties.get("item_id_aux"), properties.get("property_bag")) != null;
    }

    // An unbound gamerpic leaves the image underneath visible. Active profiles need a host.
    private static boolean emptyProfile(final JsonElement bag) {
        if (bag == null || !bag.isJsonObject()) {
            return true;
        }
        final JsonElement options = bag.getAsJsonObject().get("#profile_image_options");
        if (options == null || !options.isJsonObject()) {
            return true;
        }
        final JsonElement type = options.getAsJsonObject().get("type");
        if (type == null || !type.isJsonPrimitive() || !type.getAsJsonPrimitive().isNumber()) {
            return true;
        }
        final double value = type.getAsDouble();
        return value < 1 || value > 9;
    }

}
