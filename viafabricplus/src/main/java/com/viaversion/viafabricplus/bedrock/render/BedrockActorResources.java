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

import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockEntityResources;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockEquipmentResources;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Util;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;

/** Accepted native actor assets use the same resource-manager lifetime on direct and proxy connections. */
public final class BedrockActorResources {

    private static CompletableFuture<ResourcePackStorage> preparing;

    private BedrockActorResources() {
    }

    /**
     * Called on the Minecraft thread when resources reload. Starts reading the accepted assets on a worker. The first
     * actor packet after a join otherwise decoded the archive and parsed its definitions on the render thread, inside
     * the longest frame of the join.
     */
    public static void prepare(final ResourceManager resources) {
        clear();
        preparing = load(resources);
    }

    private static CompletableFuture<ResourcePackStorage> load(final ResourceManager resources) {
        final var generation = BedrockAcceptedResources.current();
        return CompletableFuture.supplyAsync(() -> {
            final ResourcePackStorage accepted = read(generation, resources);
            if (accepted != null) {
                try {
                    BedrockActorAnimation.prepareServerEntities(accepted);
                } catch (IOException | RuntimeException invalid) {
                    ViaFabricPlusBedrock.impl().logger().warn("Could not prepare server entity animations", invalid);
                }
            }
            return accepted;
        }, Util.backgroundExecutor());
    }

    /** Render with the Java fallback until the current generation finishes preparing. */
    public static ResourcePackStorage get() {
        if (preparing == null) {
            preparing = load(Minecraft.getInstance().getResourceManager());
        }
        return preparing.getNow(null);
    }

    private static ResourcePackStorage read(final BedrockAcceptedResources generation, final ResourceManager resources) {
        try {
            final var archive = generation.resolve(resources);
            if (archive.isPresent()) {
                return ResourcePackStorage.nativeActors(archive.get().layers(), archive.get().version());
            }
        } catch (IOException | RuntimeException invalid) {
            ViaFabricPlusBedrock.impl().logger().warn("Could not read accepted native actor resources", invalid);
        }
        return null;
    }

    public static void clear() {
        BedrockActorOcclusion.clear();
        BedrockEquipmentResources.clear();
        BedrockEntityResources.clear();
        BedrockShaderEmission.clear();
        BedrockAcceptedResources.clear();
        preparing = null;
    }

}
