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

import com.viaversion.viafabricplus.bedrock.appearance.BedrockAimHighlights;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.state.level.ParticlesRenderState;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockItemMetadata;
import com.viaversion.viafabricplus.bedrock.block.BedrockCustomBlocks;
import com.viaversion.viafabricplus.injection.access.core.IConnection;
import com.viaversion.viaversion.api.connection.UserConnection;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.pistonmaster.stackanvil.camera.CameraAimAssistBlocks;
import net.pistonmaster.stackanvil.camera.CameraAimAssistBlocks.Block;
import net.pistonmaster.stackanvil.camera.CameraAimAssistControls;
import net.pistonmaster.stackanvil.camera.CameraAimAssistFrustum;
import net.pistonmaster.stackanvil.camera.CameraAimAssistTargeting;
import net.pistonmaster.stackanvil.camera.CameraAimAssistTargeting.Candidate;
import net.pistonmaster.stackanvil.camera.CameraAimAssistTargeting.Selection;
import net.pistonmaster.stackanvil.camera.CameraPose.Vector;
import net.pistonmaster.stackanvil.camera.CameraRaycast.Box;
import net.raphimc.viabedrock.api.model.CameraAimAssistClientState;
import net.raphimc.viabedrock.api.model.CameraAimAssistFrame;
import net.raphimc.viabedrock.api.model.CameraAimAssistFrame.Angles;
import net.raphimc.viabedrock.api.model.CameraAimAssistPolicies;
import net.raphimc.viabedrock.protocol.model.CameraAimAssistRegistry.Settings;
import net.raphimc.viabedrock.protocol.model.Position3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Sample the translated world on the client thread. Only the selected point crosses to the packet thread. */
final class BedrockAimSelection {

    private final CameraAimAssistBlocks blocks = new CameraAimAssistBlocks();
    private CameraAimAssistFrustum frustum;
    private CameraAimAssistFrame frame;
    private Settings settings;
    private CameraAimAssistPolicies policies;
    private World world;
    private int tick;
    private int exclusionPreset = -1;
    private Completed completed;
    private volatile Target target;

    void extract(final LocalPlayer player, final ParticlesRenderState state, final Camera camera) {
        final Target selected = this.target;
        if (selected == null || this.world == null || player == null || player.level() != this.world.level
                || !(player.connection.getConnection() instanceof IConnection connection)
                || selected.user != connection.viaFabricPlus$getUserConnection()) {
            return;
        }
        if (selected.block != null) {
            final var block = selected.block;
            BedrockAimHighlights.extract(state, camera, block.getLocation().relative(block.getDirection(), .002), block.getDirection());
            return;
        }
        if (selected.actor.resolve(player) == null) {
            return;
        }
        final var point = new Vec3(selected.point.x(), selected.point.y(), selected.point.z());
        BedrockAimHighlights.extract(state, camera, point, null);
    }

    HitResult pick(final LocalPlayer player, final HitResult original) {
        final Target selected = this.target;
        if (this.world == null || this.world.level != player.level()) {
            return original;
        }
        if (selected == null) {
            // An excluded surface can still hide an actor. Do not retry that surface as an ordinary crosshair hit.
            if (original instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK) {
                final BlockPos pos = block.getBlockPos();
                final Block base = this.world.base(pos.getX(), pos.getY(), pos.getZ());
                if (base != null && base.excluded()) {
                    return BlockHitResult.miss(block.getLocation(), block.getDirection(), pos);
                }
            }
            return original;
        }
        if (!(player.connection.getConnection() instanceof IConnection connection)
                || selected.user != connection.viaFabricPlus$getUserConnection()) {
            return original;
        }
        if (selected.actor != null) {
            final var hit = selected.actor.hit(player, selected.point);
            return hit == null ? original : hit;
        }
        final var hit = selected.block;
        final var eye = player.getEyePosition();
        final double reach = player.blockInteractionRange();
        if (eye.distanceToSqr(hit.getLocation()) > reach * reach) {
            return BlockHitResult.miss(hit.getLocation(), hit.getDirection(), hit.getBlockPos());
        }
        final var end = hit.getLocation().relative(hit.getDirection(), -.001);
        final var visible = this.world.level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        // The rendered fluid surface is lower than the face selected by Bedrock.
        if (selected.surface.liquid() && visible.getType() == HitResult.Type.MISS
                && this.world.level.getFluidState(hit.getBlockPos()).isSource()) {
            return hit;
        }
        return visible.getType() == HitResult.Type.BLOCK && visible.getBlockPos().equals(hit.getBlockPos()) ? hit : original;
    }

    Angles steering(final LocalPlayer player, final String camera, final int scheme) {
        final Target selected = this.target;
        if (selected == null || this.world == null || this.world.level != player.level()
                || !(player.connection.getConnection() instanceof IConnection connection)) {
            return null;
        }
        final var input = new PlayerInput(player, this.world.level);
        return selected.steering(connection.viaFabricPlus$getUserConnection(), camera, scheme, input.position(),
                new Angles(player.getXRot(), player.getYRot()));
    }

    Position3f target(final UserConnection user) {
        final Target selected = this.target;
        return selected != null && selected.user == user ? selected.point : null;
    }

    void invalidate(final CameraAimAssistClientState state) {
        if (this.frame != state.frame() || this.policies != state.policies() || state.view() == null) {
            this.clear();
            return;
        }
        if (this.target != null && this.target.actor != null && !Target.bound(this.target.actor)) {
            this.target = null;
        }
        final Settings next = state.view().active();
        if (Objects.equals(this.settings, next)) {
            return;
        }
        if (this.settings == null || next == null
                || this.settings.angleX() != next.angleX() || this.settings.angleY() != next.angleY()
                || this.settings.distance() != next.distance()) {
            this.clear();
            return;
        }
        if (!this.settings.preset().equals(next.preset())) {
            // Keep the last valid hit until both halves of the replacement scan finish.
            final var policy = this.policies.select(next.preset(), state.heldItem().category());
            this.world = new World(this.world.level, policy);
            if (this.target != null && !this.target.remainsSelectable(this.world)) {
                this.target = null;
            }
            this.settings = next;
            this.completed = null;
            this.blocks.reset();
            this.tick = 0;
            return;
        }
        // A mode change only reorders hits. The next frustum may still be missing its lower half.
        this.settings = next;
        if (this.completed != null) {
            this.target = this.completed.reselect(next.distanceMode(), next.debug());
        }
    }

    void clear() {
        if (this.frame != null) {
            this.blocks.reset();
        }
        this.frame = null;
        this.world = null;
        this.settings = null;
        this.policies = null;
        this.completed = null;
        this.target = null;
        this.frustum = null;
        this.exclusionPreset = -1;
        this.tick = 0;
    }

    void update(final CameraAimAssistClientState state, final LocalPlayer player, final ClientLevel level) {
        final var view = state.view();
        if (player == null || level == null || player.isRemoved() || view == null || state.frame() == null || view.active() == null
                || !(player.connection.getConnection() instanceof IConnection connection)) {
            this.clear();
            return;
        }
        if (this.frame != state.frame() || this.world == null || this.world.level != level || this.policies != state.policies() || !view.active().equals(this.settings)) {
            this.clear();
            this.frame = state.frame();
            this.settings = view.active();
            this.policies = state.policies();
        }
        final var held = state.heldItem();
        if ((++this.tick & 1) != 0) {
            this.frame.capture(this.tick, new PlayerInput(player, level));
            final var stack = player.getMainHandItem();
            final String identifier = BedrockItemMetadata.get(stack.get(DataComponents.CUSTOM_DATA)).identifier();
            final String item = stack.isEmpty() ? "" : identifier != null && !identifier.isEmpty() ? identifier : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            held.capture(this.tick, false, item, this.settings.preset(), this.policies, this.frame.sample().inLiquid());
            if (held.recheckExclusions()) {
                final var local = BedrockCameraAimAssist.binding(player.getUUID());
                this.exclusionPreset = local != null && local.localPlayer() ? local.presetId() : -1;
            }
            final var sample = this.frame.sample();
            this.frustum = CameraAimAssistFrustum.create(sample.eye(), sample.direction(), this.settings.angleX(), this.settings.angleY(), this.settings.distance());
        }
        this.world = new World(level, this.policies.select(this.settings.preset(), held.category()));
        final var visible = this.capture(this.tick, this.frustum, held.targetLiquids(), this.world);
        if (visible == null) {
            return;
        }
        final var actors = BedrockActorAim.candidates(player, level, view, this.exclusionPreset, this.frustum, this.world);
        this.completed = new Completed(connection.viaFabricPlus$getUserConnection(), this.frustum, visible, actors);
        this.target = this.completed.select(this.settings.distanceMode(), this.settings.debug());
    }

    List<Candidate<CameraAimAssistBlocks.Target>> capture(final int tick, final CameraAimAssistFrustum frustum,
                                                          final boolean liquids, final CameraAimAssistBlocks.World world) {
        this.blocks.capture(tick, frustum, liquids, world);
        if ((tick & 1) != 0) {
            return null;
        }
        return this.blocks.visibleTargets(frustum.origin(), frustum.distance(), liquids, world).stream()
                .map(CameraAimAssistBlocks.Target::candidate).toList();
    }

    record Target(UserConnection user, Position3f point, BedrockActorAim.Actor actor, BlockHitResult block, CameraAimAssistBlocks.Hit surface) {
        Angles steering(final UserConnection connection, final String camera, final int scheme, final Vector origin, final Angles current) {
            if (connection != this.user || !CameraAimAssistControls.allowsInteraction(camera, scheme)) {
                return null;
            }
            return CameraAimAssistFrame.interaction(current, origin, new Vector(this.point.x(), this.point.y(), this.point.z()));
        }

        static boolean bound(final BedrockActorAim.Actor actor) {
            final var binding = BedrockCameraAimAssist.binding(actor.uuid());
            return binding != null && !binding.localPlayer() && binding.actorId() >= 0 && actor.lifetime().equals(binding.lifetime());
        }

        boolean remainsSelectable(final CameraAimAssistBlocks.World world) {
            if (this.actor != null) {
                return bound(this.actor);
            }
            if (this.surface == null || this.surface.liquid()) {
                return false;
            }
            final var cell = this.surface.cell();
            final Block current = world.base(cell.x(), cell.y(), cell.z());
            return current != null && !current.liquid() && !current.excluded()
                    && current.priority() == this.surface.priority() && current.bounds().equals(this.surface.bounds());
        }
    }

    record Completed(UserConnection user, CameraAimAssistFrustum frustum, List<Candidate<CameraAimAssistBlocks.Target>> blocks,
                     List<Candidate<BedrockActorAim.Actor>> actors) {
        Target reselect(final boolean distanceMode, final boolean debug) {
            final var live = this.actors.stream().filter(candidate -> Target.bound(candidate.identity())).toList();
            return new Completed(this.user, this.frustum, this.blocks, live).select(distanceMode, debug);
        }

        Target select(final boolean distanceMode, final boolean debug) {
            final int mode = distanceMode ? 1 : 0;
            final var selected = debug && this.blocks.size() + this.actors.size() > 16 ? this.debugWinner(mode) : this.minimum(mode);
            if (selected == null) {
                return null;
            }
            final Vector point = selected.position();
            if (selected.identity() instanceof BedrockActorAim.Actor actor) {
                return new Target(this.user, new Position3f(point.x(), point.y(), point.z()), actor, null, null);
            }
            final var block = (CameraAimAssistBlocks.Target) selected.identity();
            final var cell = block.hit().cell();
            final var face = block.points().stream().filter(p -> p.position().equals(point)).findFirst().orElseThrow().face();
            final var hit = new BlockHitResult(new Vec3(point.x(), point.y(), point.z()), Direction.values()[face],
                    new BlockPos(cell.x(), cell.y(), cell.z()), false);
            return new Target(this.user, new Position3f(point.x(), point.y(), point.z()), null, hit, block.hit());
        }

        private Selection<?> minimum(final int mode) {
            final var block = CameraAimAssistTargeting.select(this.frustum.origin(), this.frustum.direction(), mode, this.blocks);
            final var actor = CameraAimAssistTargeting.select(this.frustum.origin(), this.frustum.direction(), mode, this.actors);
            return actor != null && (block == null || actor.score() < block.score()) ? actor : block;
        }

        private Selection<?> debugWinner(final int mode) {
            final List<Selection<?>> scores = new ArrayList<>(this.blocks.size() + this.actors.size());
            for (final var group : List.of(this.blocks, this.actors)) {
                for (final var candidate : group) {
                    final var best = CameraAimAssistTargeting.select(this.frustum.origin(), this.frustum.direction(), mode, List.of(candidate));
                    if (best != null) {
                        scores.add(best);
                    }
                }
            }
            // Native debug sorting swaps equal scores. Only the left partition can supply the first hit.
            int end = scores.size();
            int depth = 2 * (31 - Integer.numberOfLeadingZeros(end));
            while (end > 16 && depth-- > 0) {
                final float first = scores.getFirst().score();
                final float last = scores.get(end - 1).score();
                final float pivot = Math.clamp(scores.get(end / 2).score(), Math.min(first, last), Math.max(first, last));
                int left = 0;
                int right = end - 1;
                while (true) {
                    while (scores.get(left).score() < pivot) {
                        left++;
                    }
                    while (scores.get(right).score() > pivot) {
                        right--;
                    }
                    if (left >= right) {
                        break;
                    }
                    Collections.swap(scores, left++, right--);
                }
                end = left;
            }
            Selection<?> winner = null;
            for (int i = 0; i < end; i++) {
                if (winner == null || scores.get(i).score() < winner.score()) {
                    winner = scores.get(i);
                }
            }
            return winner;
        }
    }

    private record PlayerInput(LocalPlayer player, ClientLevel level) implements CameraAimAssistFrame.Input {
        @Override
        public Vector position() {
            return new Vector((float) this.player.getX(), (float) this.player.getEyeY(), (float) this.player.getZ());
        }

        @Override
        public Vector eye(final Vector position) {
            return position;
        }

        @Override
        public CameraAimAssistFrame.Rotation rotation() {
            return new CameraAimAssistFrame.Rotation(new Angles(this.player.getXRot(), this.player.getYRot()),
                    new Angles(this.player.xRotO, this.player.yRotO));
        }

        @Override
        public boolean liquid(final int x, final int y, final int z) {
            return !this.level.getFluidState(new BlockPos(x, y, z)).isEmpty();
        }
    }

    record World(ClientLevel level, CameraAimAssistPolicies.Selection policy) implements CameraAimAssistBlocks.World {
        @Override
        public Block base(final int x, final int y, final int z) {
            final var pos = new BlockPos(x, y, z);
            final var state = this.level.getBlockState(pos);
            if (state.isAir()) {
                return null;
            }
            if (state.getBlock() instanceof LiquidBlock) {
                return this.liquid(pos);
            }
            final var custom = BedrockCustomBlocks.current(state);
            if (custom != null) {
                final var definition = custom.definition();
                final var box = BedrockCameraWorld.envelope(definition.selectionBoxesAt(x, y, z));
                final String name = definition.bedrockState();
                final int properties = name.indexOf('[');
                return box == null ? null : this.policy.block(properties < 0 ? name : name.substring(0, properties), List.of(), box, false, 0);
            }
            final var shape = state.getShape(this.level, pos);
            if (shape.isEmpty()) {
                return null;
            }
            final var b = shape.bounds();
            final var bounds = new Box(x + (float) b.minX, y + (float) b.minY, z + (float) b.minZ, x + (float) b.maxX, y + (float) b.maxY, z + (float) b.maxZ);
            final String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
            return this.policy.block(id, BedrockAimBlockTags.of(id), bounds, false, 0);
        }

        @Override
        public Block extra(final int x, final int y, final int z) {
            final var pos = new BlockPos(x, y, z);
            return this.level.getBlockState(pos).getBlock() instanceof LiquidBlock ? null : this.liquid(pos);
        }

        private Block liquid(final BlockPos pos) {
            final var fluid = this.level.getFluidState(pos);
            if (fluid.isEmpty()) {
                return null;
            }
            final int x = pos.getX();
            final int y = pos.getY();
            final int z = pos.getZ();
            final String id = BuiltInRegistries.BLOCK.getKey(fluid.createLegacyBlock().getBlock()).toString();
            return this.policy.block(id, BedrockAimBlockTags.of(id),
                    new Box(x, y, z, x + 1, y + 1, z + 1), true, fluid.isSource() ? 0 : 1);
        }
    }

}
