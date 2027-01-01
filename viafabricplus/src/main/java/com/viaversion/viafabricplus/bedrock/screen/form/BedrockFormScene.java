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
package com.viaversion.viafabricplus.bedrock.screen.form;

import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiRenderer;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.raphimc.viabedrock.api.resourcepack.ui.ServerFormUi;

/** A bounded, core-resolved scene. Layout never interprets server response indices. */
public record BedrockFormScene(NativeUiScene.Node root, Fallback fallback) {

    private static final Set<String> RENDERERS = Set.of("hover_text_renderer", "live_horse_renderer", "live_player_renderer",
        NativeUiRenderer.GRADIENT_RENDERER);

    public static BedrockFormScene parse(final String json) {
        final JsonObject scene = JsonParser.parseString(json).getAsJsonObject();
        final Fallback fallback = fallback(scene);
        final NativeUiScene.Node root = NativeUiScene.parse(json, RENDERERS).root();
        validateActions(root, fallback.sourceButtonCount());
        return new BedrockFormScene(root, fallback);
    }

    private static void validateActions(final NativeUiScene.Node node, final int count) {
        if (node.has("action") && (node.action() < -1 || node.action() >= count)) {
            throw new IllegalArgumentException("Invalid native form response index");
        }
        for (final var child : node.children()) {
            validateActions(child, count);
        }
    }

    public static Fallback fallback(final String json) {
        return fallback(JsonParser.parseString(json).getAsJsonObject());
    }

    void validateVisibleControls() {
        NativeUiScene.validateVisibleControls(this.root, RENDERERS);
    }

    private static Fallback fallback(final JsonObject scene) {
        final JsonObject form = scene.getAsJsonObject("fallback");
        if (form == null) {
            throw new IllegalArgumentException("Missing native form fallback");
        }
        final List<FallbackButton> buttons = new ArrayList<>();
        if (form.has("buttons")) {
            final var entries = form.getAsJsonArray("buttons");
            if (entries.size() > 1024) {
                throw new IllegalArgumentException("Too many form buttons");
            }
            for (int index = 0; index < entries.size(); index++) {
                buttons.add(new FallbackButton(index, string(entries.get(index).getAsJsonObject(), "text", "")));
            }
        }
        final boolean forceRenderBelow = scene.has("force_render_below") && scene.get("force_render_below").getAsBoolean();
        final var original = new Fallback(string(form, "title", ""), string(form, "content", ""), buttons.size(), buttons, forceRenderBelow);
        if (!scene.has("root") || !scene.get("root").isJsonObject() || !scene.has("format")) {
            return original;
        }
        try {
            // Custom forms retain their title and typed input fallback in the protocol layer.
            if (scene.get("format").getAsInt() != 1) {
                return original;
            }
            final var presentation = ServerFormUi.presentation(scene);
            if (presentation.buttons().isEmpty() || presentation.buttons().keySet().stream()
                    .anyMatch(index -> index < 0 || index >= original.sourceButtonCount())) {
                return original;
            }
            final List<FallbackButton> projected = new ArrayList<>();
            for (final var button : original.buttons()) {
                final String caption = presentation.buttons().get(button.responseIndex());
                if (caption != null) {
                    projected.add(new FallbackButton(button.responseIndex(),
                        caption.isBlank() ? button.caption() : caption));
                }
            }
            return new Fallback(presentation.title(), presentation.content(), original.sourceButtonCount(), projected, forceRenderBelow);
        } catch (final RuntimeException _) {
            // A rejected scene can still carry an intact original form.
            return original;
        }
    }

    public static String string(final JsonObject properties, final String key, final String fallback) {
        final JsonElement value = properties.get(key);
        return value == null || !value.isJsonPrimitive() ? fallback : value.getAsString();
    }

    public record FallbackButton(int responseIndex, String caption) {
    }

    public record Fallback(String title, String content, int sourceButtonCount, List<FallbackButton> buttons, boolean forceRenderBelow) {
        public Fallback {
            buttons = List.copyOf(buttons);
        }

        public Fallback(final String title, final String content, final int sourceButtonCount, final List<FallbackButton> buttons) {
            this(title, content, sourceButtonCount, buttons, false);
        }
    }

}
