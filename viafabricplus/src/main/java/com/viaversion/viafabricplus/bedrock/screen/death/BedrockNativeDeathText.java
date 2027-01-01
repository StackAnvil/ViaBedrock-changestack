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
package com.viaversion.viafabricplus.bedrock.screen.death;

import java.util.Objects;
import java.util.UUID;
import net.minecraft.network.Connection;
import net.raphimc.viabedrock.api.model.NativeDeathText;

/**
 * The last native death reason of the current connection. ViaBedrock sends it right before the Java death packet, with
 * the local actor lifetime and the plain Java projection that it belongs to.
 */
public final class BedrockNativeDeathText {

    private static Connection owner;
    private static NativeDeathText latest;

    private BedrockNativeDeathText() {
    }

    public static synchronized void accept(final Connection connection, final NativeDeathText text) {
        owner = connection;
        latest = text;
    }

    /**
     * The native source for a Java reason, or null when the latest payload belongs to another connection or actor
     * lifetime, or to different Java text. A null lifetime accepts any lifetime.
     */
    public static synchronized String source(final Connection connection, final UUID lifetime, final String projected) {
        if (latest == null || owner != connection || lifetime != null && !lifetime.equals(latest.lifetime())
                || !Objects.equals(latest.projected(), projected)) {
            return null;
        }
        return latest.source();
    }

    public static synchronized void clear() {
        owner = null;
        latest = null;
    }

}
