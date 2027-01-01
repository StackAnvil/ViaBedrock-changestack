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
package com.viaversion.viafabricplus.bedrock.camera;

import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import java.util.Collections;
import java.util.List;
import net.pistonmaster.stackanvil.camera.CameraShakeState;
import net.pistonmaster.stackanvil.camera.CameraShakeState.Command;
import net.pistonmaster.stackanvil.camera.CameraShakeState.Event;
import net.pistonmaster.stackanvil.camera.CameraShakeState.Snapshot;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

final class BedrockCameraShakeTest {

    private static final Event EVENT = new Event(0, 1, 60);
    private static final Snapshot ACTIVE = new Snapshot(1, 0, 1, 0, List.of(EVENT));

    @AfterEach
    void clear() {
        BedrockCameraShake.clear();
    }

    @Test
    void missedUpdateWhileDisabledDoesNotLeaveMotionAfterStop() {
        try (var entry = mockStatic(ViaFabricPlusBedrock.class)) {
            final var addon = mock(ViaFabricPlusBedrock.class, RETURNS_DEEP_STUBS);
            entry.when(ViaFabricPlusBedrock::impl).thenReturn(addon);
            when(addon.settings().allowCameraShake().isActive()).thenReturn(true, false, true);
            BedrockCameraShake.accept(new CameraShakeState(1, 0, ACTIVE, null));
            assertEquals(1, BedrockCameraShake.advance().snapshot().positional());
            BedrockCameraShake.accept(new CameraShakeState(3, 0, Snapshot.EMPTY, new Command(true, 0, 0, 0)));
            BedrockCameraShake.accept(new CameraShakeState(2, 0, ACTIVE, null));
            assertTrue(BedrockCameraShake.advance().snapshot().events().isEmpty());
        }
    }

    @Test
    void delayedClientResumesFromSnapshotWhenExpiredEventsStillFillLocalQueue() {
        try (var entry = mockStatic(ViaFabricPlusBedrock.class)) {
            final var addon = mock(ViaFabricPlusBedrock.class, RETURNS_DEEP_STUBS);
            entry.when(ViaFabricPlusBedrock::impl).thenReturn(addon);
            when(addon.settings().allowCameraShake().isActive()).thenReturn(true);
            final var full = new Snapshot(2, 0, 1, 0, Collections.nCopies(CameraShakeState.MAX_EVENTS, EVENT));
            BedrockCameraShake.accept(new CameraShakeState(1, 0, full, null));
            BedrockCameraShake.accept(new CameraShakeState(2, 0, ACTIVE, new Command(false, 0, 1, 60)));
            assertEquals(1, BedrockCameraShake.advance().snapshot().events().size());
        }
    }

}
