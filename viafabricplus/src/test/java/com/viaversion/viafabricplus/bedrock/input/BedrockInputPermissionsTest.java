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
package com.viaversion.viafabricplus.bedrock.input;

import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viafabricplus.bedrock.injection.mixin.features.input.MixinKeyboardInput;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import net.raphimc.viabedrock.api.model.PlayerInput;
import net.raphimc.viabedrock.api.model.PlayerInputPermissions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static net.raphimc.viabedrock.api.model.PlayerInputPermissions.Control.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BedrockInputPermissionsTest {

    @AfterEach
    void disconnect() {
        BedrockInputPermissions.clear();
    }

    @Test
    void keyboardTickPreservesJavaInputBeforeAndAfterProxyPlay() throws ReflectiveOperationException {
        final class Keyboard extends MixinKeyboardInput {
            void diagonal(final Vec2 vector) {
                this.keyPresses = new Input(true, false, true, false, false, false, true);
                this.moveVector = vector;
            }
        }

        final var keyboard = new Keyboard();
        final var tick = MixinKeyboardInput.class.getDeclaredMethod("applyPermissions", CallbackInfo.class);
        tick.setAccessible(true);
        try (var _ = mockStatic(ViaFabricPlus.class, RETURNS_DEEP_STUBS);
             var minecraft = mockStatic(Minecraft.class)) {
            when(ViaFabricPlus.api().targetVersion()).thenReturn(ProtocolVersion.v1_8);
            minecraft.when(Minecraft::getInstance).thenReturn(mock(Minecraft.class));
            final var diagonal = new Vec2(1F, 1F);
            keyboard.diagonal(diagonal);
            final var keys = keyboard.keyPresses;
            tick.invoke(keyboard, new CallbackInfo("tick", false));
            assertSame(keys, keyboard.keyPresses);
            assertSame(diagonal, keyboard.getMoveVector());

            BedrockInputPermissions.accept(PlayerInputPermissions.NONE);
            tick.invoke(keyboard, new CallbackInfo("tick", false));
            assertEquals(1F, keyboard.getMoveVector().length(), 0.00001F);

            BedrockInputPermissions.clear();
            when(ViaFabricPlus.api().targetVersion()).thenReturn(ProtocolVersion.v1_21_5);
            final var analog = new Vec2(-0.2F, 0.6F);
            keyboard.diagonal(analog);
            tick.invoke(keyboard, new CallbackInfo("tick", false));
            assertSame(analog, keyboard.getMoveVector());
        }
    }

    @Test
    void rawStreamKeepsHeldControlsWhileFilteredPredictionStops() {
        final var held = new Input(true, false, false, true, true, true, false);
        BedrockInputPermissions.accept(new PlayerInputPermissions(MOVEMENT.mask()));
        final var raw = BedrockInputPermissions.sample(held);
        assertEquals(1 | 8 | 16 | 32, raw.flags());
        assertEquals(PlayerInput.NONE,
            BedrockInputPermissions.sample(BedrockInputPermissions.filter(held, false)));
        final var tracker = new RawInputTracker();
        assertTrue(tracker.changed(raw));
        assertFalse(tracker.changed(raw));
        BedrockInputPermissions.accept(PlayerInputPermissions.NONE);
        assertFalse(tracker.changed(raw));
        tracker.clear();
        assertTrue(tracker.changed(raw));
        assertTrue(tracker.changed(PlayerInput.NONE));
    }

    @Test
    void opposingInputsResolveAfterDirectionalPermissionFiltering() {
        final var all = new Input(true, true, true, true, true, true, true);
        assertEquals(0F, BedrockInputPermissions.movement(all).length());
        BedrockInputPermissions.accept(new PlayerInputPermissions(BACKWARD.mask() | RIGHT.mask()));
        final var filtered = BedrockInputPermissions.filter(all, false);
        assertTrue(filtered.jump());
        assertTrue(filtered.shift());
        assertTrue(filtered.sprint());
        final var vector = BedrockInputPermissions.movement(filtered);
        assertEquals(1F, vector.length(), 0.00001F);
        assertEquals(vector.x, vector.y);
        assertTrue(vector.x > 0F);
    }

    @Test
    void theSneakPressThatLeavesTheVehicleDoesNotCrouchUntilPressedAgain() {
        final var sneak = new Input(false, false, false, false, false, true, false);
        assertTrue(BedrockInputPermissions.filter(sneak, true).shift());
        // Still held after the server unlinked the rider.
        assertFalse(BedrockInputPermissions.filter(sneak, false).shift());
        assertFalse(BedrockInputPermissions.filter(Input.EMPTY, false).shift());
        assertTrue(BedrockInputPermissions.filter(sneak, false).shift());
    }

    @Test
    void resetRestoresHeldControlsAndDoesNotLeakIntoNextConnection() {
        final var held = new Input(true, false, true, false, true, true, false);
        BedrockInputPermissions.accept(new PlayerInputPermissions(MOVEMENT.mask() | CAMERA.mask()));
        assertEquals(0F, BedrockInputPermissions.movement(BedrockInputPermissions.filter(held, false)).length());
        assertFalse(BedrockInputPermissions.current().allows(CAMERA));
        BedrockInputPermissions.clear();
        assertEquals(held, BedrockInputPermissions.filter(held, false));
        assertTrue(BedrockInputPermissions.current().allows(CAMERA));
    }

}
