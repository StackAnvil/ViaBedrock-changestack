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
package net.raphimc.viabedrock.protocol.provider;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SkinProviderTest {

    @Test
    void identifiesTheLocalBedrockActorWhenTheJavaLoginUuidDiffers() {
        final UUID bedrock = UUID.randomUUID();
        final UUID javaPlayer = UUID.randomUUID();
        assertTrue(SkinProvider.isLocalPlayer(bedrock, javaPlayer, -21474836474L, -21474836474L));
        assertFalse(SkinProvider.isLocalPlayer(bedrock, javaPlayer, -21474836475L, -21474836474L));
        assertFalse(SkinProvider.isLocalPlayer(bedrock, javaPlayer, null, -21474836474L));
        assertTrue(SkinProvider.isLocalPlayer(bedrock, bedrock, null, null));
        assertFalse(SkinProvider.isLocalPlayer(bedrock, javaPlayer, null, null));
    }

}
