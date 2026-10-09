/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StorableObject;
import net.raphimc.viabedrock.api.model.NativeHudMessage;
import net.raphimc.viabedrock.api.resourcepack.ui.HudTitleUi;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.SetTitlePacket_TitleType;

/** Retains subtitle-before-title ordering without restarting a live title for subtitle updates. */
public final class NativeHudTitleState implements StorableObject {

    private String title = "";
    private String subtitle = "";
    private int fadeIn = 10;
    private int stay = 70;
    private int fadeOut = 20;
    private boolean nativeTitle;

    public NativeHudMessage update(final SetTitlePacket_TitleType type, final String text,
                                   final int in, final int hold, final int out, final ResourcePackStorage resources) {
        final boolean restart;
        switch (type) {
            case Title, TitleTextObject -> {
                this.title = text;
                restart = true;
            }
            case Subtitle, SubtitleTextObject -> {
                this.subtitle = text;
                restart = false;
            }
            case Times -> {
                if (in >= 0) {
                    this.fadeIn = Math.min(in, 72000);
                }
                if (hold >= 0) {
                    this.stay = Math.min(hold, 72000);
                }
                if (out >= 0) {
                    this.fadeOut = Math.min(out, 72000);
                }
                restart = false;
            }
            case Clear, Reset -> {
                this.title = "";
                this.subtitle = "";
                if (type == SetTitlePacket_TitleType.Reset) {
                    this.fadeIn = 10;
                    this.stay = 70;
                    this.fadeOut = 20;
                }
                restart = false;
            }
            default -> {
                return null;
            }
        }
        final var scene = this.title.isEmpty() ? null
                : new HudTitleUi(this.title, this.subtitle, this.fadeIn, this.stay, this.fadeOut).resolve(resources.getJsonUiProgram());
        if (scene == null) {
            if (!this.nativeTitle) {
                return null;
            }
            this.nativeTitle = false;
            return new NativeHudMessage("", false, 0);
        }
        this.nativeTitle = true;
        return new NativeHudMessage(scene.toString(), restart, this.fadeIn + this.stay + this.fadeOut);
    }

}
