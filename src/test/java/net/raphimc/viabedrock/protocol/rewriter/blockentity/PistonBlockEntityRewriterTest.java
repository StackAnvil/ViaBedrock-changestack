/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package net.raphimc.viabedrock.protocol.rewriter.blockentity;

import com.viaversion.nbt.tag.CompoundTag;
import net.raphimc.viabedrock.api.model.BlockState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PistonBlockEntityRewriterTest {

    private static final BlockState RETRACTED = BlockState.fromString("minecraft:sticky_piston[extended=false,facing=west]");

    @Test
    void usesNativePistonArmStatesWithoutChangingDirectionOrStickyType() {
        final CompoundTag tag = new CompoundTag();
        tag.putByte("State", (byte) 2);
        assertEquals(RETRACTED.withProperty("extended", "true"), PistonBlockEntityRewriter.javaBlockState(RETRACTED, tag));

        tag.putByte("State", (byte) 1);
        assertEquals(RETRACTED.withProperty("extended", "true"), PistonBlockEntityRewriter.javaBlockState(RETRACTED, tag));

        tag.putByte("State", (byte) 3);
        assertEquals(RETRACTED, PistonBlockEntityRewriter.javaBlockState(RETRACTED, tag));

        tag.putByte("State", (byte) 0);
        assertEquals(RETRACTED, PistonBlockEntityRewriter.javaBlockState(RETRACTED, tag));
    }

}
