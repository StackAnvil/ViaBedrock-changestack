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
package com.viaversion.viafabricplus.bedrock.render;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.raphimc.viabedrock.api.resourcepack.NativeActorLibrary;
import net.raphimc.viabedrock.api.resourcepack.BedrockResourcePackPayloads;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class BedrockAcceptedResourcesTest {

    @AfterEach
    void clear() {
        BedrockAcceptedResources.clear();
    }

    @Test
    void renderingAndClearingDoNotWaitForAnActorArchiveRead() throws Exception {
        final var started = new CountDownLatch(1);
        final var resume = new CountDownLatch(1);
        final var manager = (ResourceManager) Proxy.newProxyInstance(ResourceManager.class.getClassLoader(),
                new Class<?>[]{ResourceManager.class}, (_, method, _) -> {
                    if (!method.getName().equals("listPacks")) {
                        throw new AssertionError(method);
                    }
                    started.countDown();
                    resume.await();
                    return Stream.empty();
                });
        try {
            BedrockActorResources.prepare(manager);
            assertTrue(started.await(10, TimeUnit.SECONDS));
            assertTimeoutPreemptively(Duration.ofSeconds(2), () -> {
                assertNull(BedrockActorResources.get());
                BedrockActorResources.clear();
            });
        } finally {
            resume.countDown();
            BedrockActorResources.clear();
        }
    }

    @Test
    void consumersWhichAskDuringTheDecodeShareIt() throws Exception {
        final var owner = payloadResource(PackSource.SERVER, payloads((byte) 5), new AtomicInteger());
        final var reads = new AtomicInteger();
        final var started = new CountDownLatch(1);
        final var entered = new CountDownLatch(1);
        final var resume = new CountDownLatch(1);
        final var slow = (PackResources) Proxy.newProxyInstance(PackResources.class.getClassLoader(), new Class<?>[]{PackResources.class},
                (_, method, args) -> {
                    if (method.getName().equals("getResource")) {
                        if (reads.incrementAndGet() == 1) {
                            started.countDown();
                            resume.await();
                        }
                    }
                    return method.invoke(owner.source(), args);
                });
        final var manager = resources(List.of(new Resource(slow, () -> new ByteArrayInputStream(new byte[0]))));
        final var first = new FutureTask<>(() -> layersOf(manager));
        final var reader = Thread.ofPlatform().daemon().start(first);
        try {
            assertTrue(started.await(10, TimeUnit.SECONDS));
            final var second = new FutureTask<>(() -> {
                entered.countDown();
                return layersOf(manager);
            });
            final var waiter = Thread.ofPlatform().daemon().start(second);
            assertTrue(entered.await(10, TimeUnit.SECONDS), "Second consumer did not start");
            // A delayed worker must not pass by reading the snapshot after publication.
            final var threads = ManagementFactory.getThreadMXBean();
            final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (true) {
                assertEquals(1, reads.get(), "Second consumer read the packs again");
                final var info = threads.getThreadInfo(waiter.threadId());
                assertNotNull(info, "Second consumer finished before publication");
                if (info.getThreadState() == Thread.State.BLOCKED && info.getLockOwnerId() == reader.threadId()) {
                    break;
                }
                assertTrue(System.nanoTime() < deadline, "Second consumer did not contend with the decoder");
                Thread.sleep(5);
            }
            resume.countDown();
            assertSame(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
            assertEquals(1, reads.get());
        } finally {
            resume.countDown();
        }
    }

    private static List<NativeActorLibrary.Layer> layersOf(final ResourceManager manager) {
        try {
            return BedrockAcceptedResources.layers(manager);
        } catch (final IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    @Test
    void lateActorReadsCannotPopulateTheReloadedManager() throws Exception {
        final var content = archive((byte) 1);
        final var manager = resources(List.of(resource(PackSource.SERVER, content, new AtomicInteger())));
        final var stale = BedrockAcceptedResources.current();
        BedrockAcceptedResources.clear();
        stale.resolve(manager);
        content.set(archive((byte) 2).get());
        assertArrayEquals(new byte[]{2}, BedrockAcceptedResources.layers(manager).getLast().resources().get("textures/shared.png"));
    }

    @Test
    void sharesTheHighestAcceptedArchiveBetweenActorAndEffectConsumers() throws Exception {
        final var lowerOpens = new AtomicInteger();
        final var upperOpens = new AtomicInteger();
        final var localOpens = new AtomicInteger();
        final var manager = resources(List.of(resource(PackSource.SERVER, archive((byte) 1), lowerOpens),
                resource(PackSource.SERVER, archive((byte) 2), upperOpens),
                resource(PackSource.DEFAULT, archive((byte) 3), localOpens)));
        final var actors = BedrockAcceptedResources.layers(manager);
        final var effects = NativeActorLibrary.effects(BedrockAcceptedResources.layers(manager));
        assertSame(actors, BedrockAcceptedResources.layers(manager));
        assertEquals(List.of(false, true), actors.stream().map(NativeActorLibrary.Layer::server).toList());
        assertTrue(effects.getFirst().isEmpty());
        assertArrayEquals(new byte[]{2}, effects.getLast().get("textures/shared.png"));
        assertEquals(0, lowerOpens.get());
        assertEquals(1, upperOpens.get());
        assertEquals(0, localOpens.get());
    }

    @Test
    void reloadAndResourceManagerReplacementDiscardDecodedLayers() throws Exception {
        final var opens = new AtomicInteger();
        final var manager = resources(List.of(resource(PackSource.SERVER, archive((byte) 1), opens)));
        final var first = BedrockAcceptedResources.layers(manager);
        BedrockAcceptedResources.clear();
        // The reload reopens the accepted pack, and the decoded archive cache shares the unchanged layers.
        assertEquals(first, BedrockAcceptedResources.layers(manager));
        assertEquals(2, opens.get());
        final var replacement = resources(List.of(resource(PackSource.SERVER, archive((byte) 2), opens)));
        assertArrayEquals(new byte[]{2}, BedrockAcceptedResources.layers(replacement).getLast().resources().get("textures/shared.png"));
        assertEquals(3, opens.get());
    }

    @Test
    void retainsDecodeErrorsUntilReloadAndThenRetriesTheAcceptedArchive() throws Exception {
        final var opens = new AtomicInteger();
        final Content invalid = new InMemoryContent();
        invalid.putString("pack.mcmeta", "{");
        final var bytes = new AtomicReference<>(invalid);
        final var manager = resources(List.of(resource(PackSource.SERVER, bytes, opens)));
        assertThrows(IOException.class, () -> BedrockAcceptedResources.layers(manager));
        bytes.set(archive((byte) 4).get());
        assertThrows(IOException.class, () -> BedrockAcceptedResources.layers(manager));
        assertEquals(1, opens.get());
        BedrockAcceptedResources.clear();
        assertEquals(2, BedrockAcceptedResources.layers(manager).size());
        assertEquals(2, opens.get());
    }

    @Test
    void ignoresLocalResourcesAndAllowsNoAcceptedArchive() throws Exception {
        final var opens = new AtomicInteger();
        assertTrue(BedrockAcceptedResources.layers(resources(List.of())).isEmpty());
        assertTrue(BedrockAcceptedResources.layers(resources(List.of(resource(PackSource.DEFAULT, new AtomicReference<>(payloads((byte) 1)), opens)))).isEmpty());
        assertEquals(0, opens.get());
    }

    @Test
    void readsNestedBedrockPacksFromTheSameServerPackThatOwnsTheirMetadata() throws Exception {
        final Content source = payloads((byte) 7);
        final var ownerOpens = new AtomicInteger();
        final var overrideOpens = new AtomicInteger();
        final var manager = resources(List.of(payloadResource(PackSource.SERVER, source, ownerOpens),
                payloadResource(PackSource.DEFAULT, payloads((byte) 99), overrideOpens)));
        final var layers = BedrockAcceptedResources.layers(manager);
        assertArrayEquals(new byte[]{7}, layers.getLast().resources().get("textures/shared.png"));
        assertArrayEquals(new byte[]{42}, layers.getLast().sourceResources().get("future/context.custom"));
        assertEquals(0, overrideOpens.get());
        assertTrue(ownerOpens.get() > 0);
    }

    @Test
    void anotherPackCannotSupplyTheMissingReferencedBedrockPayload() throws Exception {
        final Content source = payloads((byte) 8);
        final Content missing = new InMemoryContent();
        missing.put("pack.mcmeta", source.get("pack.mcmeta"));
        final var overrideOpens = new AtomicInteger();
        final var manager = resources(List.of(payloadResource(PackSource.SERVER, missing, new AtomicInteger()),
                payloadResource(PackSource.DEFAULT, source, overrideOpens)));
        assertThrows(IOException.class, () -> BedrockAcceptedResources.layers(manager));
        assertEquals(0, overrideOpens.get());
    }

    @Test
    void decodedCacheCannotHideChangedPayloadBytesUnderTheSameMetadata() throws Exception {
        final Content source = payloads((byte) 9);
        assertFalse(BedrockAcceptedResources.layers(resources(List.of(payloadResource(PackSource.SERVER, source, new AtomicInteger())))).isEmpty());
        final String path = source.files(BedrockResourcePackPayloads.PAYLOAD_DIRECTORY, ".mcpack").getFirst();
        source.get(path)[0] ^= 1;
        final var replacement = resources(List.of(payloadResource(PackSource.SERVER, source, new AtomicInteger())));
        assertThrows(IOException.class, () -> BedrockAcceptedResources.layers(replacement));
    }

    private static Content payloads(final byte texture) throws IOException {
        final InMemoryContent content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"name\":\"test\",\"uuid\":\""
                + UUID.randomUUID() + "\",\"version\":[1,0,0]}}");
        content.put("textures/shared.png", new byte[]{texture});
        content.put("future/context.custom", new byte[]{42});
        return BedrockResourcePackPayloads.export(ProtocolConstants.BEDROCK_VERSION_NAME, List.of(new ResourcePack(content)), _ -> true);
    }

    private static Resource payloadResource(final PackSource source, final Content content, final AtomicInteger opens) {
        return resource(source, new AtomicReference<>(content), opens);
    }

    private static AtomicReference<Content> archive(final byte texture) throws IOException {
        final InMemoryContent lower = new InMemoryContent();
        final InMemoryContent upper = new InMemoryContent();
        for (final var content : List.of(lower, upper)) {
            content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"name\":\"test\",\"uuid\":\""
                    + UUID.randomUUID() + "\",\"version\":[1,0,0]}}");
        }
        upper.put("textures/shared.png", new byte[]{texture});
        final var packs = List.of(new ResourcePack(lower), new ResourcePack(upper));
        return new AtomicReference<>(BedrockResourcePackPayloads.export(ProtocolConstants.BEDROCK_VERSION_NAME, packs, pack -> pack == packs.getLast()));
    }

    private static Resource resource(final PackSource source, final AtomicReference<Content> content, final AtomicInteger opens) {
        final var location = new PackLocationInfo("test", Component.empty(), source, Optional.empty());
        final var pack = (PackResources) Proxy.newProxyInstance(PackResources.class.getClassLoader(), new Class[]{PackResources.class}, (_, method, arguments) -> {
            if (method.getName().equals("location")) {
                return location;
            }
            final String path;
            if (method.getName().equals("getRootResource")) {
                path = String.join("/", (String[]) arguments[0]);
            } else if (method.getName().equals("getResource")) {
                final var id = (Identifier) arguments[1];
                path = "assets/" + id.getNamespace() + '/' + id.getPath();
            } else {
                return null;
            }
            final byte[] bytes = content.get().get(path);
            return bytes == null ? null : (IoSupplier<InputStream>) () -> {
                if (path.equals("pack.mcmeta")) {
                    opens.incrementAndGet();
                }
                return new ByteArrayInputStream(bytes);
            };
        });
        return new Resource(pack, () -> new ByteArrayInputStream(new byte[0]));
    }

    private static ResourceManager resources(final List<Resource> stack) {
        return (ResourceManager) Proxy.newProxyInstance(ResourceManager.class.getClassLoader(), new Class[]{ResourceManager.class}, (_, method, _) -> {
            if (method.getName().equals("listPacks")) {
                return stack.stream().map(Resource::source);
            }
            if (method.getName().equals("getResourceStack")) {
                return stack;
            }
            if (method.getName().equals("getResource")) {
                throw new AssertionError("Referenced payloads must use their owning pack");
            }
            return null;
        });
    }

}
