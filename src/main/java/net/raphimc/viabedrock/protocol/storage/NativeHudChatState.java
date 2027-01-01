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

import net.pistonmaster.stackanvil.hud.ChatHistory;

import com.viaversion.viaversion.api.connection.StorableObject;
import java.util.List;
import net.raphimc.viabedrock.api.model.NativeHudInputs;
import net.raphimc.viabedrock.api.model.NativeHudMessage;
import net.raphimc.viabedrock.api.resourcepack.ui.HudChatUi;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.api.resourcepack.ui.UiFactoryInstances;

/** Bounded notification history; stable creation IDs let the client retain each authored animation clock. */
public final class NativeHudChatState implements StorableObject {

    private final ChatHistory<UiFactoryInstances.Instance> history = new ChatHistory<>();

    public Presentation update(final String text, final JsonUiProgram program, final int context) {
        final var instance = HudChatUi.instance(this.history.nextId(), text);
        final var candidate = new HudChatUi(text, List.of(instance));
        final boolean javaVisible = candidate.javaVisible(program);
        final var preview = candidate.resolve(program);
        if (preview == null) {
            return new Presentation(true, null);
        }
        if (!HudChatUi.hasContent(preview)) {
            return new Presentation(javaVisible, null);
        }
        final var next = this.history.preview(instance);
        final var scene = new HudChatUi(text, next).resolve(program);
        if (scene == null) {
            return new Presentation(true, null);
        }
        this.history.append(instance);
        return new Presentation(javaVisible, new NativeHudInputs(context, NativeHudInputs.Kind.CHAT,
                NativeHudInputs.chat(text, next).toString(), false, NativeHudMessage.ANIMATION_LIFETIME));
    }

    public record Presentation(boolean javaVisible, NativeHudInputs notification) { }

}
