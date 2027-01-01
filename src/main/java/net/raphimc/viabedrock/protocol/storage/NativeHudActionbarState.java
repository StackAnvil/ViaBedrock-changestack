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

import net.pistonmaster.stackanvil.hud.ActionBarState;

import com.viaversion.viaversion.api.connection.StorableObject;
import net.raphimc.viabedrock.api.model.NativeHudInputs;
import net.raphimc.viabedrock.api.model.NativeHudMessage;
import net.raphimc.viabedrock.api.resourcepack.ui.HudActionbarUi;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.SetTitlePacket_TitleType;

/** Action-bar instances expire independently; title clear, reset and timing packets do not affect them. */
public final class NativeHudActionbarState implements StorableObject {

    private final ActionBarState state = new ActionBarState();

    public NativeHudInputs update(final SetTitlePacket_TitleType type, final String text, final ResourcePackStorage resources, final int context) {
        if (type != SetTitlePacket_TitleType.Actionbar && type != SetTitlePacket_TitleType.ActionbarTextObject) {
            return null;
        }
        final var change = this.state.update(text, () -> new HudActionbarUi(text).resolve(resources.getJsonUiProgram()) != null);
        if (change == ActionBarState.Change.NONE) {
            return null;
        }
        if (change == ActionBarState.Change.CLEAR) {
            return NativeHudInputs.clear(context, NativeHudInputs.Kind.ACTIONBAR);
        }
        return new NativeHudInputs(context, NativeHudInputs.Kind.ACTIONBAR, NativeHudInputs.actionbar(text).toString(), true,
                NativeHudMessage.ANIMATION_LIFETIME);
    }

}
