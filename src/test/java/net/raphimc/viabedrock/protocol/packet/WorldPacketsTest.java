/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WorldPacketsTest {

    @Test
    void packsNegativeSectionHeightWithItsFullSignedWidth() {
        final long packed = WorldPackets.packSectionPosition(new BlockPosition(-12, -4, 34));

        assertEquals(-12, (int) (packed >> 42));
        assertEquals(-4, (int) (packed << 44 >> 44));
        assertEquals(34, (int) (packed << 22 >> 42));
    }

    @Test
    void keepsCompleteBedrockTimeInJavaClockUpdate() throws Exception {
        final PacketWrapper wrapper = new PacketWrapperImpl(ClientboundPackets26_3.SET_TIME, null, null);
        WorldPackets.writeJavaTime(wrapper, 120L, 48_001L, true);

        final ByteBuf buffer = Unpooled.buffer();
        try {
            wrapper.writeToBuffer(buffer);
            assertEquals(ClientboundPackets26_3.SET_TIME.getId(), Types.VAR_INT.read(buffer));
            assertEquals(120L, Types.LONG.read(buffer));
            assertEquals(1, Types.VAR_INT.read(buffer));
            assertEquals(0, Types.VAR_INT.read(buffer));
            assertEquals(48_001L, Types.VAR_LONG.read(buffer));
            assertEquals(0F, Types.FLOAT.read(buffer));
            assertEquals(1F, Types.FLOAT.read(buffer));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void usesLevelTimeWhenDayCycleIsRunningAtJoin() {
        assertEquals(37_250L, JoinPackets.initialDayTime(-1, 37_250L));
        assertEquals(6_000L, JoinPackets.initialDayTime(6_000, 37_250L));
    }

}
