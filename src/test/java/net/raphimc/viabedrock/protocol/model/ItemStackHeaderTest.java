/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ItemStackHeaderTest {

    @Test
    void runtimeOwnershipWinsBeforeAuxiliaryResolutionAndRetainsUnknownArchetypes() {
        final var runtime = new ItemStackHeader.Block(Integer.MIN_VALUE, 1);
        final var header = ItemStackHeader.fromNetwork(1, Short.MAX_VALUE, (byte) 1, runtime,
                () -> {
                    throw new AssertionError("A matching runtime Block does not resolve associated auxiliary data");
                }, id -> id);
        assertEquals(new ItemStackHeader(1, (short) 0, (byte) 1, runtime), header);
        assertNull(ItemStackHeader.fromNetwork(1, (short) 0, (byte) 1, runtime,
                () -> {
                    throw new AssertionError("A missing Item does not resolve associated auxiliary data");
                }, id -> null));
    }

    @Test
    void associatedBlocksRetainRuntimeZeroAndSeparateOrdinaryItemOwnership() {
        final var associated = new ItemStackHeader.Block(0, 65233);
        final var runtime = new ItemStackHeader.Block(7, 2);
        assertEquals(new ItemStackHeader(65233, (short) 0, (byte) 1, associated),
                ItemStackHeader.fromNetwork(1, Short.MIN_VALUE, (byte) 1, runtime, () -> associated, id -> id));
        assertEquals(new ItemStackHeader(65233, Short.MAX_VALUE, (byte) 1, associated),
                ItemStackHeader.fromNetwork(1, Short.MAX_VALUE, (byte) 1, runtime, () -> associated, id -> id));
        assertEquals(new ItemStackHeader(321, (short) 0, (byte) 1, associated),
                ItemStackHeader.fromNetwork(321, Short.MAX_VALUE, (byte) 1, runtime, () -> associated, id -> id));
        assertEquals(new ItemStackHeader(1, (short) 3, (byte) 1, null),
                ItemStackHeader.fromNetwork(1, (short) 3, (byte) 1, new ItemStackHeader.Block(0, 1), () -> null, id -> id));
        assertNull(ItemStackHeader.fromNetwork(1, (short) 3, (byte) 1, null, () -> associated, id -> id == 1 ? 1 : null));
        assertEquals(new ItemStackHeader(0, Short.MAX_VALUE, (byte) 0, null),
                ItemStackHeader.fromNetwork(1, Short.MAX_VALUE, (byte) 0, new ItemStackHeader.Block(7, 1), () -> associated, id -> id));
    }

}
