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

import com.viaversion.viaversion.api.minecraft.BlockPosition;
import net.raphimc.viabedrock.api.chunk.BedrockBlockEntity;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.LabTablePacketPayload_Type;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.LabTableReactionType;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

public final class LabTableReactions {

    private final Map<BlockPosition, Reaction> active = new HashMap<>();

    public void update(final ChunkTracker chunks, final BlockStateRewriter blocks, final BlockPosition position,
                       final LabTablePacketPayload_Type type, final LabTableReactionType reaction) {
        if (type == LabTablePacketPayload_Type.Reset) {
            this.active.remove(position);
        } else if (type == LabTablePacketPayload_Type.StartReaction) {
            if (reaction == null || !isLabTable(chunks, blocks, position)) {
                this.active.remove(position);
                return;
            }
            this.active.put(position, new Reaction(reaction));
        }
    }

    private static boolean isLabTable(final ChunkTracker chunks, final BlockStateRewriter blocks, final BlockPosition position) {
        final BedrockBlockEntity actor = chunks.getBlockEntity(position);
        if (actor == null || !"LabTable".equals(actor.tag().getString("id"))) {
            return false;
        }
        final var states = blocks.validBlockStates("minecraft:lab_table");
        return states != null && states.contains(chunks.getBlockState(position));
    }

    void forgetChunk(final int x, final int z) {
        this.active.keySet().removeIf(position -> position.x() >> 4 == x && position.z() >> 4 == z);
    }

    void forget(final BlockPosition position) {
        this.active.remove(position);
    }

    public void tick(final ChunkTracker chunks, final BlockStateRewriter blocks, final BiConsumer<LabTableReactionType, Position3f> particles,
                     final BiConsumer<String, Position3f> play) {
        if (this.active.isEmpty()) {
            return;
        }
        final var entries = this.active.entrySet().iterator();
        while (entries.hasNext()) {
            final var entry = entries.next();
            final BlockPosition position = entry.getKey();
            final Reaction reaction = entry.getValue();
            if (!isLabTable(chunks, blocks, position)) {
                entries.remove();
            } else if (reaction.age++ == 20) {
                // The first actor update runs the start actions at age zero.
                entries.remove();
                final Position3f source = new Position3f(position.x() + 0.5F, position.y() + 1F, position.z() + 0.5F);
                particles.accept(reaction.type, source);
                for (String sound : sounds(reaction.type)) {
                    play.accept("lt.reaction." + sound, source);
                }
                play.accept("lt.reaction.product", source);
            }
        }
    }

    private static List<String> sounds(final LabTableReactionType type) {
        return switch (type) {
            case None -> List.of();
            case IceBomb -> List.of("icebomb");
            case Bleach -> List.of("bleach");
            case ElephantToothpaste -> List.of("epaste", "epaste2");
            case Fertilizer -> List.of("fertilizer");
            case HeatBlock, MiscSmoke, MiscLargeSmoke -> List.of("fireball");
            case MagnesiumSalts -> List.of("mgsalt", "fireball");
            case MiscFire -> List.of("miscfire", "fire");
            case MiscExplosion -> List.of("miscexplosion", "fire");
            case MiscLava -> List.of("fire");
            case MiscMystical -> List.of("miscmystical", "miscmystical2");
        };
    }

    private static final class Reaction {
        private final LabTableReactionType type;
        private int age;

        private Reaction(final LabTableReactionType type) {
            this.type = type;
        }
    }

}
