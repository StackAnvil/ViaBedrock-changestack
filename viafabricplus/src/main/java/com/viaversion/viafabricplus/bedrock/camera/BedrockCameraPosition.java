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

import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import net.minecraft.client.CameraType;
import net.minecraft.client.player.LocalPlayer;
import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockPlayerPosture;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import com.viaversion.viafabricplus.bedrock.movement.BedrockPlayerPosture;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorState;
import net.raphimc.viabedrock.api.model.CameraTrackingState;
import net.raphimc.viabedrock.api.model.CameraSplineState;
import net.raphimc.viabedrock.api.model.CameraFollowState;
import net.raphimc.viabedrock.api.model.CameraFollowRuntime;
import net.raphimc.viabedrock.api.model.CameraTrackingRuntime;
import net.pistonmaster.stackanvil.camera.CameraTargetTracker;
import net.raphimc.viabedrock.api.model.NativeActorBoundsMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Pose;
import net.raphimc.viabedrock.api.model.CameraAudioListener;
import net.pistonmaster.stackanvil.camera.CameraPose;
import net.pistonmaster.stackanvil.camera.CameraPoseTimeline;
import net.raphimc.viabedrock.api.model.CameraPositionState;
import net.raphimc.viabedrock.api.model.CameraPositionState.Mode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;

/** Supplies rendered frame inputs to core's command and blend rules. */
public final class BedrockCameraPosition {

    private static final CameraFollowRuntime FOLLOW = new CameraFollowRuntime();
    private static final CameraTrackingRuntime TRACKING = new CameraTrackingRuntime();
    private static final CameraPoseTimeline TIMELINE = new CameraPoseTimeline();
    private static final BedrockDeathCamera DEATH = new BedrockDeathCamera();
    // perspective() runs every frame, and values() copies the array on every call.
    private static final Mode[] MODES = Mode.values();
    private static LocalPlayer deathSubject;
    private static final Deque<CameraPositionState> PENDING = new ArrayDeque<>();
    private static CameraPositionState state = CameraPositionState.EMPTY;
    private static volatile CameraPose rendered;
    private static long acceptedSequence = -1;
    private static long appliedSequence = -1;
    private static long previousFrame;
    private static boolean preparingTarget;
    private static float partialTick;

    private BedrockCameraPosition() {
    }

    public static void accept(final CameraPositionState snapshot) {
        if (snapshot.sequence() <= acceptedSequence) {
            return;
        }
        acceptedSequence = snapshot.sequence();
        PENDING.addLast(snapshot);
    }

    public static void accept(final CameraTrackingState snapshot) {
        TRACKING.accept(snapshot);
    }

    public static void accept(final CameraSplineState snapshot) {
        TRACKING.accept(snapshot);
    }

    public static void accept(final CameraFollowState snapshot) {
        FOLLOW.accept(snapshot);
    }

    private static CameraPositionState requestedState() {
        return PENDING.isEmpty() ? state : PENDING.getLast();
    }

    /** A server camera owns the view until its clear command, even when the local camera uses Java controls. */
    public static boolean usesBedrockCamera() {
        return BedrockInputPermissions.isBedrockConnection()
                && (requestedState().mode() != Mode.LOCAL || FeelFeature.NATIVE_CAMERA.enabled());
    }

    /** Returns the detached view from the last frame, before camera shake. */
    public static CameraPose detachedView() {
        final CameraPose pose = rendered;
        if (pose == null) {
            return null;
        }
        final Mode mode = MODES[pose.renderingMode()];
        return mode == Mode.FREE || mode == Mode.BOOM ? pose : null;
    }

    public static void turn(final float pitchDelta, final float yawDelta) {
        final var requested = requestedState();
        if (requested.mode() == Mode.BOOM && Float.isFinite(pitchDelta) && Float.isFinite(yawDelta)) {
            FOLLOW.input(requested.sequence(), pitchDelta, yawDelta);
        }
    }

    /** Free cameras use the configured field of view without the player zoom multiplier. */
    public static float playerFovModifier(final float modifier) {
        return requestedState().mode() == Mode.FREE ? 1F : modifier;
    }

    public static void clear() {
        DEATH.clear();
        deathSubject = null;
        FOLLOW.clear();
        TRACKING.clear();
        PENDING.clear();
        state = CameraPositionState.EMPTY;
        rendered = null;
        acceptedSequence = appliedSequence = -1;
        previousFrame = 0;
        preparingTarget = false;
        partialTick = 0;
    }

    public static void beginFrame(final float tick) {
        partialTick = tick;
        preparingTarget = true;
    }

    public static void tickDeath() {
        final var client = Minecraft.getInstance();
        final var player = client.player;
        if (!BedrockInputPermissions.isBedrockConnection() || player == null || client.getCameraEntity() != player) {
            DEATH.clear();
            deathSubject = null;
            return;
        }
        if (deathSubject != player) {
            DEATH.clear();
            deathSubject = player;
        }
        // Java stops ticking its dead local actor. The native death counter continues on camera ticks.
        DEATH.tick(player.getHealth() <= 0, player.deathTime);
        if (DEATH.active() && player.isRemoved()) {
            // Native posture keeps following the space around the dead body, which moves the death camera pivot.
            final var access = (IBedrockPlayerPosture) player;
            final var posture = DEATH.tickPosture(access.viaFabricPlusBedrock$posture(),
                    BedrockPlayerPosture.space(player), player.isInWater());
            player.setPose(posture.crawling() || posture.swimming() ? Pose.SWIMMING : posture.sneaking() ? Pose.CROUCHING : Pose.STANDING);
            // The first input after respawn reports the posture edges taken while dead.
            access.viaFabricPlusBedrock$reportDeadPosture(posture);
        }
    }

    public static boolean defaultDeathActive() {
        return DEATH.active() && requestedState().mode() == Mode.LOCAL && FeelFeature.NATIVE_CAMERA.enabled();
    }

    public static float deathFieldOfView(final float partialTick, final float normalFov, final float effectScale) {
        return DEATH.projection(normalFov, effectScale, partialTick);
    }

    public static CameraAudioListener playerListener() {
        final var player = Minecraft.getInstance().player;
        if (state.mode() == Mode.LOCAL || !state.playerAudio() || player == null) {
            return null;
        }
        final var position = player.getEyePosition(partialTick);
        return CameraAudioListener.player(new CameraPose.Vector((float) position.x, (float) position.y, (float) position.z),
                player.getXRot(), player.getYRot());
    }

    public static CameraType perspective(final CameraType local) {
        if (!preparingTarget && defaultDeathActive()) {
            return CameraType.THIRD_PERSON_BACK;
        }
        final Mode mode;
        if (preparingTarget) {
            final CameraPositionState requested = requestedState();
            // Detached targets have their own poses. Normal alignment supplies the local blend input.
            mode = requested.mode() == Mode.FREE || requested.mode() == Mode.BOOM ? Mode.LOCAL : requested.mode();
        } else {
            mode = state.mode() == Mode.LOCAL || rendered == null ? Mode.LOCAL : MODES[rendered.renderingMode()];
        }
        return switch (mode) {
            case LOCAL -> local;
            case FIRST_PERSON -> CameraType.FIRST_PERSON;
            case THIRD_PERSON, FREE, BOOM -> CameraType.THIRD_PERSON_BACK;
            case THIRD_PERSON_FRONT -> CameraType.THIRD_PERSON_FRONT;
        };
    }

    public static SleepingView sleepingView(final Minecraft client, final float partialTick) {
        final var player = client.player;
        if (player == null || !player.isSleeping() || client.getCameraEntity() != player
                || !usesBedrockCamera()) {
            return null;
        }
        // Sleep changes the local view without changing the selected camera perspective.
        final CameraType type = client.options.getCameraType();
        if (!type.isFirstPerson() && requestedState().mode() != Mode.LOCAL) {
            return null;
        }
        final var head = player.getSleepingPos().orElse(null);
        final var direction = player.getBedOrientation();
        if (head == null || direction == null) {
            return null;
        }
        return sleepingView(head, direction, player.getSleepTimer() + partialTick);
    }

    static SleepingView sleepingView(final BlockPos head, final Direction direction, final float ticks) {
        // Approximate the 1.26.70.3 entry motion measured against two marked walls.
        final float progress = Mth.smoothstep(Math.clamp(ticks / Player.SLEEP_DURATION, 0F, 1F));
        final Vec3 position = Vec3.atBottomCenterOf(head).add(0, 1.2625 + .3 * progress, 0)
                .relative(direction, .04 + .76 * progress);
        return new SleepingView(position, direction.toYRot() - 180F, -40F * (1F - progress));
    }

    public static CameraPose frame(final CameraPose normal) {
        preparingTarget = false;
        final long now = System.nanoTime();
        final float delta = previousFrame == 0 ? 0 : Math.max(0, (now - previousFrame) / 1_000_000_000F);
        previousFrame = now;
        final var player = Minecraft.getInstance().player;
        final CameraPose local;
        if (DEATH.active() && player != null && FeelFeature.NATIVE_CAMERA.enabled()) {
            final var eye = player.getEyePosition(partialTick);
            local = DEATH.pose(new CameraPose.Vector((float) eye.x, (float) eye.y, (float) eye.z),
                    player.getYRot(partialTick), normal.fov(), delta, new BedrockCameraWorld(Minecraft.getInstance().level));
        } else {
            local = normal;
        }
        boolean changed = false;
        while (!PENDING.isEmpty()) {
            final CameraPositionState snapshot = PENDING.removeFirst();
            state = snapshot;
            if (snapshot.mode() == Mode.LOCAL) {
                // Clear resets the next blend even when both commands arrive before this frame.
                rendered = local;
            } else {
                // A snapshot lacks the old client's interrupted frame. Restore its settled target,
                // rather than replaying an expired or newly negotiated cutscene from a guessed pose.
                final boolean continuous = snapshot.live() && snapshot.sequence() == appliedSequence + 1;
                TIMELINE.begin(rendered != null ? rendered : local, continuous ? snapshot.duration() : 0, snapshot.ease());
            }
            appliedSequence = snapshot.sequence();
            changed = true;
        }
        TRACKING.advance(delta, BedrockCameraPosition::targetActor);
        FOLLOW.advance(delta, localFollowActor(), BedrockCameraPosition::followActor, new BedrockCameraWorld(Minecraft.getInstance().level));
        if (state.mode() == Mode.LOCAL) {
            rendered = local;
            return local != normal ? local : null;
        }
        final CameraPose tracked = TRACKING.active(state.sequence(), normal.fov(), Mode.FREE.ordinal());
        final CameraPose follow = FOLLOW.active(state.sequence(), normal.fov(), Mode.BOOM.ordinal());
        final CameraPose target = switch (state.mode()) {
            case BOOM -> follow != null ? follow : rendered != null ? rendered : normal;
            case FREE -> tracked != null ? tracked : CameraPose.fromDegrees(state.position(), state.pitch(), state.yaw(), normal.fov(), Mode.FREE.ordinal());
            default -> new CameraPose(normal.position(), normal.orientation(), normal.fov(), state.mode().ordinal());
        };
        rendered = TIMELINE.advance(changed ? 0 : delta, target, null);
        return rendered;
    }

    private static CameraTrackingRuntime.Actor targetActor(final long uniqueId) {
        final var actor = followActor(uniqueId);
        return actor == null || actor.sample() == null ? null
                : new CameraTrackingRuntime.Actor(actor.lifetime(), new CameraTargetTracker.Sample(actor.sample().center(), actor.sample().yaw()));
    }

    private static CameraFollowRuntime.Actor localFollowActor() {
        final var player = Minecraft.getInstance().player;
        if (player == null) {
            return null;
        }
        final var snapshot = BedrockActorState.state(player.getUUID());
        if (snapshot == null) {
            return null;
        }
        final var position = player.getPosition(partialTick);
        final var origin = new CameraPose.Vector((float) position.x, (float) position.y, (float) position.z);
        return new CameraFollowRuntime.Actor(snapshot.lifetime(), new CameraFollowRuntime.Sample(origin, origin, player.getYRot(partialTick)));
    }

    private static CameraFollowRuntime.Actor followActor(final long uniqueId) {
        final var level = Minecraft.getInstance().level;
        final var uuid = BedrockActorState.uuidByUniqueId(uniqueId);
        if (level == null || uuid == null) {
            return null;
        }
        final var snapshot = BedrockActorState.state(uuid);
        if (snapshot == null) {
            return null;
        }
        final var entity = level.getEntity(uuid);
        final var bounds = BedrockActorState.bounds(uuid);
        if (entity == null || entity.isRemoved() || bounds == null || !bounds.lifetime().equals(snapshot.lifetime()) || bounds.height() == null) {
            return new CameraFollowRuntime.Actor(snapshot.lifetime(), null);
        }
        if (!Float.isFinite(bounds.height()) || bounds.height() < 0 || !Float.isFinite(snapshot.scale()) || snapshot.scale() < 0
                || !Float.isFinite(bounds.height() * snapshot.scale()) || bounds.height() * snapshot.scale() >= 1E9F) {
            return new CameraFollowRuntime.Actor(snapshot.lifetime(), null);
        }
        final float height = NativeActorBoundsMessage.scaledDimension(bounds.height(), snapshot.scale());
        final var position = entity.getPosition(partialTick);
        return new CameraFollowRuntime.Actor(snapshot.lifetime(), new CameraFollowRuntime.Sample(
                new CameraPose.Vector((float) position.x, (float) position.y, (float) position.z),
                new CameraPose.Vector((float) position.x, (float) position.y + height * .5F, (float) position.z), entity.getYRot(partialTick)));
    }

    public record SleepingView(Vec3 position, float yaw, float pitch) {
    }

}
