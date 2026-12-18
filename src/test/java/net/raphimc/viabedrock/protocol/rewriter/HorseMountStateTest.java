/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.rewriter;

import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HorseMountStateTest {

    @Test
    void saddlesGoToMountsThatJavaSaddlesButNotToLlamas() {
        assertTrue(EntityMetadataRewriter.isSaddleable(EntityTypes26_4.HORSE));
        assertTrue(EntityMetadataRewriter.isSaddleable(EntityTypes26_4.CAMEL));
        assertTrue(EntityMetadataRewriter.isSaddleable(EntityTypes26_4.PIG));
        assertTrue(EntityMetadataRewriter.isSaddleable(EntityTypes26_4.STRIDER));
        assertFalse(EntityMetadataRewriter.isSaddleable(EntityTypes26_4.LLAMA));
        assertFalse(EntityMetadataRewriter.isSaddleable(EntityTypes26_4.TRADER_LLAMA));
        assertFalse(EntityMetadataRewriter.isSaddleable(EntityTypes26_4.COW));
    }

}
