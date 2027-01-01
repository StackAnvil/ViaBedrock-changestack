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
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalReplayContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import net.raphimc.viabedrock.api.BedrockProtocolVersion;
import net.raphimc.viabedrock.api.model.PlayerInput;
import net.raphimc.viabedrock.api.model.PlayerInputPermissions;

/** Connection-scoped permissions also work when ViaBedrock runs remotely in ViaProxy. */
public final class BedrockInputPermissions {

    private static PlayerInputPermissions permissions = PlayerInputPermissions.NONE;
    private static boolean active;
    private static boolean dismountSneak;
    private static final RawInputTracker RAW_INPUT = new RawInputTracker();

    private BedrockInputPermissions() {
    }

    public static PlayerInputPermissions current() {
        return PhysicalReplayContext.permissions(permissions);
    }

    public static boolean active() {
        return active;
    }

    /** Direct sessions are known before the first snapshot; ViaProxy advertises them through the core channel. */
    public static boolean isBedrockConnection() {
        return active || BedrockProtocolVersion.BEDROCK_LATEST.equals(ViaFabricPlus.api().targetVersion());
    }

    public static void accept(final PlayerInputPermissions value) {
        RAW_INPUT.clear();
        permissions = value;
        active = true;
    }

    public static void clear() {
        permissions = PlayerInputPermissions.NONE;
        active = false;
        dismountSneak = false;
        RAW_INPUT.clear();
    }

    public static PlayerInput sample(final Input input) {
        return new PlayerInput((input.forward() ? 1 : 0) | (input.backward() ? 2 : 0) | (input.left() ? 4 : 0)
            | (input.right() ? 8 : 0) | (input.jump() ? 16 : 0) | (input.shift() ? 32 : 0) | (input.sprint() ? 64 : 0));
    }

    public static void capture(final Input input) {
        if (!active || Minecraft.getInstance().getConnection() == null || !ClientPlayNetworking.canSend(RawInputPayload.TYPE)) {
            RAW_INPUT.clear();
            return;
        }
        final PlayerInput sample = sample(input);
        if (RAW_INPUT.changed(sample)) {
            ClientPlayNetworking.send(new RawInputPayload(sample));
        }
    }

    /**
     * Native 1.26.60.5 consumes the sneak press that leaves a vehicle: the player stands at the exit and does not crouch
     * until the key is pressed again. Java would crouch while the key stays held after the server unlinks the rider.
     */
    public static Input filter(final Input input, final boolean passenger) {
        int filtered = current().filterInput(sample(input).flags(), passenger);
        if (passenger && (filtered & 32) != 0) {
            dismountSneak = true;
        } else if (!input.shift()) {
            dismountSneak = false;
        }
        if (dismountSneak && !passenger) {
            filtered &= ~32;
        }
        return new Input((filtered & 1) != 0, (filtered & 2) != 0, (filtered & 4) != 0,
            (filtered & 8) != 0, (filtered & 16) != 0, (filtered & 32) != 0, (filtered & 64) != 0);
    }

    public static Vec2 movement(final Input input) {
        return new Vec2(impulse(input.left(), input.right()), impulse(input.forward(), input.backward())).normalized();
    }

    private static float impulse(final boolean positive, final boolean negative) {
        return positive == negative ? 0F : positive ? 1F : -1F;
    }

}
