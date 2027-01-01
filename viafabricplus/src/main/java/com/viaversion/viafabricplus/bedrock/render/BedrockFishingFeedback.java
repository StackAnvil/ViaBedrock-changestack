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

import com.viaversion.viafabricplus.bedrock.appearance.BedrockServerParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.world.entity.projectile.FishingHook;
import net.raphimc.viabedrock.api.model.NativeFishingEvent;

/** The translated hook receives the native impulse without Java's unrelated biting timer. */
public final class BedrockFishingFeedback {

    private BedrockFishingFeedback() {
    }

    public static void accept(final Connection connection, final NativeFishingEvent message) {
        final Minecraft client = Minecraft.getInstance();
        client.execute(() -> {
            final var listener = client.getConnection();
            if (!connection.isConnected() || listener == null || listener.getConnection() != connection || client.level == null) {
                return;
            }
            final var entity = client.level.getEntity(message.entityId());
            if (!(entity instanceof FishingHook hook) || hook.isRemoved() || !message.uuid().equals(hook.getUUID())) {
                return;
            }
            if (message.kind() == NativeFishingEvent.Kind.BITE) {
                final var motion = hook.getDeltaMovement();
                hook.setDeltaMovement(motion.x(), NativeFishingEvent.verticalVelocity(motion.y()), motion.z());
            }
            BedrockServerParticles.fishingEvent(hook, message);
        });
    }

}
