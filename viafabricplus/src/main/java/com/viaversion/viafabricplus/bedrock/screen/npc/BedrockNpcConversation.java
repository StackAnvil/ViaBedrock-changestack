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

import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import java.net.URI;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Retain original sparse command indices and retire replaced scenes without sending an exit. */
final class BedrockNpcConversation {

    private final BedrockNpcScene scene;
    private final Set<NativeUiScene.Node> controls = Collections.newSetFromMap(new IdentityHashMap<>());
    private boolean retired;

    BedrockNpcConversation(final BedrockNpcScene scene) {
        this.scene = scene;
        this.collect(scene.root());
    }

    BedrockNpcScene scene() {
        return this.scene;
    }

    boolean current() {
        return !this.retired;
    }

    void retire() {
        this.retired = true;
    }

    boolean activate(final NativeUiScene.Node node, final IntConsumer response, final Consumer<URI> openLink) {
        if (this.retired || !this.controls.contains(node)) {
            return false;
        }
        if (node.has("url")) {
            openLink.accept(BedrockNpcScene.link(node));
            return false;
        }
        if (!node.has("action")) {
            return false;
        }
        this.retired = true;
        response.accept(node.action());
        return true;
    }

    void cancel(final IntConsumer response) {
        if (this.retired) {
            return;
        }
        this.retired = true;
        response.accept(-1);
    }

    private void collect(final NativeUiScene.Node node) {
        if (node.interactive()) {
            this.controls.add(node);
        }
        node.children().forEach(this::collect);
    }

}
