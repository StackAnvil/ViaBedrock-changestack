/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.rewriter.blockentity;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.CauldronLiquidMessage;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.BedrockMappingData;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class CauldronBlockEntityRewriterTest {

    private static final BlockPosition POSITION = new BlockPosition(-3, 64, 17);

    @Test
    void aPotionColorsTheLiquidEvenWhenTheCauldronWasDyed() throws Exception {
        final CompoundTag swiftness = new CompoundTag();
        swiftness.putString("Potion", "minecraft:swiftness");
        withPotions(Map.of(14, new BedrockMappingData.JavaItemMapping(0, "minecraft:potion", null, swiftness)), () -> {
            final CompoundTag tag = cauldron(14);
            tag.putInt("CustomColor", 0x123456);
            assertEquals(new CauldronLiquidMessage(POSITION, CauldronLiquidMessage.Kind.POTION, 0, "minecraft:swiftness"),
                    CauldronBlockEntityRewriter.liquid(POSITION, tag));
            // An id without a native potion mixes no effects, which is the water bottle color.
            assertEquals("minecraft:water", CauldronBlockEntityRewriter.liquid(POSITION, cauldron(63)).potion());
        });
    }

    @Test
    void dyedWaterUsesItsCustomColorAndPlainWaterRestoresTheJavaColor() {
        final CompoundTag dyed = cauldron(-1);
        dyed.putInt("CustomColor", 0xB02E26);
        final CauldronLiquidMessage message = CauldronBlockEntityRewriter.liquid(POSITION, dyed);
        assertEquals(new CauldronLiquidMessage(POSITION, CauldronLiquidMessage.Kind.DYE, 0xFFB02E26, null), message);
        assertEquals(CauldronLiquidMessage.water(POSITION), CauldronBlockEntityRewriter.liquid(POSITION, cauldron(-1)));

        final ByteBuf buffer = Unpooled.buffer();
        try {
            CauldronLiquidMessage.TYPE.write(buffer, message);
            assertEquals(message, CauldronLiquidMessage.TYPE.read(buffer));
        } finally {
            buffer.release();
        }
    }

    private static CompoundTag cauldron(final int potionId) {
        final CompoundTag tag = new CompoundTag();
        tag.putString("id", "Cauldron");
        tag.putShort("PotionId", (short) potionId);
        tag.putShort("PotionType", (short) (potionId < 0 ? -1 : 0));
        return tag;
    }

    private static void withPotions(final Map<Integer, BedrockMappingData.JavaItemMapping> potions, final Runnable test) throws Exception {
        final var field = BedrockMappingData.class.getDeclaredField("bedrockToJavaMetaItems");
        field.setAccessible(true);
        final Object old = field.get(BedrockProtocol.MAPPINGS);
        try {
            field.set(BedrockProtocol.MAPPINGS, Map.of("minecraft:potion", potions));
            test.run();
        } finally {
            field.set(BedrockProtocol.MAPPINGS, old);
        }
    }

}
