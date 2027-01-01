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

import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import net.pistonmaster.stackanvil.jsonui.NativeUiController;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import com.mojang.blaze3d.Blaze3D;
import com.viaversion.viaversion.libs.gson.JsonParser;
import net.raphimc.viabedrock.api.resourcepack.ui.NpcDialogueUi;
import net.raphimc.viabedrock.api.resourcepack.ui.NpcEditorState;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.resources.Identifier;

final class BedrockNpcController implements NativeUiController, NativeUiController.Inputs {

    private final ClientPacketListener owner;
    private final BedrockNpcConversation conversation;
    private final NpcEditorState editor;
    private final NpcDialogueUi resolver;
    private BedrockNpcScene editorScene;
    private final Set<NativeUiScene.Node> editorControls = Collections.newSetFromMap(new IdentityHashMap<>());

    BedrockNpcController(final ClientPacketListener owner, final BedrockNpcScene scene, final NpcDialogueUi resolver) {
        this.owner = owner;
        this.conversation = new BedrockNpcConversation(scene);
        if (scene.editorSource() == null) {
            this.editor = null;
            this.resolver = null;
        } else {
            final var source = JsonParser.parseString(scene.editorSource()).getAsJsonObject();
            if (!scene.identifier().equals(source.get("response_id").getAsString())) {
                throw new IllegalArgumentException("NPC editor identity does not match its scene");
            }
            this.editor = new NpcEditorState(source);
            this.resolver = resolver;
            this.editorScene = scene;
            this.collectEditorControls(scene.root());
        }
    }

    String identifier() {
        return this.conversation.scene().identifier();
    }

    void retire() {
        this.conversation.retire();
    }

    boolean ownedBy(final ClientPacketListener owner) {
        return this.owner == owner;
    }

    @Override
    public String title() {
        return this.editor == null ? this.conversation.scene().title() : this.editorScene.title();
    }

    @Override
    public NativeUiScene.Node root() {
        return this.editor == null ? this.conversation.scene().root() : this.editorScene.root();
    }

    @Override
    public void validateVisibleControls() {
        NativeUiScene.validateVisibleControls(this.root(), BedrockNpcScene.RENDERERS);
    }

    @Override
    public void validateResponseControls(final List<NativeUiScene.Node> controls) {
        // Commands can be hidden or disabled by the authored scene. Escape still sends the exit response.
        for (final var node : controls) {
            if (!node.has("action") && !node.has("url")
                && !(this.editor != null && (node.has("command") || node.has("input")))) {
                throw new IllegalArgumentException("Unsupported native NPC interaction");
            }
        }
    }

    @Override
    public boolean current() {
        return this.conversation.current() && BedrockNativeNpcs.current(this) && BedrockNativeNpcs.connected(this.owner);
    }

    @Override
    public Activation activate(final NativeUiScene.Node node) {
        if (!this.current()) {
            return Activation.STAY;
        }
        if (this.editor != null) {
            if (!this.editorControls.contains(node) || !node.has("command")) {
                return Activation.STAY;
            }
            this.editor.activate(node.string("command", ""), node.has("selection")
                ? node.get("selection").getAsBigDecimal().intValueExact() : -1);
            this.sendEditorUpdates();
            if (this.editor.closed()) {
                this.conversation.cancel(this::respond);
                return Activation.CLOSE;
            }
            return Activation.STAY;
        }
        return this.conversation.activate(node, this::respond, Blaze3D::openUri)
            ? Activation.CLOSE : Activation.STAY;
    }

    @Override
    public void cancel() {
        if (!this.current()) {
            return;
        }
        if (this.editor != null) {
            while (!this.editor.closed()) {
                this.editor.cancel();
            }
            this.sendEditorUpdates();
        }
        this.conversation.cancel(this::respond);
    }

    @Override
    public Activation dismiss() {
        if (this.editor == null) {
            return NativeUiController.super.dismiss();
        }
        if (!this.current()) {
            return Activation.STAY;
        }
        this.editor.cancel();
        this.sendEditorUpdates();
        if (this.editor.closed()) {
            this.conversation.cancel(this::respond);
            return Activation.CLOSE;
        }
        return Activation.STAY;
    }

    @Override
    public void refresh() {
        if (this.editor != null && !this.editor.closed()) {
            this.editorScene = BedrockNpcScene.parse(this.identifier(), this.resolver.resolve(this.editor).toString(),
                this.editorScene.editorSource());
            this.editorControls.clear();
            this.collectEditorControls(this.editorScene.root());
        }
    }

    @Override
    public Inputs inputs() {
        return this.editor == null ? null : this;
    }

    @Override
    public int maxLength(final int index) {
        return this.editor.maxLength(index);
    }

    @Override
    public String text(final int index) {
        return this.editor.text(index);
    }

    @Override
    public String placeholder(final int index) {
        return this.resolver.placeholder(this.editor, index);
    }

    @Override
    public boolean isSlider(final int index) {
        return false;
    }

    @Override
    public void slide(final int index, final double fraction) {
        throw new IllegalArgumentException("NPC editor has no slider input");
    }

    @Override
    public void adjust(final int index, final int direction) {
        throw new IllegalArgumentException("NPC editor has no slider input");
    }

    @Override
    public boolean setText(final int index, final String value) {
        if (!this.current()) {
            return false;
        }
        final boolean changed = this.editor.setText(index, value);
        this.sendEditorUpdates();
        return changed;
    }

    private void collectEditorControls(final NativeUiScene.Node node) {
        if (node.interactive()) {
            this.editorControls.add(node);
        }
        node.children().forEach(this::collectEditorControls);
    }

    private void sendEditorUpdates() {
        if (!BedrockNativeNpcs.current(this) || !BedrockNativeNpcs.connected(this.owner)) {
            return;
        }
        for (final var update : this.editor.drainUpdates()) {
            final var response = new CompoundTag();
            response.putInt("edit_type", update.type().getValue());
            response.putString("data", update.data());
            response.putInt("action_index", update.actionIndex());
            this.owner.send(new ServerboundCustomClickActionPacket(Identifier.parse(this.identifier()), Optional.of(response)));
        }
    }

    private void respond(final int action) {
        if (!BedrockNativeNpcs.current(this) || !BedrockNativeNpcs.connected(this.owner)) {
            return;
        }
        respond(this.owner, Identifier.parse(this.identifier()), action);
    }

    static void reject(final ClientPacketListener owner, final String identifier) {
        final var id = Identifier.tryParse(identifier);
        if (id != null && BedrockNativeNpcs.connected(owner)) {
            respond(owner, id, -1);
        }
    }

    private static void respond(final ClientPacketListener owner, final Identifier identifier, final int action) {
        final CompoundTag response = new CompoundTag();
        if (action < 0) {
            response.putBoolean("exit", true);
        } else {
            response.putInt("button_id", action);
        }
        owner.send(new ServerboundCustomClickActionPacket(identifier, Optional.of(response)));
    }

    @Override
    public void failed(final RuntimeException error) {
        if (!this.current()) {
            return;
        }
        ViaFabricPlusBedrock.impl().logger().error("Native NPC scene could not be rendered", error);
        this.cancel();
        BedrockNativeNpcs.close(this);
    }

}
