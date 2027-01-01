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
package com.viaversion.viafabricplus.bedrock.screen.npc;

import com.google.gson.JsonParser;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import java.net.URI;
import java.util.Set;

/** Conversation authority stays separate from forms and their contiguous response indices. */
record BedrockNpcScene(String identifier, String title, NativeUiScene.Node root, String editorSource) {

    static final Set<String> RENDERERS = Set.of("hover_text_renderer", "actor_portrait_renderer", "live_horse_renderer", "live_player_renderer");

    BedrockNpcScene(final String identifier, final String title, final NativeUiScene.Node root) {
        this(identifier, title, root, null);
    }

    /** A scene the client resolved; an editor scene keeps the editor source its controller edits locally. */
    static BedrockNpcScene parse(final String identifier, final String scene, final String editorSource) {
        final var document = JsonParser.parseString(scene).getAsJsonObject();
        if (!identifier.equals(document.get("response_id").getAsString())) {
            throw new IllegalArgumentException("Native NPC response identity does not match its scene");
        }
        final var root = NativeUiScene.parse(scene, RENDERERS).root();
        validate(root);
        return new BedrockNpcScene(identifier, document.getAsJsonObject("conversation").get("title").getAsString(), root,
            document.get("format").getAsInt() == 2 ? editorSource : null);
    }

    private static void validate(final NativeUiScene.Node node) {
        if (node.has("action") && (node.action() < -1 || node.action() >= 256)) {
            throw new IllegalArgumentException("Invalid native NPC response index");
        }
        if (node.has("url")) {
            link(node);
            if (node.has("action")) {
                throw new IllegalArgumentException("NPC URL also has a command response");
            }
        }
        for (final var child : node.children()) {
            validate(child);
        }
    }

    static URI link(final NativeUiScene.Node node) {
        final URI uri = URI.create(node.string("url", ""));
        if (uri.getHost() == null || !("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))) {
            throw new IllegalArgumentException("Invalid native NPC link");
        }
        return uri;
    }

}
