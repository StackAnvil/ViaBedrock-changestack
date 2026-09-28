package net.raphimc.viabedrock.protocol.rewriter.blockentity;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import net.raphimc.viabedrock.api.chunk.BedrockBlockEntity;
import net.raphimc.viabedrock.api.model.BlockState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChestBlockEntityRewriterTest {

    @Test
    void pairsAllChestVariantsOnEitherSide() {
        for (String chest : new String[]{"chest", "trapped_chest", "copper_chest"}) {
            for (String facing : new String[]{"north", "east", "south", "west"}) {
                final BlockState state = BlockState.fromString("minecraft:" + chest + "[facing=" + facing + ",type=single,waterlogged=false]");
                final int[] leftOffset = switch (facing) {
                    case "north" -> new int[]{1, 0};
                    case "east" -> new int[]{0, 1};
                    case "south" -> new int[]{-1, 0};
                    default -> new int[]{0, -1};
                };
                assertEquals(state.withProperty("type", "left"), ChestBlockEntityRewriter.withPair(state, chestAt(leftOffset[0], leftOffset[1])));
                assertEquals(state.withProperty("type", "right"), ChestBlockEntityRewriter.withPair(state, chestAt(-leftOffset[0], -leftOffset[1])));
            }
        }
    }

    @Test
    void ignoresMissingAndNonAdjacentPairs() {
        final BlockState state = BlockState.fromString("minecraft:chest[facing=north,type=single,waterlogged=false]");
        assertEquals(state, ChestBlockEntityRewriter.withPair(state, new BedrockBlockEntity(new BlockPosition(10, 64, 20), new CompoundTag())));
        assertEquals(state, ChestBlockEntityRewriter.withPair(state, chestAt(2, 0)));
        assertEquals(state, ChestBlockEntityRewriter.withPair(state, chestAt(0, 1)));
    }

    private static BedrockBlockEntity chestAt(final int dx, final int dz) {
        final CompoundTag tag = new CompoundTag();
        tag.putInt("pairx", 10 + dx);
        tag.putInt("pairz", 20 + dz);
        return new BedrockBlockEntity(new BlockPosition(10, 64, 20), tag);
    }

}
