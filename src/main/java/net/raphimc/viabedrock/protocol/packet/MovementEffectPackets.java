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
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.api.model.MovementEffect;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.MovementEffectType;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.PlayerPredictionStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

public final class MovementEffectPackets {

    public static void register(final BedrockProtocol protocol) {
        protocol.registerClientbound(ClientboundBedrockPackets.MOVEMENT_EFFECT, null, wrapper -> {
            final long runtimeId = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
            final int type = wrapper.read(BedrockTypes.VAR_INT);
            final int duration = wrapper.read(BedrockTypes.VAR_INT);
            final long tick = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
            if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                throw new IllegalArgumentException("Unexpected movement effect fields");
            }
            if (MovementEffectType.getByValue(type) == null) {
                wrapper.cancel();
                return;
            }
            final Entity entity = wrapper.user().get(EntityTracker.class).getEntityByRid(runtimeId);
            if (entity == null) {
                wrapper.cancel();
                return;
            }
            final PlayerPredictionStorage predictions = wrapper.user().get(PlayerPredictionStorage.class);
            final long frame = predictions.clientFrame(tick);
            final boolean localPlayer = entity == wrapper.user().get(EntityTracker.class).getClientPlayer();
            // The native handler preserves -1 (indefinite) and clears the effect for lower values.
            final MovementEffect effect = new MovementEffect(entity.javaId(), type, duration < -1 ? 0 : duration, tick, frame,
                    localPlayer ? predictions.inputTick() : 0, localPlayer ? predictions.inputFrame() : -1, predictions.oldestInputTick());
            entity.setMovementEffect(effect);
            if (wrapper.user().get(ChannelStorage.class).hasChannel(MovementEffect.CHANNEL)) {
                wrapper.setPacketType(ClientboundPackets26_4.CUSTOM_PAYLOAD);
                wrapper.write(Types.STRING, MovementEffect.CHANNEL);
                wrapper.write(MovementEffect.TYPE, effect);
            } else {
                wrapper.cancel();
            }
        });
    }

    private MovementEffectPackets() {
    }

}
