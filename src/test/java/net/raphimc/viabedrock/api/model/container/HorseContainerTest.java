/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package net.raphimc.viabedrock.api.model.container;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HorseContainerTest {

    @Test
    void saddleAndArmorUseHorseEquipmentSlots() {
        final UserConnection user = (UserConnection) Proxy.newProxyInstance(
                UserConnection.class.getClassLoader(), new Class<?>[]{UserConnection.class},
                (proxy, method, args) -> null);
        final HorseContainer horse = new HorseContainer(user, (byte) 8, 47);

        assertEquals(2, horse.size());
        assertEquals(ContainerEnumName.HorseEquipContainer, horse.getFullContainerName(0).name());
        assertEquals(ContainerEnumName.HorseEquipContainer, horse.getFullContainerName(1).name());
        assertTrue(horse.ownsBedrockSlot(horse.getFullContainerName(0), 0));
        assertTrue(horse.ownsBedrockSlot(horse.getFullContainerName(1), 1));
        assertFalse(horse.ownsBedrockSlot(horse.getFullContainerName(0), 2));
        assertThrows(IllegalArgumentException.class, () -> horse.getFullContainerName(2));

        final PacketWrapper open = new PacketWrapperImpl(0, Unpooled.buffer(), user);
        horse.writeJavaOpen(open);
        assertEquals(ClientboundPackets26_3.MOUNT_SCREEN_OPEN, open.getPacketType());
        assertEquals(8, open.get(Types.VAR_INT, 0));
        assertEquals(0, open.get(Types.VAR_INT, 1));
        assertEquals(47, open.get(Types.INT, 0));
    }

}
