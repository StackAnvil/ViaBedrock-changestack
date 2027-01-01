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

import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.raphimc.viabedrock.api.model.NativeProjectileOwnerMessage;
import net.raphimc.viabedrock.api.model.NativeProjectileOwners;

/** Connection-scoped owner changes for direct and remote ViaBedrock translations. */
public final class BedrockProjectileOwners {

    private static final NativeProjectileOwners<Entity> OWNERS = new NativeProjectileOwners<>(BedrockProjectileOwners::lookup,
            BedrockProjectileOwners::assign);
    private static volatile long generation;

    private BedrockProjectileOwners() {
    }

    public static void accept(final Connection connection, final NativeProjectileOwnerMessage message) {
        final long receivedGeneration = generation;
        Minecraft.getInstance().execute(() -> {
            final var listener = Minecraft.getInstance().getConnection();
            if (generation == receivedGeneration && connection.isConnected()
                    && listener != null && listener.getConnection() == connection) {
                OWNERS.apply(message);
            }
        });
    }

    public static void actorSpawned(final Entity entity) {
        OWNERS.actorSpawned(entity.getId(), entity.getUUID());
    }

    public static void actorRemoved(final Entity entity) {
        OWNERS.actorRemoved(entity.getId(), entity.getUUID(), entity);
    }

    public static void clear() {
        generation++;
        OWNERS.clear();
    }

    private static Entity lookup(final NativeProjectileOwnerMessage.Target reference) {
        final Minecraft client = Minecraft.getInstance();
        final Entity entity = client.level == null ? null : client.level.getEntity(reference.entityId());
        if (entity == null || entity.isRemoved()) {
            return null;
        }
        return reference.localPlayer() ? entity == client.player ? entity : null
                : reference.uuid().equals(entity.getUUID()) ? entity : null;
    }

    private static void assign(final Entity source, final Entity owner) {
        if (source instanceof Projectile projectile) {
            if (projectile instanceof FishingHook hook && projectile.getOwner() instanceof Player previous && previous.fishing == hook) {
                previous.fishing = null;
            }
            projectile.setOwner(owner);
        }
    }

}
