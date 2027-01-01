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

import com.viaversion.viafabricplus.bedrock.MinecraftFixture;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.player.PlayerModelType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BedrockPlayerSkinsPruningTest {

    private static final UUID DEPARTED = UUID.randomUUID();
    private static final UUID LISTED = UUID.randomUUID();
    private static final UUID PREVIEW = UUID.randomUUID();

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @AfterEach
    void forgetAppearances() throws Exception {
        appearances().clear();
        previews().clear();
    }

    @Test
    void repeatedDefaultSkinsKeepSeparatePlayersAndLeaveTheSharedTextureLoaded() throws Exception {
        final Minecraft client = mock(Minecraft.class);
        final TextureManager textures = mock(TextureManager.class);
        when(client.getTextureManager()).thenReturn(textures);
        final var first = UUID.fromString("a683d39f-622c-4c13-9661-867ab7009270");
        final var second = UUID.fromString("9b5850bd-52ba-4b68-9314-ce3590ac8ec2");
        final var shared = Identifier.withDefaultNamespace("textures/entity/player/wide/kai.png");
        try (var _ = MinecraftFixture.use(client)) {
            BedrockPlayerSkins.installDefault(first);
            BedrockPlayerSkins.installDefault(second);
            final var skin = BedrockPlayerSkins.skin(first, null);
            final var other = BedrockPlayerSkins.skin(second, null);
            assertEquals(shared, skin.body().texturePath());
            assertEquals(shared, other.body().texturePath());
            assertEquals(PlayerModelType.WIDE, skin.model());
            final var slim = UUID.fromString("6ae6906a-98be-4e85-9509-7dbbf84c25d3");
            BedrockPlayerSkins.installDefault(slim);
            final var noor = BedrockPlayerSkins.skin(slim, null);
            assertEquals(Identifier.withDefaultNamespace("textures/entity/player/slim/noor.png"), noor.body().texturePath());
            assertEquals(PlayerModelType.SLIM, noor.model());
            assertNotEquals(skin.body().id(), other.body().id());
            BedrockPlayerSkins.installDefault(first);
            assertSame(skin, BedrockPlayerSkins.skin(first, null));
            BedrockPlayerSkins.clear();
            verify(textures, never()).release(shared);
        }
    }

    @Test
    void releasesTheDepartedPlayerOnlyAfterItsAbsenceLastsThirtySecondsAndKeepsListedPlayersAndPreviews() throws Exception {
        final Minecraft client = mock(Minecraft.class);
        final TextureManager textures = mock(TextureManager.class);
        when(client.getTextureManager()).thenReturn(textures);
        final ClientPacketListener connection = mock(ClientPacketListener.class);
        when(connection.getPlayerInfo(LISTED)).thenReturn(mock(PlayerInfo.class));
        when(client.getConnection()).thenReturn(connection);
        for (final UUID id : new UUID[]{DEPARTED, LISTED, PREVIEW}) {
            appearances().put(id, appearance());
        }
        previews().add(PREVIEW);
        try (var _ = MinecraftFixture.use(client)) {
            tick(client, 600);
            // A skin can arrive before its list entry or entity, so a short absence keeps it.
            assertTrue(appearances().containsKey(DEPARTED));
            tick(client, 20);
            assertFalse(appearances().containsKey(DEPARTED));
            assertTrue(appearances().containsKey(LISTED));
            assertTrue(appearances().containsKey(PREVIEW));
        }
    }

    private static void tick(final Minecraft client, final int ticks) throws Exception {
        final Method prune = BedrockPlayerSkins.class.getDeclaredMethod("prune", Minecraft.class);
        prune.setAccessible(true);
        for (int tick = 0; tick < ticks; tick++) {
            prune.invoke(null, client);
        }
    }

    private static Object appearance() throws Exception {
        final Class<?> type = Class.forName(BedrockPlayerSkins.class.getName() + "$Appearance");
        final Object appearance = mock(type);
        final Identifier texture = Identifier.fromNamespaceAndPath("test", "skin");
        for (final String name : new String[]{"bodyId", "headId"}) {
            set(type, appearance, name, texture);
        }
        set(type, appearance, "absentSince", -1);
        // Releasing walks the appearance's texture and model collections, which the skipped constructor creates.
        for (final Field field : type.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            field.setAccessible(true);
            if (field.get(appearance) != null) {
                continue;
            }
            if (List.class.isAssignableFrom(field.getType())) {
                field.set(appearance, new ArrayList<>());
            } else if (Map.class.isAssignableFrom(field.getType())) {
                field.set(appearance, new HashMap<>());
            } else if (Set.class.isAssignableFrom(field.getType())) {
                field.set(appearance, new HashSet<>());
            }
        }
        return appearance;
    }

    private static void set(final Class<?> type, final Object target, final String name, final Object value) throws Exception {
        final Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, Object> appearances() throws Exception {
        final Field field = BedrockPlayerSkins.class.getDeclaredField("APPEARANCES");
        field.setAccessible(true);
        return (Map<UUID, Object>) field.get(null);
    }

    @SuppressWarnings("unchecked")
    private static Set<UUID> previews() throws Exception {
        final Field field = BedrockPlayerSkins.class.getDeclaredField("PREVIEWS");
        field.setAccessible(true);
        return (Set<UUID>) field.get(null);
    }

}
