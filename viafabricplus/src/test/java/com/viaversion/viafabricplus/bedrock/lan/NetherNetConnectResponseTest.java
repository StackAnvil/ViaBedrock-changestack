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
package com.viaversion.viafabricplus.bedrock.lan;

/*
 * Copyright (C) 2026 Peaks2000 - https://github.com/Peaks2000
 *
 * Adapted from NetherNetDiscoveryPacketFixerTest in ViaFabricPlusPeaks by Peaks2000:
 * https://github.com/Peaks2000/ViaFabricPlusPeaks/commit/b3d907a487495994250083f4e7fabfca8e995f25
 * Modified by StackAnvil in 2026: renamed, moved into the Bedrock add-on, and
 * extended with a complete-response case.
 */

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class NetherNetConnectResponseTest {

    @Test
    void includesOmittedSdpAttributesInConnectResponseLength() {
        final String declared = "CONNECTRESPONSE 42 v=0\r\na=candidate:1 1 udp 1 192.168.1.2 5000 typ host\r\n";
        final String omitted = "a=ice-ufrag:test\r\na=ice-pwd:password\r\na=fingerprint:sha-256 00:11\r\na=setup:active\r\n";
        final ByteBuf packet = message(declared, omitted);
        try {
            assertEquals(omitted.length(), NetherNetConnectResponse.repairLength(packet));
            assertEquals(declared.length() + omitted.length(), packet.getIntLE(Long.BYTES));
        } finally {
            packet.release();
        }
    }

    @Test
    void leavesUnrelatedAndCompleteSignalsAlone() {
        final String candidate = "CANDIDATEADD 42 candidate:1 1 udp 1 192.168.1.2 5000 typ host";
        final ByteBuf unrelated = message(candidate, "a=ice-ufrag:test\r\na=ice-pwd:password\r\n"
            + "a=fingerprint:sha-256 00:11\r\na=setup:active\r\n");
        final ByteBuf complete = message("CONNECTRESPONSE 42 v=0\r\na=ice-ufrag:test\r\n", "");
        try {
            assertEquals(0, NetherNetConnectResponse.repairLength(unrelated));
            assertEquals(candidate.length(), unrelated.getIntLE(Long.BYTES));
            assertEquals(0, NetherNetConnectResponse.repairLength(complete));
        } finally {
            unrelated.release();
            complete.release();
        }
    }

    private static ByteBuf message(final String declared, final String omitted) {
        final byte[] bytes = declared.getBytes(StandardCharsets.UTF_8);
        return Unpooled.buffer().writeLongLE(0).writeIntLE(bytes.length).writeBytes(bytes)
            .writeBytes(omitted.getBytes(StandardCharsets.UTF_8));
    }

}
