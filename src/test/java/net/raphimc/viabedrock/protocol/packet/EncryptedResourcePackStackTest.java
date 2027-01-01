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

import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.platform.ViaBedrockPlatform;
import net.raphimc.viabedrock.protocol.storage.ResourcePackLoadStateTracker;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EncryptedResourcePackStackTest {

    @Test
    void skipsEncryptedPacksWithoutKeysOrWithTheWrongContentId() {
        try (MockedStatic<ViaBedrock> platform = mockStatic(ViaBedrock.class)) {
            final ViaBedrockPlatform api = mock(ViaBedrockPlatform.class);
            when(api.getLogger()).thenReturn(Logger.getAnonymousLogger());
            platform.when(ViaBedrock::getPlatform).thenReturn(api);

            final ResourcePack noKey = encryptedPack("server-pack");
            assertFalse(ResourcePackPackets.openForStack(noKey, null));
            assertFalse(ResourcePackPackets.openForStack(noKey, new ResourcePackLoadStateTracker.Info(noKey.key(), new byte[0], "server-pack", null)));

            // A key for different content fails decryption. The join continues without the pack instead of disconnecting.
            final ResourcePack wrongContent = encryptedPack("server-pack");
            assertFalse(ResourcePackPackets.openForStack(wrongContent,
                    new ResourcePackLoadStateTracker.Info(wrongContent.key(), new byte[32], "other-pack", null)));
        }
    }

    @Test
    void keepsUnencryptedPacks() {
        final InMemoryContent content = manifest();
        final ResourcePack pack = new ResourcePack(content);
        assertTrue(ResourcePackPackets.openForStack(pack, null));
    }

    private static ResourcePack encryptedPack(final String contentId) {
        final InMemoryContent content = manifest();
        final byte[] id = contentId.getBytes(StandardCharsets.UTF_8);
        final ByteBuffer header = ByteBuffer.allocate(256);
        header.put(new byte[]{0, 0, 0, 0}); // version
        header.put(new byte[]{(byte) 0xFC, (byte) 0xB9, (byte) 0xCF, (byte) 0x9B}); // magic
        header.put(new byte[8]);
        header.put((byte) id.length).put(id);
        content.put("contents.json", header.array());
        return new ResourcePack(content);
    }

    private static InMemoryContent manifest() {
        final InMemoryContent content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":3,\"header\":{\"uuid\":\"" + UUID.randomUUID()
                + "\",\"version\":\"1.0.0\",\"name\":\"test\"}}");
        return content;
    }

}
