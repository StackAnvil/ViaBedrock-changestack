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
package com.viaversion.viafabricplus.bedrock.screen.container;

import java.util.List;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;

/**
 * The native beacon screen's local effect selection. A native 1.26.60.5 beacon starts from the block's effects,
 * changes the selection on each effect press and leaves the secondary effect unchanged when the primary changes.
 * Confirm sends the selection, consumes the payment and keeps the screen open; it stays locked until the selection
 * changes again. Effects use the {@link ContainerUi.Kind#BEACON_EFFECTS} codes.
 */
final class NativeBeaconSelection {

    private boolean local;
    private boolean dirty;
    private int primary;
    private int secondary;

    /** Follows the block's effects until the player selects one. */
    void block(final int primary, final int secondary) {
        if (this.local) {
            return;
        }
        this.primary = primary;
        this.secondary = secondary;
    }

    int primary() {
        return this.primary;
    }

    int secondary() {
        return this.secondary;
    }

    List<Integer> data(final int level) {
        return List.of(Math.clamp(level, 0, 4), this.primary, this.secondary, this.dirty ? 1 : 0);
    }

    /**
     * Applies a press of a named native button. Only an active button acts; a selected effect, a locked effect and the
     * hidden extra button ignore the press, as native does.
     */
    Action press(final String button, final int level, final boolean payment) {
        final int index = ContainerUi.BEACON_BUTTONS.indexOf(button);
        if (index < 0 || ContainerUi.beaconState(index, this.data(level), payment) != 0) {
            return Action.NONE;
        }
        if (index == 1) {
            return Action.CLOSE;
        }
        if (index == 0) {
            // Native drops the effects the pyramid cannot power before it sends the request.
            if (level < ContainerUi.beaconLevel(this.primary)) {
                this.primary = 0;
            }
            if (level != 4) {
                this.secondary = 0;
            }
            this.dirty = false;
            return Action.CONFIRM;
        }
        this.local = true;
        this.dirty = true;
        if (index <= 6) {
            this.primary = index - 1;
        } else {
            this.secondary = index == 7 ? 6 : this.primary;
        }
        return Action.NONE;
    }

    /** What a button press asks the screen to do. */
    enum Action {

        NONE, CLOSE, CONFIRM

    }

}
