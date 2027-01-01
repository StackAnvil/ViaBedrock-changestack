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

import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import net.pistonmaster.stackanvil.jsonui.NativeUiController;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiSceneScreen.AnimatedDialog;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;

/** Original form identities and typed values, independent of the shared authored-screen renderer. */
final class BedrockFormController implements NativeUiController, AnimatedDialog {

    private final ClientPacketListener owner;
    private final int formId;
    private final BedrockCustomFormState custom;
    private final BedrockActionFormText text;
    private final BedrockActionFormSource action;
    /** The settings screen that shows a server settings form, or null for an ordinary server form. */
    private Screen settings;
    private BedrockFormScene scene;
    private boolean responded;
    private Runnable pendingResponse;

    BedrockFormController(final ClientPacketListener owner, final int formId, final BedrockFormScene scene,
                          final BedrockCustomFormState custom) {
        this(owner, formId, scene, custom, null);
    }

    BedrockFormController(final ClientPacketListener owner, final int formId, final BedrockFormScene scene,
                          final BedrockCustomFormState custom, final BedrockActionFormText text) {
        this(owner, formId, scene, custom, text, null);
    }

    BedrockFormController(final ClientPacketListener owner, final int formId, final BedrockFormScene scene,
                          final BedrockCustomFormState custom, final BedrockActionFormText text,
                          final BedrockActionFormSource action) {
        if (custom != null && (text != null || action != null)) {
            throw new IllegalArgumentException("Custom forms carry their own inputs");
        }
        this.owner = owner;
        this.formId = formId;
        this.scene = scene;
        this.custom = custom;
        this.text = text;
        this.action = action;
    }

    /**
     * A server settings form, shown from the settings screen. Leaving it submits its values and returns to that screen,
     * as leaving the native settings screen submits the form.
     */
    static BedrockFormController serverSettings(final ClientPacketListener owner, final int formId,
                                                final BedrockCustomFormState custom, final Screen settings) {
        final BedrockFormController controller = new BedrockFormController(owner, formId, custom.scene(), custom);
        controller.settings = settings;
        return controller;
    }

    @Override
    public String title() {
        return this.scene.fallback().title();
    }

    @Override
    public boolean renderHud() {
        return this.scene.fallback().forceRenderBelow();
    }

    @Override
    public NativeUiScene.Node root() {
        return this.scene.root();
    }

    @Override
    public void validateVisibleControls() {
        this.scene.validateVisibleControls();
    }

    @Override
    public void validateResponseControls(final List<NativeUiScene.Node> controls) {
        if (!this.root().flag("empty_action_collection", false) && !this.scene.fallback().buttons().isEmpty()
                && controls.stream().noneMatch(node -> node.action() >= 0)) {
            throw new IllegalArgumentException("Native form has no usable response controls");
        }
    }

    @Override
    public boolean current() {
        return BedrockNativeForms.current(this.owner);
    }

    @Override
    public Inputs inputs() {
        return this.custom != null ? this.custom : this.text;
    }

    @Override
    public void refresh() {
        if (this.custom != null) {
            this.scene = this.custom.scene();
        } else if (this.action != null) {
            this.scene = this.action.scene();
        }
    }

    @Override
    public boolean refreshRequested() {
        return this.action != null && this.action.takeChanged();
    }

    @Override
    public Activation activate(final NativeUiScene.Node node) {
        if (this.responded) {
            return Activation.STAY;
        }
        if (this.custom == null) {
            if (node.string("command", "").equals("submit")) {
                if (this.text == null) {
                    return Activation.STAY;
                }
                this.responded = true;
                final var response = this.text.response();
                this.pendingResponse = () -> BedrockNativeForms.respond(this.owner, this.formId, response);
                return Activation.CLOSE;
            }
            if (node.has("input")) {
                return Activation.STAY;
            }
            this.respond(node.action());
            return Activation.CLOSE;
        }
        final String command = node.string("command", "");
        if (this.settings != null && (command.equals("cancel") || command.equals("submit") || node.action() == -1)) {
            return this.dismiss();
        }
        if (command.equals("cancel") || node.action() == -1) {
            this.cancel();
            return Activation.CLOSE;
        }
        if (command.equals("submit")) {
            final var response = this.custom.response();
            this.responded = true;
            this.pendingResponse = () -> BedrockNativeForms.respond(this.owner, this.formId, response);
            return Activation.CLOSE;
        }
        if (!node.has("input")) {
            return Activation.STAY;
        }
        final var input = node.properties().getAsJsonObject("input");
        final int index = input.get("index").getAsBigDecimal().intValueExact();
        if (command.equals("expand")) {
            this.custom.expand(index);
        } else if (input.has("option")) {
            this.custom.select(index, input.get("option").getAsBigDecimal().intValueExact());
        } else if (this.custom.type(index).equals("toggle")) {
            this.custom.toggle(index);
        } else if (this.custom.isSlider(index)) {
            this.custom.adjust(index, 1);
        }
        return Activation.STAY;
    }

    @Override
    public void finishExit() {
        final Runnable response = this.pendingResponse;
        this.pendingResponse = null;
        if (response != null) {
            response.run();
        }
    }

    @Override
    public boolean clearDialog() {
        this.pendingResponse = null;
        this.responded = true;
        return true;
    }

    @Override
    public Activation dismiss() {
        if (this.settings == null) {
            return NativeUiController.super.dismiss();
        }
        this.cancel();
        Minecraft.getInstance().gui.setScreen(this.settings);
        return Activation.REPLACED;
    }

    @Override
    public void cancel() {
        if (this.settings == null) {
            this.respond(-1);
        } else if (!this.responded) {
            this.responded = true;
            BedrockServerSettings.respond(this.owner, this.formId, this.custom.response());
        }
    }

    private void respond(final int action) {
        if (this.responded) {
            return;
        }
        this.responded = true;
        this.pendingResponse = () -> BedrockNativeForms.respond(this.owner, this.formId, action);
    }

    @Override
    public void failed(final RuntimeException error) {
        if (this.responded || !this.current()) {
            return;
        }
        ViaFabricPlusBedrock.impl().logger().warn("Could not render native form; requesting its ordinary controls", error);
        this.responded = true;
        final Minecraft client = Minecraft.getInstance();
        if (this.settings != null) {
            BedrockServerSettings.fallback(this.owner, this.formId);
            client.gui.setScreen(null);
        } else if (this.custom == null) {
            client.gui.setScreen(new BedrockFallbackFormScreen(this.owner, this.formId, this.scene.fallback()));
        } else {
            BedrockNativeForms.fallback(this.owner, this.formId);
            client.gui.setScreen(null);
        }
    }

}
