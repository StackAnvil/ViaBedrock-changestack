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

import net.raphimc.viabedrock.api.model.NativeActorPickingMessage;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/** Lifetime-scoped owner and proxy identities, without retaining client entities. */
public final class BedrockActorPickingState {

    private final Map<UUID, NativeActorPickingMessage.Snapshot> owners = new HashMap<>();
    private final Map<UUID, UUID> proxies = new HashMap<>();
    private volatile long generation;

    public long generation() {
        return this.generation;
    }

    public boolean accept(final long receivedGeneration, final NativeActorPickingMessage message,
                          final Function<UUID, UUID> lifetimes, final UUID localPlayer) {
        return receivedGeneration == this.generation && this.apply(message, lifetimes, localPlayer);
    }

    public boolean apply(final NativeActorPickingMessage message, final Function<UUID, UUID> lifetimes, final UUID localPlayer) {
        if (message instanceof NativeActorPickingMessage.Remove remove) {
            final var prior = this.owners.get(remove.owner());
            if (prior == null || !prior.lifetime().equals(remove.lifetime())) {
                return false;
            }
            this.remove(remove.owner());
            return true;
        }
        final var snapshot = (NativeActorPickingMessage.Snapshot) message;
        if (snapshot.owner().equals(localPlayer) || !snapshot.lifetime().equals(lifetimes.apply(snapshot.owner()))
                || this.proxies.containsKey(snapshot.owner())) {
            return false;
        }
        for (var part : snapshot.parts()) {
            final UUID previousOwner = this.proxies.get(part.proxy());
            if (part.proxy().equals(localPlayer) || this.owners.containsKey(part.proxy())
                    || previousOwner != null && !previousOwner.equals(snapshot.owner())) {
                return false;
            }
        }
        this.remove(snapshot.owner());
        if (!snapshot.parts().isEmpty()) {
            this.owners.put(snapshot.owner(), snapshot);
            snapshot.parts().forEach(part -> this.proxies.put(part.proxy(), snapshot.owner()));
        }
        return true;
    }

    private void remove(final UUID owner) {
        final var removed = this.owners.remove(owner);
        if (removed != null) {
            removed.parts().forEach(part -> this.proxies.remove(part.proxy()));
        }
    }

    public NativeActorPickingMessage.Snapshot owner(final UUID uuid, final Function<UUID, UUID> lifetimes) {
        final var snapshot = this.owners.get(uuid);
        if (snapshot != null && !snapshot.lifetime().equals(lifetimes.apply(uuid))) {
            return null;
        }
        return snapshot;
    }

    public NativeActorPickingMessage.Snapshot proxyOwner(final UUID proxy, final Function<UUID, UUID> lifetimes) {
        final UUID owner = this.proxies.get(proxy);
        return owner == null ? null : this.owner(owner, lifetimes);
    }

    public NativeActorPickingMessage.Part part(final UUID proxy, final Function<UUID, UUID> lifetimes) {
        final var owner = this.proxyOwner(proxy, lifetimes);
        return owner == null ? null : part(owner, proxy);
    }

    /** The part of {@code owner} that {@code proxy} stands for, or null. */
    public static NativeActorPickingMessage.Part part(final NativeActorPickingMessage.Snapshot owner, final UUID proxy) {
        for (final var part : owner.parts()) {
            if (part.proxy().equals(proxy)) {
                return part;
            }
        }
        return null;
    }

    public boolean eligible(final UUID candidate, final Function<UUID, UUID> lifetimes, final UUID camera,
                            final Predicate<UUID> vanillaEligibility) {
        final var proxyOwner = this.proxyOwner(candidate, lifetimes);
        if (proxyOwner != null) {
            return !proxyOwner.owner().equals(camera) && vanillaEligibility.test(proxyOwner.owner());
        }
        return !this.proxies.containsKey(candidate) && this.owner(candidate, lifetimes) == null && vanillaEligibility.test(candidate);
    }

    public void clear() {
        this.generation++;
        this.owners.clear();
        this.proxies.clear();
    }

}
