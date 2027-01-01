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

import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockEntityResources;
import com.viaversion.viafabricplus.bedrock.render.compat.entityculling.BedrockEntityCulling;
import java.util.Collection;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/** Occlusion acceleration cannot discard materials that intentionally draw behind opaque geometry. */
public final class BedrockActorOcclusion {

    private static volatile Set<Entity> visible = Set.of();

    private BedrockActorOcclusion() {
    }

    public static void register() {
        if (!FabricLoader.getInstance().isModLoaded("entityculling")) {
            return;
        }
        ClientLifecycleEvents.CLIENT_STARTED.register(_ ->
                BedrockEntityCulling.register());
        ClientTickEvents.END_CLIENT_TICK.register(BedrockActorOcclusion::tick);
    }

    /** The culling worker reads only an immutable snapshot, never resource managers or actor graphs. */
    public static boolean ignoresOcclusion(final Entity entity) {
        return visible.contains(entity);
    }

    private static void tick(final Minecraft client) {
        final Set<Entity> next = new HashSet<>();
        if (client.level != null) {
            final var accepted = BedrockActorResources.get();
            if (accepted != null) {
                for (final var entity : client.level.entitiesForRendering()) {
                    final var snapshot = BedrockActorState.state(entity.getUUID());
                    if (snapshot == null || !entity.isAlive()) {
                        continue;
                    }
                    final var resources = BedrockEntityResources.get(accepted, snapshot.identifier());
                    if (resources != null && resources.ignoresOcclusion()) {
                        next.add(entity);
                    }
                }
            }
        }
        visible = Set.copyOf(next);
        // A definition can finish loading after the worker has already marked its entity as culled.
        next.forEach(BedrockEntityCulling::show);
    }

    /** Inspect all declared alternatives without advancing animation or emitting effects. */
    public static boolean ignoresOcclusion(final Collection<String> names, final BedrockActorMaterialDefinitions definitions) {
        return names.stream().map(definitions::material).flatMap(Optional::stream)
                .anyMatch(material -> ignoresOcclusion(material.depth()));
    }

    static boolean ignoresOcclusion(final BedrockActorDepth depth) {
        final var comparison = depth.comparison();
        return comparison == null || comparison == CompareOp.ALWAYS_PASS || comparison == CompareOp.NOT_EQUAL
                || comparison == CompareOp.LESS_THAN || comparison == CompareOp.LESS_THAN_OR_EQUAL;
    }

    public static void clear() {
        visible = Set.of();
    }

}
