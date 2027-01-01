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
package net.raphimc.viabedrock.api.model.entity;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.pistonmaster.cubeconverter.resource.SoundEvents;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.api.model.BlockState;
import net.pistonmaster.stackanvil.blocks.CustomBlockOffset;
import net.pistonmaster.stackanvil.blocks.CustomBlockVisual;
import net.pistonmaster.stackanvil.blocks.NativeBlockGeometry;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.BedrockMappingData;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.SoundSource;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.*;

class ActorStepSoundsTest {

    @Test
    void amethystUnderAnActorAwayFromTheOriginPlaysBothTheStepAndChime() throws Exception {
        final var user = mock(UserConnection.class);
        final var chunks = mock(ChunkTracker.class);
        final var blocks = mock(BlockStateRewriter.class);
        when(user.get(ChunkTracker.class)).thenReturn(chunks);
        when(user.get(BlockStateRewriter.class)).thenReturn(blocks);
        when(chunks.getBlockState(any(BlockPosition.class))).thenAnswer(call -> call.getArgument(0, BlockPosition.class).y() == 79 ? 1 : 0);
        when(blocks.blockGeometry(1)).thenReturn(new NativeBlockGeometry(List.of(new CustomBlockVisual.Box(0, 0, 0, 1, 1, 1)), CustomBlockOffset.NONE));
        when(blocks.blockState(0)).thenReturn(BlockState.fromString("minecraft:air"));
        when(blocks.blockState(1)).thenReturn(BlockState.fromString("minecraft:amethyst_block"));
        final var actor = new Entity(user, 3L, 3L, "minecraft:cow", 3, UUID.randomUUID(), EntityTypes26_4.COW);
        actor.entityData().put(ActorDataIds.RESERVED_053, new EntityData(53, EntityDataTypesBedrock.FLOAT, 0.9F));
        actor.position = new Position3f(-5.5F, 80F, 3.5F);
        actor.setOnGround(true);

        final var step = mock(PacketWrapper.class);
        final var chime = mock(PacketWrapper.class);
        final String event = "chime.amethyst_block";
        try (var mappings = new MappingOverrides();
             var packets = mockStatic(PacketWrapper.class)) {
            mappings.set("bedrockLevelSoundEvents", Map.of(event,
                    Collections.singletonMap(null, new SoundEvents.Sound(event, 1F, 1F, 0.5F, 1.7F))));
            mappings.set("bedrockLevelSoundEventOverrides", Map.of());
            mappings.set("bedrockToJavaSounds", Map.of(event,
                    new BedrockMappingData.JavaSound(42, "minecraft:block.amethyst_block.chime", SoundSource.BLOCKS)));
            packets.when(() -> PacketWrapper.create(ClientboundBedrockPackets.LEVEL_SOUND_EVENT, user)).thenReturn(step);
            packets.when(() -> PacketWrapper.create(ClientboundPackets26_4.SOUND, user)).thenReturn(chime);

            for (int tick = 0; tick < 19; tick++) {
                actor.tick();
            }
            actor.position = new Position3f(-2.5F, 80F, 3.5F);
            actor.tick();
            verify(step).send(BedrockProtocol.class, false);
            verify(chime).write(Types.SOUND_EVENT, Holder.of(42));
            verify(chime).write(Types.INT, -20);
            verify(chime).write(Types.FLOAT, 0.1F + 0.07F * 1.2F);
            verify(chime).send(BedrockProtocol.class);
        }
    }

    @Test
    void walkingStepsOncePerWholeDistanceUnitWithTheDefaultOffset() {
        // 0.5 blocks per tick add 0.3 distance units; the default offset rounds the next step down to a whole unit.
        assertEquals(List.of(2, 5, 8, 12), stepTicks(new ActorStepSounds(), 0.5F, 0F, false, true, ActorStepSounds.DEFAULT_DISTANCE_OFFSET, 12));
    }

    @Test
    void otherOffsetsAreAddedWithoutRounding() {
        assertEquals(List.of(2, 4, 6, 8, 10), stepTicks(new ActorStepSounds(), 0.5F, 0F, false, true, 0.5F, 10));
    }

    @Test
    void movementModeFollowsScaffoldingWaterAndGroundState() {
        assertEquals(ActorStepSounds.Mode.SCAFFOLDING, firstMovement(0F, 0.5F, true, false, false).mode());
        assertEquals(ActorStepSounds.Mode.STEP, firstMovement(0.5F, 0F, true, false, true).mode());
        assertEquals(ActorStepSounds.Mode.SWIM, firstMovement(0.5F, 0F, false, true, true).mode());
        assertEquals(ActorStepSounds.Mode.FLY, firstMovement(0.5F, 0F, false, false, false).mode());
    }

    @Test
    void verticalMovementOutsideScaffoldingAddsNoDistance() {
        final ActorStepSounds sounds = new ActorStepSounds();
        sounds.tick(new Position3f(0F, 0F, 0F), false, false, false, false, false, 1F);

        assertNull(sounds.tick(new Position3f(0F, 5F, 0F), false, false, false, false, false, 1F));
    }

    @Test
    void climbingCountsThreeDimensionalDistanceAtTheClimbScale() {
        final ActorStepSounds sounds = new ActorStepSounds();
        sounds.tick(new Position3f(0F, 0F, 0F), true, false, false, false, false, 1F);
        // Each block adds 0.3 units, and climbing wins over scaffolding and ground modes.
        assertEquals(ActorStepSounds.Mode.LADDER, sounds.tick(new Position3f(0F, 2F, 0F), true, true, false, true, false, 1F).mode());
        assertNull(sounds.tick(new Position3f(0F, 3F, 0F), true, false, false, false, false, 1F));
        assertEquals(ActorStepSounds.Mode.LADDER, sounds.tick(new Position3f(0F, 3F, 1F), true, false, false, false, false, 1F).mode());
    }

    @Test
    void flyingInWaterRequestsNothingUntilTheActorStopsFlying() {
        final ActorStepSounds sounds = new ActorStepSounds();
        sounds.tick(new Position3f(0F, 0F, 0F), false, false, true, false, true, 1F);

        assertNull(sounds.tick(new Position3f(2F, 0F, 0F), false, false, true, false, true, 1F));
        // The skipped request kept the next step at zero, so the next tick still requests a swim.
        assertEquals(ActorStepSounds.Mode.SWIM, sounds.tick(new Position3f(2F, 0F, 0F), false, false, true, false, false, 1F).mode());
    }

    @Test
    void standingBlockIsFoundUnderTheEdgeOfTheFootprint() {
        // The actor's center is over air at x = 1.5, but its collision box still overlaps the block at x = 0.
        final ActorStepSounds.ShapeLookup shapes = fullBlocks(Set.of(new BlockPosition(0, 63, 0)));

        assertEquals(new BlockPosition(0, 63, 0), ActorStepSounds.standingBlock(new Position3f(1.2F, 64F, 0.5F), 0.9F, 64F, 0.2F, 1.5F, 0.8F, shapes));
    }

    @Test
    void standingBlockFallsBackToTheActorPositionWithoutSupport() {
        // Players stand 1.62 below their position, so the fallback block is at their eyes.
        assertEquals(new BlockPosition(0, 65, 0), ActorStepSounds.standingBlock(new Position3f(0.5F, 65.62F, 0.5F), 0.2F, 64F, 0.2F, 0.8F, 0.8F, (x, y, z) -> null));
    }

    @Test
    void standingBlockIgnoresBlocksTouchedOnlyAtTheFootprintBorder() {
        final ActorStepSounds.ShapeLookup shapes = fullBlocks(Set.of(new BlockPosition(1, 63, 0)));

        assertEquals(new BlockPosition(0, 64, 0), ActorStepSounds.standingBlock(new Position3f(0.5F, 64F, 0.5F), 0F, 64F, 0F, 1F, 1F, shapes));
    }

    @Test
    void standingBlockPicksTheTallestShapeInTheFootprint() {
        final ActorStepSounds.ShapeLookup shapes = (x, y, z) -> x == 0 && y == 63 && z == 0
                ? fullBlock()
                : x == 1 && y == 63 && z == 0 ? new float[]{0.375F, 0F, 0.375F, 0.625F, 1.5F, 0.625F} : null;

        assertEquals(new BlockPosition(1, 63, 0), ActorStepSounds.standingBlock(new Position3f(1.5F, 64F, 0.5F), 0F, 64F, 0F, 2F, 1F, shapes));
    }

    @Test
    void standingBlockUsesTheNearerShapeCenterWhenTopsTie() {
        final ActorStepSounds.ShapeLookup shapes = fullBlocks(Set.of(new BlockPosition(0, 63, 0), new BlockPosition(1, 63, 0)));

        assertEquals(new BlockPosition(1, 63, 0), ActorStepSounds.standingBlock(new Position3f(1.12F, 64F, 0.5F), 0.82F, 64F, 0.2F, 1.42F, 0.8F, shapes));
    }

    @Test
    void standingBlockKeepsTheFirstShapeAtEqualHeightAndDistance() {
        final ActorStepSounds.ShapeLookup shapes = fullBlocks(Set.of(new BlockPosition(0, 63, 0), new BlockPosition(1, 63, 0)));

        assertEquals(new BlockPosition(0, 63, 0), ActorStepSounds.standingBlock(new Position3f(1.5F, 64F, 0.5F), 0F, 64F, 0F, 2F, 1F, shapes));
    }

    @Test
    void standingBlockReturnsTheShapesFlooredMinimumCorner() {
        final ActorStepSounds.ShapeLookup shapes = (x, y, z) -> x == 0 && y == 63 && z == 0
                ? new float[]{1.2F, 0F, 0F, 1.8F, 1F, 1F} : null;

        assertEquals(new BlockPosition(1, 63, 0), ActorStepSounds.standingBlock(new Position3f(0.5F, 64F, 0.5F), 0F, 64F, 0F, 2F, 1F, shapes));
    }

    @Test
    void standingBlockIgnoresShapesThatDoNotCrossTheQueryPlane() {
        final ActorStepSounds.ShapeLookup shapes = (x, y, z) -> x == 0 && y == 63 && z == 0
                ? new float[]{0F, 0F, 0F, 1F, 1F, 1F, 0F, 0.9375F, 0F, 1F, 1F, 1F} : null;

        assertEquals(new BlockPosition(0, 63, 0), ActorStepSounds.standingBlock(new Position3f(0.5F, 64F, 0.5F), 0F, 64F, 0F, 1F, 1F, shapes));
    }

    private static ActorStepSounds.ShapeLookup fullBlocks(final Set<BlockPosition> blocks) {
        return (x, y, z) -> blocks.contains(new BlockPosition(x, y, z)) ? fullBlock() : null;
    }

    private static float[] fullBlock() {
        return new float[]{0F, 0F, 0F, 1F, 1F, 1F};
    }

    @Test
    void onlyClimbingActorsClimbLaddersAndVinesAtTheirFeet() {
        final ActorStepSounds.BlockLookup blocks = position -> position.equals(new BlockPosition(2, 70, -3)) ? "minecraft:twisting_vines" : "minecraft:scaffolding";

        assertEquals(new BlockPosition(2, 70, -3), ActorStepSounds.climbs(true, new Position3f(2.5F, 71.62F, -2.5F), 70.1F, blocks));
        assertNull(ActorStepSounds.climbs(false, new Position3f(2.5F, 70.1F, -2.5F), 70.1F, blocks));
        assertNull(ActorStepSounds.climbs(true, new Position3f(2.5F, 71.1F, -2.5F), 71.1F, blocks));
    }

    @Test
    void swimDataCarriesTheWeightedSpeedAsVolumeFraction() {
        final ActorStepSounds.Movement movement = firstMovement(1F, 0F, false, true, false);

        // min(1, sqrt(1 * 0.2) * 0.35) of the 24-bit range.
        assertEquals((int) ((float) Math.sqrt(0.2F) * 0.35F * 0xFFFFFF), movement.data());
    }

    @Test
    void riddenHorsesPlayFiveHeavyStepsThenGallopEveryThirdStep() {
        final ActorStepSounds sounds = new ActorStepSounds();
        final List<List<String>> steps = new ArrayList<>();
        for (int step = 0; step < 10; step++) {
            steps.add(sounds.gallop(true, 0, bound -> 1));
        }

        assertEquals(List.of(List.of("heavy.step"), List.of("heavy.step"), List.of("heavy.step"), List.of("heavy.step"), List.of("heavy.step"),
                List.of(), List.of("gallop"), List.of(), List.of(), List.of("gallop")), steps);
    }

    @Test
    void onlyRiddenHorsesOfTheHorseTypeBreatheWhileGalloping() {
        final ActorStepSounds horse = new ActorStepSounds();
        final ActorStepSounds skeletonHorse = new ActorStepSounds();
        for (int step = 0; step < 6; step++) {
            horse.gallop(true, 0, bound -> 0);
            skeletonHorse.gallop(true, 3, bound -> 0);
        }

        assertEquals(List.of("gallop", "breathe"), horse.gallop(true, 0, bound -> 0));
        assertEquals(List.of("gallop"), skeletonHorse.gallop(true, 3, bound -> 0));
    }

    @Test
    void unriddenHorsesDonkeysAndMulesPlayOrdinarySteps() {
        final ActorStepSounds sounds = new ActorStepSounds();

        assertEquals(List.of("step"), sounds.gallop(false, 0, bound -> 0));
        assertEquals(List.of("step"), sounds.gallop(true, 1, bound -> 0));
        assertEquals(List.of("step"), sounds.gallop(true, 2, bound -> 0));
        // None of these advanced the gallop counter.
        assertEquals(List.of("heavy.step"), sounds.gallop(true, 0, bound -> 0));
    }

    @Test
    void amethystChimesAtMostEveryTwentyTicksWithDecayingIntensity() {
        final ActorStepSounds sounds = new ActorStepSounds();

        assertNull(sounds.chime(19, false, () -> 1D));
        final ActorStepSounds.Chime first = sounds.chime(20, false, () -> 1D);
        assertEquals(0.1F + 0.07F * 1.2F, first.volume(), 1E-6F);
        assertEquals(0.5F + 0.07F * 1.2F, first.pitch(), 1E-6F);
        assertNull(sounds.chime(39, false, () -> 1D));
        assertEquals(0.26310107F, sounds.chime(40, false, () -> 0D).volume(), 1E-6F);
    }

    @Test
    void silentActorsRestartTheChimeIntervalWithoutChiming() {
        final ActorStepSounds sounds = new ActorStepSounds();

        assertNull(sounds.chime(20, true, () -> 1D));
        assertNull(sounds.chime(30, false, () -> 1D));
        assertEquals(0.5F, sounds.chime(40, false, () -> 0D).pitch(), 1E-6F);
    }

    private static ActorStepSounds.Movement firstMovement(final float dx, final float dy, final boolean inScaffolding, final boolean inWater, final boolean onGround) {
        final ActorStepSounds sounds = new ActorStepSounds();
        sounds.tick(new Position3f(0F, 0F, 0F), false, inScaffolding, inWater, onGround, false, 1F);
        return sounds.tick(new Position3f(dx, dy, 0F), false, inScaffolding, inWater, onGround, false, 1F);
    }

    private static List<Integer> stepTicks(final ActorStepSounds sounds, final float dx, final float dy, final boolean inWater, final boolean onGround,
                                           final float offset, final int ticks) {
        final List<Integer> steps = new ArrayList<>();
        for (int tick = 1; tick <= ticks; tick++) {
            final ActorStepSounds.Movement movement = sounds.tick(new Position3f(dx * tick, dy * tick, 0F), false, false, inWater, onGround, false, offset);
            if (movement != null) {
                steps.add(tick);
            }
        }
        return steps;
    }

}
