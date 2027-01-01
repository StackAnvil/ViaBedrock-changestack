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
package net.raphimc.viabedrock.protocol.model;

import com.viaversion.viaversion.api.minecraft.BlockPosition;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PassengerOfBlockArguments_EmoteType;

import java.util.UUID;

public record PassengerOfBlocks(BlockPosition position, Position3f offset, float rotation, float rotationLimit, PassengerOfBlockArguments_EmoteType emote, long blockType, UUID packUuid) {

    public PassengerOfBlocks(final BlockPosition position, final Position3f offset, final float rotation, final float rotationLimit, final PassengerOfBlockArguments_EmoteType emote) {
        this(position, offset, rotation, rotationLimit, emote, 0L, new UUID(0, 0));
    }

}
