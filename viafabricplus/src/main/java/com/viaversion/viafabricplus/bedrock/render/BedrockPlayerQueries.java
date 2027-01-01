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

import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorAnimation;

/** Player queries whose arguments differ from the generic target rotation queries. */
final class BedrockPlayerQueries {

    private BedrockPlayerQueries() {
    }

    static BedrockActorAnimation.Query headPitch(final float pitch) {
        return arguments -> {
            if (arguments.size() != 1 || !(arguments.getFirst() instanceof Number index)) {
                return 0F;
            }
            final float value = index.floatValue();
            // Native truncates the index. Players have only head zero; extra heads belong to the wither.
            return Float.isFinite(value) && (int) value == 0 ? pitch : 0F;
        };
    }

}
