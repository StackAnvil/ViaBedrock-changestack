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

import net.pistonmaster.stackanvil.hud.ToastQueue;

import com.viaversion.viaversion.api.connection.StorableObject;

/**
 * Orders toasts like the 1.26.60.5 ToastManager: first in, first out, one popup at a time. A toast
 * slides out once its display time has passed since it started showing, and the next toast starts after the
 * 0.4 s slide-out ends. A ToastRequest toast shows for the 3 s default duration including the slide-in.
 */
public final class NativeToastQueue extends ToastQueue implements StorableObject {

    private final StockNotice notice = new StockNotice();

    public StockNotice notice() {
        return this.notice;
    }

}
