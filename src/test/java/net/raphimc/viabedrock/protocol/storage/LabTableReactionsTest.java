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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.libs.fastutil.ints.IntLinkedOpenHashSet;
import net.raphimc.viabedrock.api.chunk.BedrockBlockEntity;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.LabTablePacketPayload_Type;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.LabTableReactionType;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

final class LabTableReactionsTest {

    private final ChunkTracker chunks = mock(ChunkTracker.class);
    private final BlockStateRewriter blocks = mock(BlockStateRewriter.class);
    private final LabTableReactions reactions = new LabTableReactions();
    private final List<LabTableReactionType> particles = new ArrayList<>();
    private final List<String> sounds = new ArrayList<>();
    private final BlockPosition table = new BlockPosition(-17, -8, 15);

    @Test
    void replacementRestartsTheDelayAndOnlyTheLastReactionSoundsAtTheTable() {
        this.place(this.table, "LabTable");
        this.start(this.table, LabTableReactionType.Bleach);
        this.tick(19);
        this.start(this.table, LabTableReactionType.MagnesiumSalts);
        this.tick(20);
        assertTrue(this.sounds.isEmpty());
        this.tick(1);
        assertEquals(List.of("lt.reaction.mgsalt", "lt.reaction.fireball", "lt.reaction.product"), this.sounds);
        this.tick(25);
        assertEquals(3, this.sounds.size());
        assertEquals(List.of(LabTableReactionType.MagnesiumSalts), this.particles);
    }

    @Test
    void resetAndChunkRemovalCancelOnlyTheAddressedTables() {
        final BlockPosition reset = new BlockPosition(-18, -8, 15);
        final BlockPosition unloaded = new BlockPosition(-16, -8, 15);
        for (BlockPosition position : List.of(this.table, reset, unloaded)) {
            this.place(position, "LabTable");
            this.start(position, LabTableReactionType.IceBomb);
        }
        this.tick(20);
        this.reactions.update(this.chunks, this.blocks, reset, LabTablePacketPayload_Type.Reset, null);
        this.reactions.forgetChunk(-1, 0);
        this.tick(1);
        assertEquals(List.of("lt.reaction.icebomb", "lt.reaction.product"), this.sounds);
    }

    @Test
    void wrongActorAndReplacedBlockCannotPlayAfterTheTableReturns() {
        this.place(this.table, "Chest");
        this.start(this.table, LabTableReactionType.IceBomb);
        this.place(this.table, "LabTable");
        this.tick(21);
        this.start(this.table, LabTableReactionType.IceBomb);
        when(this.chunks.getBlockState(this.table)).thenReturn(0);
        this.tick(1);
        this.place(this.table, "LabTable");
        this.tick(21);
        assertTrue(this.sounds.isEmpty());
    }

    private void place(final BlockPosition position, final String id) {
        final CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        when(this.chunks.getBlockEntity(position)).thenReturn(new BedrockBlockEntity(position, tag));
        when(this.chunks.getBlockState(position)).thenReturn(42);
        when(this.blocks.validBlockStates("minecraft:lab_table")).thenReturn(new IntLinkedOpenHashSet(new int[]{42}));
    }

    private void start(final BlockPosition position, final LabTableReactionType type) {
        this.reactions.update(this.chunks, this.blocks, position, LabTablePacketPayload_Type.StartReaction, type);
    }

    private void tick(final int count) {
        for (int i = 0; i < count; i++) {
            this.reactions.tick(this.chunks, this.blocks, (type, source) -> this.particles.add(type), (sound, source) -> {
                assertEquals(new Position3f(-16.5F, -7F, 15.5F), source);
                this.sounds.add(sound);
            });
        }
    }

}
