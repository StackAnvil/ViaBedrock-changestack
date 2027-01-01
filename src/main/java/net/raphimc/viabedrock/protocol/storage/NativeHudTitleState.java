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
package net.raphimc.viabedrock.protocol.storage;

import net.pistonmaster.stackanvil.hud.TitleState;

import com.viaversion.viaversion.api.connection.StorableObject;
import net.raphimc.viabedrock.api.model.NativeHudInputs;
import net.raphimc.viabedrock.api.resourcepack.ui.HudTitleUi;
import net.raphimc.viabedrock.api.resourcepack.ui.UiRetainedBindings;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.SetTitlePacket_TitleType;

import java.util.function.LongSupplier;

/**
 * Native title data: text published to persistent HUD controls, a subtitle staged for the next title, and the
 * visible title factory. Bedrock 1.26.60.5 installed-client fixtures distinguish these lifetimes. A title creates
 * a factory from the staged subtitle and starts a title period. During that period a subtitle publishes at once,
 * also after Clear or Reset. After natural expiry it is only staged for the next title. Clear hides the factory
 * and keeps the published text. Reset keeps both and restores the default timing for later titles.
 */
public final class NativeHudTitleState implements StorableObject {

    private final TitleState state;
    private TitleState.Timing pendingJavaTiming;
    private String javaSubtitle = "";
    private UiRetainedBindings factoryBindings = new UiRetainedBindings();
    private final UiRetainedBindings rootBindings = new UiRetainedBindings();

    public NativeHudTitleState() {
        this(System::nanoTime);
    }

    /** The clock supplies monotonic nanoseconds for the title period. */
    public NativeHudTitleState(final LongSupplier clock) {
        this.state = new TitleState(clock);
    }

    /** The title text published to persistent controls. It outlives the factory on Clear, Reset and expiry. */
    public String title() {
        return this.state.title();
    }

    public String subtitle() {
        return this.state.subtitle();
    }

    /** Persistent HUD controls keep visibility_changed and once binding values across the connection's title updates. */
    public UiRetainedBindings rootBindings() {
        return this.rootBindings;
    }

    /** Returns whether the subtitle sent to the Java HUD differs from the requested value. */
    public boolean setJavaSubtitle(final String text) {
        final boolean changed = !this.javaSubtitle.equals(text);
        this.javaSubtitle = text;
        return changed;
    }

    /** Java restarts a visible title on a timing update. Apply changes only when the next Java title starts. */
    public TitleState.Timing takeJavaTiming() {
        final var pending = this.pendingJavaTiming;
        this.pendingJavaTiming = null;
        return pending;
    }

    /** Returns the inputs a frontend resolves, or null when the native title does not change. */
    public NativeHudInputs update(final SetTitlePacket_TitleType type, final String text,
                                  final int in, final int hold, final int out, final ResourcePackStorage resources, final int context) {
        final TitleState.Event event = switch (type) {
            case Title, TitleTextObject -> TitleState.Event.TITLE;
            case Subtitle, SubtitleTextObject -> TitleState.Event.SUBTITLE;
            case Times -> TitleState.Event.TIMES;
            case Clear -> TitleState.Event.CLEAR;
            case Reset -> TitleState.Event.RESET;
            default -> null;
        };
        if (event == null) {
            return null;
        }
        final var change = this.state.update(event, text, in, hold, out);
        if (event == TitleState.Event.TIMES || event == TitleState.Event.RESET) {
            this.pendingJavaTiming = this.state.configuredTiming();
        }
        if (change == null || context == 0) {
            return null;
        }
        if (change.restart()) {
            this.factoryBindings = new UiRetainedBindings();
        }
        final var timing = change.timing();
        final var inputs = NativeHudInputs.title(this.title(), this.subtitle(), timing.fadeIn(), timing.stay(),
                timing.fadeOut(), this.factoryBindings);
        final var scene = !change.visible() ? null : new HudTitleUi(this.title(), this.subtitle(), timing.fadeIn(),
                timing.stay(), timing.fadeOut(), this.factoryBindings).resolve(resources.getJsonUiProgram());
        if (this.state.present(scene != null)) {
            return NativeHudInputs.clear(context, NativeHudInputs.Kind.TITLE);
        }
        return scene == null ? null : new NativeHudInputs(context, NativeHudInputs.Kind.TITLE, inputs.toString(),
                change.restart(), timing.ticks());
    }

}
