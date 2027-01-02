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

import com.viaversion.viafabricplus.bedrock.camera.BedrockCameraAimAssist;
import com.viaversion.viafabricplus.bedrock.camera.BedrockCameraControls;
import com.viaversion.viafabricplus.bedrock.camera.BedrockCameraPosition;
import com.viaversion.viaversion.api.connection.UserConnection;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.pistonmaster.stackanvil.camera.CameraPose;
import net.raphimc.viabedrock.protocol.model.Position2f;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.provider.CameraRotationProvider;

/**
 * Reports the player rotation that the last frame rendered, as the native client sends it for interaction.
 *
 * <p>The native camera blends the rotation sent with the previous tick and the current rotation by the frame's
 * partial tick. After a mouse turn, the next input packet therefore carries a rotation that is only part of the way
 * there. Java's camera shows the new rotation at once, and {@code Entity.turn} moves the previous-tick rotation
 * along with the current one, so the tick rotation is recorded here instead.</p>
 */
public final class BedrockRenderedRotation extends CameraRotationProvider {

    private static volatile Perspective perspective;
    private static LocalPlayer tickPlayer;
    private static float tickPitch;
    private static float tickYaw;
    private static volatile Position2f lastFrame;

    /** Records the rotation that this client tick sends, on the render thread. */
    public static void tick(final Minecraft minecraft) {
        final CameraType camera = minecraft.options.getCameraType();
        perspective = camera.isFirstPerson() ? Perspective.FIRST_PERSON
                : camera == CameraType.THIRD_PERSON_FRONT ? Perspective.THIRD_PERSON_FRONT : Perspective.THIRD_PERSON_BACK;
        tickPlayer = minecraft.player;
        if (tickPlayer != null) {
            tickPitch = tickPlayer.getXRot();
            tickYaw = tickPlayer.getYRot();
        } else {
            lastFrame = null;
        }
    }

    /** Records the blended rotation for a rendered frame, on the render thread. */
    public static void frame(final float partialTick) {
        final LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || player != tickPlayer) {
            lastFrame = null;
            return;
        }
        lastFrame = new Position2f(
                Mth.lerp(partialTick, tickPitch, player.getXRot()),
                Mth.lerp(partialTick, tickYaw, player.getYRot()));
    }

    @Override
    public Perspective localPerspective() {
        return perspective;
    }

    @Override
    public float pointerYaw(final UserConnection user) {
        return BedrockCameraControls.projectedYaw();
    }

    @Override
    public Position2f cameraRotation(final UserConnection user, final Position3f rotation) {
        final CameraPose pose = BedrockCameraPosition.detachedView();
        if (pose == null) {
            return super.cameraRotation(user, rotation);
        }
        final var angles = pose.orientation().angles();
        return new Position2f(-angles.x() / CameraPose.DEGREES, 180F - angles.y() / CameraPose.DEGREES);
    }

    @Override
    public Position3f assistedTarget(final UserConnection user) {
        return BedrockCameraAimAssist.assistedTarget(user);
    }

    @Override
    public Position2f renderedRotation(final UserConnection user, final Position3f rotation) {
        final Position2f frame = lastFrame;
        return frame != null ? frame : super.renderedRotation(user, rotation);
    }

}
