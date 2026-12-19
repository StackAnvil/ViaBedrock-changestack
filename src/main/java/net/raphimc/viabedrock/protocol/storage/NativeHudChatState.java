/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StorableObject;
import java.util.ArrayList;
import java.util.List;
import net.raphimc.viabedrock.api.model.NativeHudInputs;
import net.raphimc.viabedrock.api.model.NativeHudMessage;
import net.raphimc.viabedrock.api.resourcepack.ui.HudChatUi;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.api.resourcepack.ui.UiFactoryInstances;

/** Bounded notification history; stable creation IDs let the client retain each authored animation clock. */
public final class NativeHudChatState implements StorableObject {

    private static final int MAX_NOTIFICATIONS = 15;
    private final List<UiFactoryInstances.Instance> instances = new ArrayList<>();
    private long nextId;

    public Presentation update(final String text, final JsonUiProgram program, final int context) {
        final var instance = HudChatUi.instance(this.nextId + 1, text);
        final var candidate = new HudChatUi(text, List.of(instance));
        final boolean javaVisible = candidate.javaVisible(program);
        final var preview = candidate.resolve(program);
        if (preview == null) {
            return new Presentation(true, null);
        }
        if (!HudChatUi.hasContent(preview)) {
            return new Presentation(javaVisible, null);
        }
        final var next = new ArrayList<>(this.instances);
        next.add(instance);
        if (next.size() > MAX_NOTIFICATIONS) {
            next.removeFirst();
        }
        final var scene = new HudChatUi(text, next).resolve(program);
        if (scene == null) {
            return new Presentation(true, null);
        }
        this.instances.clear();
        this.instances.addAll(next);
        this.nextId++;
        return new Presentation(javaVisible, new NativeHudInputs(context, NativeHudInputs.Kind.CHAT,
                NativeHudInputs.chat(text, next).toString(), false, NativeHudMessage.ANIMATION_LIFETIME));
    }

    public record Presentation(boolean javaVisible, NativeHudInputs notification) { }

}
