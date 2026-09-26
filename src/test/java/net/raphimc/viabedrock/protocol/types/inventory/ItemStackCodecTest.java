/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package net.raphimc.viabedrock.protocol.types.inventory;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemStackNetResult;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestSlotInfo;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackResponseInfo;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackResponseSlotInfo;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ItemStackCodecTest {

    @Test
    void failureResponseCarriesAbsentContainers() {
        final ItemStackResponseType type = new ItemStackResponseType();
        final ByteBuf buffer = Unpooled.buffer();
        type.write(buffer, new ItemStackResponseInfo(ItemStackNetResult.Error, -3, null));

        assertArrayEquals(new byte[]{1, 5, 0}, bytes(buffer));
        final ItemStackResponseInfo decoded = type.read(buffer);
        assertEquals(ItemStackNetResult.Error, decoded.result());
        assertEquals(-3, decoded.requestId());
        assertNull(decoded.containers());
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    void successResponseCarriesPresentEmptyContainers() {
        final ItemStackResponseType type = new ItemStackResponseType();
        final ByteBuf buffer = Unpooled.buffer();
        type.write(buffer, new ItemStackResponseInfo(ItemStackNetResult.Success, -3, List.of()));

        assertArrayEquals(new byte[]{0, 5, 1, 0}, bytes(buffer));
        final ItemStackResponseInfo decoded = type.read(buffer);
        assertEquals(List.of(), decoded.containers());
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    void emptySlotOmitsItemNetworkId() {
        final ItemStackSlotResponseType type = new ItemStackSlotResponseType();
        final ByteBuf buffer = Unpooled.buffer();
        type.write(buffer, new ItemStackResponseSlotInfo((byte) 4, (byte) 5, (byte) 0, 0, "", null, 0));

        assertArrayEquals(new byte[]{4, 5, 0, 0, 0, 0, 0}, bytes(buffer));
        assertEquals(0, type.read(buffer).itemNetId());
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    void requestSlotRetainsNegativeClientRequestId() {
        final ItemStackSlotRequestType type = new ItemStackSlotRequestType();
        final ByteBuf buffer = Unpooled.buffer();
        final ItemStackRequestSlotInfo slot = new ItemStackRequestSlotInfo(FullContainerName.EMPTY, (byte) 50, -57);
        type.write(buffer, slot);

        assertEquals(slot, type.read(buffer));
        assertEquals(0, buffer.readableBytes());
    }

    private static byte[] bytes(final ByteBuf buffer) {
        final byte[] bytes = new byte[buffer.readableBytes()];
        buffer.getBytes(buffer.readerIndex(), bytes);
        return bytes;
    }

}
