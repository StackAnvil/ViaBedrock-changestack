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
package com.viaversion.viafabricplus.bedrock.render;

/** Scopes immutable sampled tint to the prepared draw that binds a shared shader program. */
public final class BedrockShaderTint {

    private static final ThreadLocal<BedrockActorTint> CURRENT = new ThreadLocal<>();

    private BedrockShaderTint() {
    }

    public static BedrockActorTint current() {
        return CURRENT.get();
    }

    public static void bind(final BedrockActorTint tint, final Runnable draw) {
        final BedrockActorTint previous = CURRENT.get();
        if (tint == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(tint);
        }
        try {
            draw.run();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

}
