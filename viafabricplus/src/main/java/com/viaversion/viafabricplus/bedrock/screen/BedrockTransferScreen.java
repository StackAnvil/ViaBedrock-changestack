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
package com.viaversion.viafabricplus.bedrock.screen;

import net.raphimc.viabedrock.protocol.storage.TransferScreenOptions;

public record BedrockTransferScreen(TransferScreenOptions options, long startedAt) {

    private static final ScopedValue<BedrockTransferScreen> CURRENT = ScopedValue.newInstance();

    public static void duringTransfer(final TransferScreenOptions options, final String host, final int port, final Runnable connect) {
        if (options == null || !options.host().equals(host) || options.port() != port) {
            connect.run();
            return;
        }
        ScopedValue.where(CURRENT, new BedrockTransferScreen(options, System.nanoTime())).run(connect);
    }

    public static BedrockTransferScreen current() {
        return CURRENT.isBound() ? CURRENT.get() : null;
    }

    public boolean showCancel(final long now) {
        if (Boolean.FALSE.equals(this.options.cancelVisible())) {
            return false;
        }
        final Float delay = this.options.cancelDelaySeconds();
        return delay == null || !Float.isFinite(delay) || now - this.startedAt >= delay * 1_000_000_000D;
    }

}
