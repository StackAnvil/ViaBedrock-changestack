/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StorableObject;
import net.raphimc.viabedrock.api.model.NativeHudInputs;
import net.raphimc.viabedrock.api.resourcepack.ui.HudTitleUi;
import net.raphimc.viabedrock.api.resourcepack.ui.UiRetainedBindings;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.SetTitlePacket_TitleType;

/** Retains subtitle-before-title ordering without restarting a live title for subtitle updates. */
public final class NativeHudTitleState implements StorableObject {

    private String title = "";
    private String subtitle = "";
    private Timing configuredTiming = Timing.DEFAULT;
    private Timing activeTiming = Timing.DEFAULT;
    private boolean nativeTitle;
    private final UiRetainedBindings rootBindings = new UiRetainedBindings();

    /** The native HUD controller publishes the current title text to persistent controls as well as title factories. */
    public String title() {
        return this.title;
    }

    public String subtitle() {
        return this.subtitle;
    }

    /** Persistent HUD controls keep visibility_changed binding values across the connection's title updates. */
    public UiRetainedBindings rootBindings() {
        return this.rootBindings;
    }

    /** Returns the inputs a frontend resolves, or null when the native title does not change. */
    public NativeHudInputs update(final SetTitlePacket_TitleType type, final String text,
                                  final int in, final int hold, final int out, final ResourcePackStorage resources, final int context) {
        final boolean restart;
        switch (type) {
            case Title, TitleTextObject -> {
                this.title = text;
                this.activeTiming = this.configuredTiming;
                restart = true;
            }
            case Subtitle, SubtitleTextObject -> {
                this.subtitle = text;
                restart = false;
            }
            case Times -> {
                // Native title instances retain the timing captured when their factory was created.
                this.configuredTiming = this.configuredTiming.update(in, hold, out);
                return null;
            }
            case Clear, Reset -> {
                this.title = "";
                this.subtitle = "";
                if (type == SetTitlePacket_TitleType.Reset) {
                    this.configuredTiming = Timing.DEFAULT;
                }
                restart = false;
            }
            default -> {
                return null;
            }
        }
        final var scene = this.title.isEmpty() ? null
                : new HudTitleUi(this.title, this.subtitle, this.activeTiming.fadeIn, this.activeTiming.stay, this.activeTiming.fadeOut).resolve(resources.getJsonUiProgram());
        if (scene == null) {
            if (!this.nativeTitle) {
                return null;
            }
            this.nativeTitle = false;
            return NativeHudInputs.clear(context, NativeHudInputs.Kind.TITLE);
        }
        this.nativeTitle = true;
        return new NativeHudInputs(context, NativeHudInputs.Kind.TITLE, NativeHudInputs.title(this.title, this.subtitle,
                this.activeTiming.fadeIn, this.activeTiming.stay, this.activeTiming.fadeOut).toString(), restart, this.activeTiming.ticks());
    }

    private record Timing(int fadeIn, int stay, int fadeOut) {

        private static final Timing DEFAULT = new Timing(10, 70, 20);

        private Timing update(final int in, final int hold, final int out) {
            return new Timing(in < 0 ? this.fadeIn : Math.min(in, 72000),
                    hold < 0 ? this.stay : Math.min(hold, 72000),
                    out < 0 ? this.fadeOut : Math.min(out, 72000));
        }

        private int ticks() {
            return this.fadeIn + this.stay + this.fadeOut;
        }

    }

}
