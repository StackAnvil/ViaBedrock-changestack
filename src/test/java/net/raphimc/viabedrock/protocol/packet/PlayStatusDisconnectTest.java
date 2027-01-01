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
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.base.ClientboundLoginPackets;
import net.pistonmaster.cubeconverter.resource.LanguageTable;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PlayStatus;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class PlayStatusDisconnectTest {

    @Test
    void editorOnlyServersDoNotReportThatTheyAreFull() throws Exception {
        final var translations = new LanguageTable(Map.of(
                "disconnectionScreen.editor.mismatchVanillaToEditor", "Editor required",
                "disconnectionScreen.editor.mismatchEditorToVanilla", "Editor unavailable",
                "disconnectionScreen.serverFull", "Full",
                "disconnectionScreen.serverFull.title", "No room"
        ));
        assertEquals("Editor required", disconnect(9, translations));
        assertEquals("Editor unavailable", disconnect(8, translations));
        assertEquals("Full\n\n\n\nNo room", disconnect(7, translations));
    }

    private static String disconnect(final int code, final LanguageTable translations) throws Exception {
        final var packet = new PacketWrapperImpl(ClientboundLoginPackets.LOGIN_DISCONNECT, null, null);
        JoinPackets.writePlayStatusKickMessage(packet, PlayStatus.getByValue(code), translations);
        final var message = packet.get(Types.COMPONENT, 0);
        return message.isJsonPrimitive() ? message.getAsString() : message.getAsJsonObject().get("text").getAsString();
    }

}
