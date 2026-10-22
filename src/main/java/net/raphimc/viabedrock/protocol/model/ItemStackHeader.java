/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.model;

import java.util.function.IntFunction;
import java.util.function.Supplier;

/** Constructed native Item ownership, auxiliary metadata and optional Block identity. */
public record ItemStackHeader(int identifier, short metadata, byte amount, Block block) {

    public ItemStackHeader {
        if (identifier < 0 || identifier > 0xFFFF || metadata < 0) {
            throw new IllegalArgumentException("Expected an unsigned Item ID and nonnegative stack metadata");
        }
    }

    public static ItemStackHeader fromNetwork(final int identifier, final short metadata, final byte amount,
                                               final Block runtimeBlock, final Supplier<Block> resolveAssociatedBlock,
                                               final IntFunction<Integer> lookup) {
        final Integer itemId = lookup.apply(identifier & 0xFFFF);
        if (itemId == null) {
            return null;
        }
        if (runtimeBlock != null && runtimeBlock.runtimeId != 0) {
            final Integer blockItemId = runtimeBlock.resolveItem(lookup);
            if (amount != 0 && blockItemId != null && (blockItemId & 0xFFFF) == (itemId & 0xFFFF)) {
                return new ItemStackHeader(itemId & 0xFFFF, (short) 0, amount, runtimeBlock);
            }
        }
        final Block associatedBlock = resolveAssociatedBlock.get();
        if (amount == 0) {
            // The block-item constructor reapplies its wildcard after count invalidation.
            final short emptyMetadata = associatedBlock != null && (short) itemId.intValue() <= 255
                    && metadata == Short.MAX_VALUE ? Short.MAX_VALUE : (short) 0;
            return new ItemStackHeader(0, emptyMetadata, (byte) 0, null);
        }
        if (associatedBlock == null) {
            return new ItemStackHeader(itemId & 0xFFFF, (short) Math.max(0, metadata), amount, null);
        }
        if ((short) itemId.intValue() <= 255) {
            final Integer blockItemId = associatedBlock.resolveItem(lookup);
            return blockItemId != null ? new ItemStackHeader(blockItemId & 0xFFFF,
                    metadata == Short.MAX_VALUE ? Short.MAX_VALUE : (short) 0, amount, associatedBlock) : null;
        }
        return new ItemStackHeader(itemId & 0xFFFF, (short) 0, amount, associatedBlock);
    }

    /** Runtime IDs identify exact palette slots; missing numeric ownership cannot validate a runtime candidate. */
    public record Block(int runtimeId, Integer numericItemId) {

        private Integer resolveItem(final IntFunction<Integer> lookup) {
            return this.numericItemId != null ? lookup.apply(this.numericItemId) : null;
        }
    }

}
