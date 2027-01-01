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
package com.viaversion.viafabricplus.bedrock.render.fog;

import net.pistonmaster.stackanvil.environment.FogSession;

import net.pistonmaster.stackanvil.environment.FogStack;
import net.pistonmaster.stackanvil.environment.FogState;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FogSessionTest {

    @Test
    void javaFogKeepsCommandVisibilityAndReturnsToJavaAfterPop() {
        final var session = new FogSession();
        final long generation = session.begin(false);
        final var air = new FogState.Distance(10, 96, 0x330303, false);
        final var command = new FogState.Layer("minecraft:fog_crimson_forest", Map.of("air", air));
        final var defaults = Map.of("water", new FogState.Distance(0, 15, 0x44AFF5, false));
        final var biomes = Map.of("minecraft:plains", command);
        final var opacity = Map.of("minecraft:plains", .3F);
        session.accept(generation, new FogState(List.of(command), biomes, defaults, opacity));
        assertEquals(96F, FogStack.resolve(session.snapshot(), "air", List.of("plains"), 128F).end());
        assertNull(FogStack.resolve(session.snapshot(), "water", List.of("plains"), 128F));
        assertTrue(session.snapshot().waterOpacity().isEmpty());
        session.accept(generation, new FogState(List.of(), biomes, defaults, opacity));
        assertNull(FogStack.resolve(session.snapshot(), "air", List.of("plains"), 128F));
    }

    @Test
    void oldCallbacksCannotRestoreResourcesAfterReplacementOrDisconnect() {
        final var session = new FogSession();
        final long first = session.begin(true);
        final var old = new FogState(List.of(new FogState.Layer("test:old", Map.of(
                "air", new FogState.Distance(0, 16, 0xFFFFFF, false)))), Map.of(), Map.of());
        assertTrue(session.accept(first, old));
        final long replacement = session.begin(true);
        assertSame(FogState.EMPTY, session.snapshot());
        assertFalse(session.accept(first, old));
        final var current = new FogState(List.of(new FogState.Layer("test:current", Map.of(
                "air", new FogState.Distance(0, 128, 0, false)))), Map.of(), Map.of());
        assertTrue(session.accept(replacement, current));
        assertSame(current, session.snapshot());
        session.clear();
        assertFalse(session.accept(replacement, current));
        assertSame(FogState.EMPTY, session.snapshot());
    }

    @Test
    void emptyUpdatesRemoveEarlierLayersWithinOneConnection() {
        final var session = new FogSession();
        final long generation = session.begin(true);
        final var air = new FogState(List.of(new FogState.Layer("test:air", Map.of(
                "air", new FogState.Distance(0, 16, 0, false)))), Map.of(), Map.of());
        assertTrue(session.accept(generation, air));
        assertSame(air, session.snapshot());
        assertTrue(session.accept(generation, FogState.EMPTY));
        assertEquals(FogState.EMPTY, session.snapshot());
    }

    @Test
    void replacingWorldResourcesRetiresBaseSettingsAndEmptyCommandsRetainTheCurrentBiome() {
        final var session = new FogSession();
        final var oldAir = new FogState.Distance(0, 64, 0x0000FF, false);
        final var currentAir = new FogState.Distance(0, 32, 0xFF0000, false);
        final long first = session.begin(true);
        final var old = new FogState(List.of(), Map.of("the_end", new FogState.Layer("test:old", Map.of("air", oldAir))), Map.of());
        assertTrue(session.accept(first, old));
        assertSame(old, session.snapshot());
        final long second = session.begin(true);
        assertEquals(FogState.EMPTY, session.snapshot());
        assertFalse(session.accept(first, old));
        final var current = new FogState(List.of(), Map.of("the_end", new FogState.Layer("test:new", Map.of("air", currentAir))), Map.of());
        assertTrue(session.accept(second, current));
        assertSame(current, session.snapshot());
        session.clear();
        assertEquals(FogState.EMPTY, session.snapshot());
        assertFalse(session.accept(second, current));
    }

}
