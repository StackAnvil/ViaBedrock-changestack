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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PackType;
import net.raphimc.viabedrock.protocol.packet.ResourcePackPackets;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import java.security.MessageDigest;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ResourcePackDownloadTrackerTest {

    @Test
    void progressCountsAcceptedBytesAndForgetsReplacedTransfers() {
        final var tracker = new ResourcePackDownloadTracker();
        final var stale = tracker.add("a", 5, 3, new byte[32], false, PackType.Resources);
        tracker.add("b", 7, 4, new byte[32], false, PackType.Resources);
        assertFalse(tracker.get("a").acceptDataChunk(1, new byte[2]));
        final var partial = tracker.progress();
        assertThrows(IllegalStateException.class, () -> tracker.get("a").acceptDataChunk(1, new byte[2]));
        assertEquals(new ResourcePackDownloadTracker.Progress(0, 2, 2, 12), tracker.progress());

        tracker.add("a", 3, 3, new byte[32], false, PackType.Resources);
        assertTrue(stale.acceptDataChunk(0, new byte[3]));
        assertTrue(tracker.get("a").acceptDataChunk(0, new byte[3]));
        tracker.remove("a");
        assertEquals(new ResourcePackDownloadTracker.Progress(1, 2, 3, 10), tracker.progress());
        assertEquals(2, partial.receivedBytes());
        assertFalse(tracker.get("b").acceptDataChunk(0, new byte[4]));
        assertTrue(tracker.get("b").acceptDataChunk(1, new byte[3]));
        assertEquals(new ResourcePackDownloadTracker.Progress(2, 2, 10, 10), tracker.progress());
        tracker.remove("b");
        assertNull(tracker.progress());
    }

    @Test
    void trailingPackDataCannotReplaceTheDownloadOrConsumeAnOutstandingChunk() throws Exception {
        final var protocol = new PackProtocol();
        final var user = mock(UserConnection.class);
        final var tracker = new ResourcePackDownloadTracker(8);
        when(user.get(ResourcePackDownloadTracker.class)).thenReturn(tracker);
        when(user.get(ResourcePackLoadStateTracker.class)).thenReturn(mock(ResourcePackLoadStateTracker.class));
        final var original = tracker.add("pack", 4, 2, new byte[32], false, PackType.Resources);
        assertEquals(0, original.nextChunkRequest());
        final var input = Unpooled.buffer();
        try {
            BedrockTypes.STRING.write(input, "pack");
            input.writeIntLE(2).writeIntLE(2).writeLongLE(4);
            BedrockTypes.BYTE_ARRAY.write(input, new byte[32]);
            input.writeBoolean(false).writeByte(PackType.Resources.getValue()).writeByte(1);
            final var descriptor = new PacketWrapperImpl(ClientboundBedrockPackets.RESOURCE_PACK_DATA_INFO, input, user);
            assertThrows(IllegalStateException.class, () -> protocol.receive(descriptor));
            assertSame(original, tracker.get("pack"));

            input.clear();
            BedrockTypes.STRING.write(input, "pack");
            input.writeIntLE(0).writeLongLE(0);
            BedrockTypes.BYTE_ARRAY.write(input, new byte[]{5, 6});
            input.writeByte(1);
            final var chunk = new PacketWrapperImpl(ClientboundBedrockPackets.RESOURCE_PACK_CHUNK_DATA, input, user);
            assertThrows(IllegalStateException.class, () -> protocol.receive(chunk));
            assertArrayEquals(new byte[4], original.data());
            assertFalse(original.acceptDataChunk(0, new byte[]{1, 2}));
            assertEquals(1, original.nextChunkRequest());
        } finally {
            input.release();
        }
    }

    @Test
    void requestsUseTheActualFileRangesEvenWhenTheAdvertisedCountIsWrong() throws Exception {
        final var protocol = new PackProtocol();
        final var user = mock(UserConnection.class);
        when(user.get(ResourcePackDownloadTracker.class)).thenReturn(new ResourcePackDownloadTracker(8));
        when(user.get(ResourcePackLoadStateTracker.class)).thenReturn(mock(ResourcePackLoadStateTracker.class));
        final var input = Unpooled.buffer();
        try {
            BedrockTypes.STRING.write(input, "pack");
            input.writeIntLE(3).writeIntLE(99).writeLongLE(4);
            BedrockTypes.BYTE_ARRAY.write(input, new byte[32]);
            input.writeBoolean(true).writeByte(PackType.Resources.getValue());
            final var descriptor = spy(new PacketWrapperImpl(ClientboundBedrockPackets.RESOURCE_PACK_DATA_INFO, input, user));
            final var first = spy(new PacketWrapperImpl(ServerboundBedrockPackets.RESOURCE_PACK_CHUNK_REQUEST, null, user));
            final var second = spy(new PacketWrapperImpl(ServerboundBedrockPackets.RESOURCE_PACK_CHUNK_REQUEST, null, user));
            doNothing().when(first).sendToServer(BedrockProtocol.class);
            doNothing().when(second).sendToServer(BedrockProtocol.class);
            doReturn(first, second).when(descriptor).create(ServerboundBedrockPackets.RESOURCE_PACK_CHUNK_REQUEST);
            protocol.receive(descriptor);
            verify(first).sendToServer(BedrockProtocol.class);
            verify(second).sendToServer(BedrockProtocol.class);
            assertEquals("pack", first.get(BedrockTypes.STRING, 0));
            assertEquals("pack", second.get(BedrockTypes.STRING, 0));
            assertEquals(0L, first.get(BedrockTypes.UNSIGNED_INT_LE, 0));
            assertEquals(1L, second.get(BedrockTypes.UNSIGNED_INT_LE, 0));
        } finally {
            input.release();
        }
    }

    @Test
    void failedHttpDownloadReleasesOnlyItsOwnBytesForTheProtocolRetry() {
        final var tracker = new ResourcePackDownloadTracker(10);
        try (var first = tracker.new HttpReservation()) {
            first.reserve(4);
            first.commit();
        }
        try (var second = tracker.new HttpReservation()) {
            second.reserve(5);
            assertThrows(IllegalStateException.class, () -> second.reserve(2));
        }
        tracker.add("retry", 6, 2, new byte[32], false, PackType.Resources);
        assertThrows(IllegalStateException.class, () -> tracker.reserve(1));
    }

    @Test
    void largeDownloadsRefillOneRequestPerAcceptedChunkEvenWhenRepliesArriveOutOfOrder() {
        final var tracker = new ResourcePackDownloadTracker();
        final var large = tracker.add("large", 203, 2, new byte[32], false, PackType.Resources);
        final var small = tracker.add("small", 2, 2, new byte[32], false, PackType.Resources);
        for (int i = 0; i < 100; i++) {
            assertEquals(i, large.nextChunkRequest());
        }
        assertEquals(-1, large.nextChunkRequest());
        assertEquals(0, small.nextChunkRequest());
        assertEquals(-1, small.nextChunkRequest());

        assertFalse(large.acceptDataChunk(99, new byte[2]));
        assertEquals(100, large.nextChunkRequest());
        assertEquals(-1, large.nextChunkRequest());
        assertThrows(IllegalStateException.class, () -> large.acceptDataChunk(99, new byte[2]));
        assertEquals(-1, large.nextChunkRequest());
        assertFalse(large.acceptDataChunk(0, new byte[2]));
        assertEquals(101, large.nextChunkRequest());
        assertFalse(large.acceptDataChunk(101, new byte[1]));
        assertEquals(-1, large.nextChunkRequest());
    }

    @Test
    void assemblesOrderedReversedAndShuffledChunksAndOnlyCompletesOnce() throws Exception {
        final byte[] archive = archive();
        for (int ordering = 0; ordering < 3; ordering++) {
            final var download = new ResourcePackDownloadTracker().add("pack", archive.length, 17, digest(archive), false, PackType.Resources);
            final var chunks = new ArrayList<Integer>();
            for (int chunk = 0; chunk < download.receivedChunks().length; chunk++) {
                chunks.add(chunk);
            }
            if (ordering == 1) {
                Collections.reverse(chunks);
            } else if (ordering == 2) {
                Collections.shuffle(chunks, new Random(2193));
            }
            assertFalse(download.isComplete());
            assertThrows(IllegalStateException.class, download::verifyAndParse);
            for (int index = 0; index < chunks.size(); index++) {
                final int chunk = chunks.get(index);
                final int offset = chunk * 17;
                final boolean complete = download.acceptDataChunk(chunk, Arrays.copyOfRange(archive, offset, Math.min(offset + 17, archive.length)));
                assertEquals(index == chunks.size() - 1, complete);
                assertEquals(complete, download.isComplete());
            }
            assertArrayEquals(archive, download.data());
            assertArrayEquals(new byte[]{1, 2, 3}, download.verifyAndParse().content().get("payload"));
            assertThrows(IllegalStateException.class, () -> download.acceptDataChunk(chunks.get(0), new byte[0]));
        }
    }

    @Test
    void repeatedChunkWaitsForReplacementWithoutPublishingAnArchive() {
        final var tracker = new ResourcePackDownloadTracker(4);
        final var download = tracker.add("pack", 4, 2, new byte[32], false, PackType.Resources);
        assertFalse(download.acceptNetworkChunk(1, new byte[]{3, 4}));
        assertFalse(download.acceptNetworkChunk(1, new byte[]{3, 4}));
        assertFalse(download.acceptNetworkChunk(0, new byte[]{1, 2}));
        assertFalse(download.isComplete());
        assertEquals(new ResourcePackDownloadTracker.Progress(0, 1, 6, 4), tracker.progress());

        final var replacement = tracker.add("pack", 4, 2, new byte[32], false, PackType.Resources);
        assertEquals(new ResourcePackDownloadTracker.Progress(0, 1, 0, 4), tracker.progress());
        assertEquals(0, replacement.nextChunkRequest());
        assertEquals(1, replacement.nextChunkRequest());
        assertEquals(-1, replacement.nextChunkRequest());
        assertFalse(replacement.acceptNetworkChunk(0, new byte[]{1, 2}));
        assertTrue(replacement.acceptNetworkChunk(1, new byte[]{3, 4}));
        assertArrayEquals(new byte[]{1, 2, 3, 4}, replacement.data());
    }

    @Test
    void shortMiddleChunkReleasesItsRequestSlotButNeverPublishesTheArchive() {
        final var tracker = new ResourcePackDownloadTracker(202);
        final var download = tracker.add("pack", 202, 2, new byte[32], false, PackType.Resources);
        for (int i = 0; i < 100; i++) {
            assertEquals(i, download.nextChunkRequest());
        }
        assertEquals(-1, download.nextChunkRequest());
        assertFalse(download.acceptNetworkChunk(1, new byte[]{3}));
        assertEquals(100, download.nextChunkRequest());
        for (int i = 2; i <= 100; i++) {
            assertFalse(download.acceptNetworkChunk(i, new byte[]{4, 5}));
        }
        assertThrows(IndexOutOfBoundsException.class, () -> download.acceptNetworkChunk(0, new byte[]{1, 2}));
        assertFalse(download.isComplete());
        assertEquals(0, tracker.progress().completed());
        assertThrows(IllegalStateException.class, download::verifyAndParse);
    }

    @Test
    void shortFinalChunkFailsWhenEarlierRangesArrive() {
        final var tracker = new ResourcePackDownloadTracker(4);
        final var download = tracker.add("pack", 4, 2, new byte[32], false, PackType.Resources);
        assertFalse(download.acceptNetworkChunk(1, new byte[]{3}));
        assertEquals(new ResourcePackDownloadTracker.Progress(0, 1, 1, 4), tracker.progress());
        assertThrows(IndexOutOfBoundsException.class, () -> download.acceptNetworkChunk(0, new byte[]{1, 2}));
        assertFalse(download.isComplete());
    }

    @Test
    void duplicateOutOfBoundsAndFailedCopiesDoNotAdvanceReceiptCount() {
        final var download = new ResourcePackDownloadTracker().add("pack", 4, 2, new byte[32], false, PackType.Resources);
        assertFalse(download.acceptDataChunk(1, new byte[]{3, 4}));
        assertThrows(IllegalStateException.class, () -> download.acceptDataChunk(1, new byte[]{3, 4}));
        assertThrows(IllegalStateException.class, () -> download.acceptDataChunk(-1, new byte[0]));
        assertThrows(IllegalStateException.class, () -> download.acceptDataChunk(2, new byte[0]));
        assertThrows(IndexOutOfBoundsException.class, () -> download.acceptDataChunk(0, new byte[5]));
        assertFalse(download.isComplete());
        assertTrue(download.acceptDataChunk(0, new byte[]{1, 2}));
        assertArrayEquals(new byte[]{1, 2, 3, 4}, download.data());
    }

    @Test
    void rejectsHashMismatchBeforeParsing() throws Exception {
        final byte[] archive = archive();
        final var download = new ResourcePackDownloadTracker().add("pack", archive.length, archive.length, new byte[32], false, PackType.Resources);
        assertTrue(download.acceptDataChunk(0, archive));
        final RuntimeException error = assertThrows(RuntimeException.class, download::verifyAndParse);
        assertEquals("Failed to verify data hash", error.getMessage());
        assertEquals("Hash mismatch", error.getCause().getMessage());
    }

    @Test
    void rejectsTruncatedZipAndMissingManifestWithTheExistingParseError() throws Exception {
        final InMemoryContent missingManifest = new InMemoryContent();
        missingManifest.put("payload", new byte[]{1});
        final InMemoryContent truncatedContent = new InMemoryContent();
        truncatedContent.putStored("payload", new byte[1024]);
        final byte[] truncated = Arrays.copyOf(truncatedContent.toZip(), 100);
        for (final byte[] invalid : new byte[][]{truncated, missingManifest.toZip()}) {
            final var download = new ResourcePackDownloadTracker().add("pack", invalid.length, invalid.length, digest(invalid), false, PackType.Resources);
            assertTrue(download.acceptDataChunk(0, invalid));
            final RuntimeException error = assertThrows(RuntimeException.class, download::verifyAndParse);
            assertEquals("Failed to parse resource pack data", error.getMessage());
            if (invalid == truncated) {
                assertInstanceOf(IOException.class, error.getCause());
            } else {
                assertInstanceOf(IllegalStateException.class, error.getCause().getCause());
                assertEquals("Missing manifest.json", error.getCause().getCause().getMessage());
            }
        }
    }

    @Test
    void synchronousCompatibilityMethodStillReturnsTheDecodedPack() throws Exception {
        final byte[] archive = archive();
        final var download = new ResourcePackDownloadTracker().add("pack", archive.length, archive.length, digest(archive), false, PackType.Resources);
        assertArrayEquals(new byte[]{1, 2, 3}, download.processDataChunk(0, archive).content().get("payload"));
    }

    @Test
    void rejectedReplacementPreservesReceivedChunksAndTheirBudget() {
        final var tracker = new ResourcePackDownloadTracker(6);
        final var first = tracker.add("pack", 4, 2, new byte[32], false, PackType.Resources);
        assertFalse(first.acceptDataChunk(0, new byte[]{1, 2}));
        tracker.reserve(2);
        assertThrows(IllegalStateException.class, () -> tracker.add("pack", 5, 2, new byte[32], false, PackType.Resources));
        assertSame(first, tracker.get("pack"));
        assertThrows(IllegalStateException.class, () -> tracker.reserve(1));
        assertThrows(IllegalStateException.class, () -> tracker.add("pack", 0, 2, new byte[32], false, PackType.Resources));
        assertTrue(tracker.get("pack").acceptDataChunk(1, new byte[]{3, 4}));
        assertArrayEquals(new byte[]{1, 2, 3, 4}, first.data());

        tracker.add("pack", 1, 2, new byte[32], false, PackType.Resources);
        tracker.reserve(3);
        assertThrows(IllegalStateException.class, () -> tracker.reserve(1));
    }

    @Test
    void packsOfOneConnectionShareTheDownloadLimitBeforeAllocating() {
        final var tracker = new ResourcePackDownloadTracker(100);
        tracker.add("first", 60, 10, new byte[32], false, PackType.Resources);
        assertThrows(IllegalStateException.class, () -> tracker.add("second", 41, 10, new byte[32], false, PackType.Resources));
        assertNull(tracker.get("second"));
        // A repeated data info replaces the earlier allocation instead of adding to it.
        tracker.add("first", 60, 10, new byte[32], false, PackType.Resources);
        tracker.reserve(40);
        assertThrows(IllegalStateException.class, () -> tracker.reserve(1));
        assertThrows(IllegalStateException.class, () -> tracker.add("negative", -1, 10, new byte[32], false, PackType.Resources));
        assertThrows(IllegalStateException.class, () -> tracker.add("empty", 0, 0, new byte[32], false, PackType.Resources));
    }

    private static byte[] archive() throws Exception {
        final InMemoryContent content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":3,\"header\":{\"uuid\":\"" + UUID.randomUUID()
                + "\",\"version\":\"1.0.0\",\"name\":\"test\"}}");
        content.put("payload", new byte[]{1, 2, 3});
        return content.toZip();
    }

    private static byte[] digest(final byte[] data) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(data);
    }

    private static final class PackProtocol extends BedrockProtocol {
        private PackProtocol() {
            ResourcePackPackets.register(this);
        }

        private void receive(final PacketWrapperImpl packet) throws Exception {
            this.clientboundMappings.mappedPacket(State.PLAY, packet.getId()).handler().handle(packet);
        }
    }

}
