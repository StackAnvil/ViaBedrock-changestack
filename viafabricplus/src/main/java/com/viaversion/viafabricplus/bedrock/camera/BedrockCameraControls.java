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

import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.movement.replay.PhysicalReplayContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.model.CameraMovement;
import net.pistonmaster.stackanvil.camera.CameraPose;
import net.raphimc.viabedrock.api.model.PlayerInputPermissions;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.Control_Scheme;
import net.raphimc.viabedrock.protocol.model.Position2f;

public final class BedrockCameraControls {

    private static final Pointer POINTER = new Pointer();

    private BedrockCameraControls() {
    }

    public static boolean usesPointer() {
        final var view = BedrockCameraAimAssist.view();
        if (view == null || view.controlScheme() == null) {
            return false;
        }
        final var scheme = Control_Scheme.getByValue(view.controlScheme());
        if (scheme != Control_Scheme.camera_relative_strafe && scheme != Control_Scheme.player_relative_strafe) {
            return false;
        }
        final var client = Minecraft.getInstance();
        return client.player != null && !client.player.isPassenger() && client.gui.screen() == null
                && BedrockCameraPosition.detachedView() != null;
    }

    private static void samplePointer() {
        final var client = Minecraft.getInstance();
        final var window = client.getWindow();
        POINTER.update(client.mouseHandler.getScaledXPos(window) / window.getGuiScaledWidth(),
                client.mouseHandler.getScaledYPos(window) / window.getGuiScaledHeight());
    }

    static void selectStrafe() {
        POINTER.steering = BedrockCameraPosition.detachedView() != null;
        if (!POINTER.steering) {
            POINTER.projectedYaw = Float.NaN;
        }
    }

    public static float projectedYaw() {
        return POINTER.projectedYaw;
    }

    static void resetPointer() {
        POINTER.reset();
    }

    public static void drawPointer(final GuiGraphicsExtractor graphics) {
        samplePointer();
        final var window = Minecraft.getInstance().getWindow();
        final int x = Math.min((int) (POINTER.x() * window.getGuiScaledWidth()), window.getGuiScaledWidth() - 1);
        final int y = Math.min((int) (POINTER.y() * window.getGuiScaledHeight()), window.getGuiScaledHeight() - 1);
        graphics.fill(x - 4, y - 1, x + 5, y + 2, 0xFF000000);
        graphics.fill(x - 1, y - 4, x + 2, y + 5, 0xFF000000);
        graphics.fill(x - 3, y, x + 4, y + 1, 0xFFFFFFFF);
        graphics.fill(x, y - 3, x + 1, y + 4, 0xFFFFFFFF);
    }

    public static Vec2 apply(final LocalPlayer player, final Vec2 keys) {
        final var view = BedrockCameraAimAssist.view();
        final boolean pointer = usesPointer();
        if (!pointer) {
            POINTER.suspend();
        }
        if (view == null || view.controlScheme() == null || player.isPassenger()) {
            return keys;
        }
        final var scheme = Control_Scheme.getByValue(view.controlScheme());
        if (scheme == null) {
            return keys;
        }
        final var assisted = BedrockCameraAimAssist.steering(player, view);
        if (assisted != null) {
            PhysicalReplayContext.applyInputRotation(() -> {
                player.setXRot(assisted.pitch());
                player.setYRot(assisted.yaw());
                player.setYHeadRot(assisted.yaw());
            });
        }
        if (scheme == Control_Scheme.locked_player_relative_strafe) {
            return keys;
        }
        final CameraPose pose = BedrockCameraPosition.detachedView();
        final float cameraYaw = pose == null ? player.getYRot() : 180F - pose.orientation().angles().y() / CameraPose.DEGREES;
        final var input = new Position2f(keys.x, keys.y);
        // Detached steering turns the actor. The camera lock still blocks manual camera rotation.
        if (assisted == null && (pose != null || BedrockInputPermissions.current().allows(PlayerInputPermissions.Control.CAMERA))) {
            final float yaw;
            if (pointer) {
                samplePointer();
                final var window = Minecraft.getInstance().getWindow();
                final double x = (2 * POINTER.x() - 1) * window.getGuiScaledWidth() / window.getGuiScaledHeight();
                yaw = POINTER.steering ? pointerYaw(pose, player.getEyePosition(), x, 1 - 2 * POINTER.y()) : Float.NaN;
            } else {
                yaw = CameraMovement.yaw(view.controlScheme(), input, player.getYRot(), cameraYaw);
            }
            if (Float.isFinite(yaw) && (pointer || yaw != player.getYRot())) {
                PhysicalReplayContext.applyInputRotation(() -> {
                    if (pointer) {
                        POINTER.projectedYaw = yaw;
                        player.setXRot(0);
                    }
                    player.setYRot(yaw);
                    player.setYHeadRot(yaw);
                });
            }
        }
        final var movement = CameraMovement.movement(view.controlScheme(), input, player.getYRot(), cameraYaw);
        return new Vec2(movement.x(), movement.y());
    }

    // Unproject the pointer onto the horizontal plane through the player's eye before movement.
    static float pointerYaw(final CameraPose pose, final Vec3 eye, final double x, final double y) {
        final var angles = pose.orientation().angles();
        final float pitch = -angles.x() / CameraPose.DEGREES;
        final float yaw = 180F - angles.y() / CameraPose.DEGREES;
        final double scale = Math.tan(Math.toRadians(pose.fov()) / 2);
        final var ray = Vec3.directionFromRotation(pitch, yaw)
                .add(Vec3.directionFromRotation(0, yaw + 90).scale(x * scale))
                .add(Vec3.directionFromRotation(pitch - 90, yaw).scale(y * scale));
        final var origin = pose.position();
        final double height = eye.y - origin.y();
        final double epsilon = Math.ulp(1F);
        final double distance;
        if (Math.abs(ray.y) < epsilon * ray.length()) {
            if (Math.abs(height) >= epsilon) {
                return Float.NaN;
            }
            distance = 0;
        } else {
            distance = height / ray.y;
            // A miss must also leave pitch untouched.
            if (distance < 0 || !Double.isFinite(distance)) {
                return Float.NaN;
            }
        }
        final double dx = origin.x() + distance * ray.x - eye.x;
        final double dz = origin.z() + distance * ray.z - eye.z;
        // Bedrock passes a zero direction to atan2 below its normalization threshold.
        if (dx * dx + dz * dz < 1E-8) {
            return 0F;
        }
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    // A grabbed mouse reports unbounded coordinates. Discard excess motion at each edge.
    static final class Pointer {
        private double x = .5;
        private double y = .5;
        private double previousX;
        private double previousY;
        private boolean active;
        // Older proxies send the scheme without a separate selection event.
        private boolean steering = true;
        private volatile float projectedYaw = Float.NaN;

        void reset() {
            this.steering = true;
            this.x = .5;
            this.y = .5;
            this.suspend();
        }

        // Rebase the grabbed mouse on return without moving the visible pointer.
        void suspend() {
            this.active = false;
            this.projectedYaw = Float.NaN;
        }

        void update(final double mouseX, final double mouseY) {
            if (this.active) {
                this.x = Math.clamp(this.x + (mouseX - this.previousX), 0D, 1D);
                this.y = Math.clamp(this.y + (mouseY - this.previousY), 0D, 1D);
            }
            this.previousX = mouseX;
            this.previousY = mouseY;
            this.active = true;
        }

        double x() {
            return this.x;
        }

        double y() {
            return this.y;
        }
    }

}
