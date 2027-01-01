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
import com.viaversion.viafabricplus.bedrock.render.light.BedrockRenderingMetadata;
import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;

/** Publishes native name geometry without reading mutable network state while drawing. */
public final class BedrockNameTagAnchors implements StorableObject {

    private final Map<Integer, Snapshot> actors = new ConcurrentHashMap<>();

    private BedrockNameTagAnchors() {
    }

    public static void update(final UserConnection connection, final Entity actor) {
        BedrockNameTagAnchors store = connection.get(BedrockNameTagAnchors.class);
        if (store == null) {
            store = new BedrockNameTagAnchors();
            connection.put(store);
        }
        final EntityData distance = actor.entityData().get(ActorDataIds.NAMEPLATE_RENDER_DISTANCE_MAX);
        final EntityData alwaysShow = actor.entityData().get(ActorDataIds.NAMETAG_ALWAYS_SHOW);
        store.actors.put(actor.javaId(), new Snapshot(actor.javaUuid(), actor.boundingBoxDimensions().height(),
                distance != null && distance.value() instanceof Float value ? Optional.of(value) : Optional.empty(),
                alwaysShow != null && alwaysShow.value() instanceof Number value && value.intValue() == 0,
                actor.entityFlags().contains(ActorFlags.NAMEPLATE_DEPTH_TESTED)));
    }

    public static void remove(final UserConnection connection, final Entity actor) {
        final BedrockNameTagAnchors store = connection.get(BedrockNameTagAnchors.class);
        if (store != null) {
            store.actors.computeIfPresent(actor.javaId(),
                (_, snapshot) -> snapshot.uuid().equals(actor.javaUuid()) ? null : snapshot);
        }
    }

    public static Snapshot get(final UserConnection connection, final int id, final UUID uuid) {
        if (connection == null) {
            return null;
        }
        final BedrockNameTagAnchors store = connection.get(BedrockNameTagAnchors.class);
        final Snapshot snapshot = store == null ? null : store.actors.get(id);
        return snapshot != null && snapshot.uuid().equals(uuid) ? snapshot : null;
    }

    public static boolean enabled(final boolean directBedrock) {
        return directBedrock || BedrockRenderingMetadata.active();
    }

    /** Whether name tags use the native anchor, scale, colors and light. Server name lines keep their layout either way. */
    public static boolean styled(final boolean directBedrock) {
        return enabled(directBedrock) && ViaFabricPlusBedrock.impl().settings().nativeNameTags().isActive();
    }

    public static Vec3 proxyAttachment(final boolean nativeContext, final boolean interaction, final boolean markerArmorStand,
                                       final float height, final Vec3 fallback) {
        if (!nativeContext) {
            return fallback;
        }
        // Explicit zero native armor-stand dimensions become Java's marker flag.
        // Native collision dimensions still clamp to .005 rather than Java's zero.
        if (markerArmorStand) {
            return new Vec3(0, 0.005 + 0.2, 0);
        }
        // A proxy cannot expose native snapshots. Interaction dimensions are translated
        // into Java metadata, but Java's default height of one is ambiguous when only
        // width was supplied. Keep that case and unknown entity types unchanged.
        if (!interaction || !Float.isFinite(height) || height < 0.005F || height == 1F) {
            return fallback;
        }
        return new Vec3(0, height + 0.2, 0);
    }

    public static int light(final boolean depthTested, final int worldLight) {
        return depthTested ? worldLight : LightCoordsUtil.FULL_BRIGHT;
    }

    /**
     * Applies the native name-tag rules that Java metadata cannot carry. In 1.26.60.5 the name-tag producer
     * (0x145397810) shows a remote actor's tag when its NameableComponent always-show byte is set or the local
     * player looks at it (0x143d28730). The description builder (0x1459500e0) then drops a tag farther from the
     * camera than actor data 140, and draws sneaking actors (flag 1) and actors with flag 129 depth tested only.
     * Java already hides a named mob unless it is looked at or its name is always visible, so only players need
     * the looked-at rule here. It applies when the server sends data 81 as zero, and the distance rule when it
     * sends data 140. A native named pig without either shows its tag only while picked: in creative to 6 blocks
     * and not at 6.5, and in survival not at 4.5, so the pick reach ends it before any distance default would.
     * The player defaults of both remain unestablished. Java's 64 block limit applies first.
     */
    public static boolean hidesName(final Snapshot snapshot, final boolean player, final boolean lookedAt, final double distanceSq) {
        final boolean far = snapshot.renderDistance().map(limit -> distanceSq > (double) limit * limit).orElse(false);
        return far || player && snapshot.hiddenUnlessLookedAt() && !lookedAt;
    }

    /**
     * The actor the crosshair looks at. Native picking aims at an interaction proxy for each picking box, so a picked
     * proxy stands for its owner, both for Java's named-mob rule and for the native player rule above.
     */
    public static <T> T lookedAt(final T picked, final UnaryOperator<T> owner) {
        if (picked == null) {
            return null;
        }
        final T actor = owner.apply(picked);
        return actor == null ? picked : actor;
    }

    public record Snapshot(UUID uuid, Optional<Float> height, Optional<Float> renderDistance, boolean hiddenUnlessLookedAt,
                           boolean depthTested) {
        public Vec3 attachment(final Vec3 fallback) {
            // Java adds .5 blocks when drawing; native anchors .7 blocks above the collision box.
            if (this.height.isPresent()) {
                return new Vec3(0, this.height.get() + 0.2, 0);
            }
            return fallback;
        }
    }

}
