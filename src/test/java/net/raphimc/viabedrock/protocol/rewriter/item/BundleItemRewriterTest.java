/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package net.raphimc.viabedrock.protocol.rewriter.item;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.data.FullMappings;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.container.dynamic.BundleContainer;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BundleItemRewriterTest {

    @BeforeAll
    static void initializeStructuredDataKeys() throws ClassNotFoundException {
        Class.forName(StructuredDataKey.class.getName());
    }

    @Test
    void zeroIdentityTranslatesContentsAndUpdatesWithoutChangingAnotherBundle() throws ReflectiveOperationException {
        final Fixture fixture = new Fixture();
        final BundleContainer zero = fixture.register(0);
        final BundleContainer one = fixture.register(1);
        final BedrockItem[] contents = BedrockItem.emptyArray(64);
        contents[0] = item(306, 4, 4);
        contents[1] = item(523, 3, 5);
        zero.setItems(contents);
        final BedrockItem[] otherContents = BedrockItem.emptyArray(64);
        otherContents[0] = item(331, 2, 6);
        one.setItems(otherContents);

        final Item[] translated = fixture.translate(bundle(0));
        assertEquals(2, translated.length);
        assertEquals(523, translated[0].identifier());
        assertEquals(3, translated[0].amount());
        assertEquals(306, translated[1].identifier());
        assertEquals(4, translated[1].amount());
        assertEquals(0, zero.requestSlotInfo(1, 5).container().dynamicId());

        zero.setItem(0, item(523, 3, 5));
        zero.setItem(1, BedrockItem.empty());
        assertEquals(1, fixture.translate(bundle(0)).length);
        assertEquals(523, fixture.translate(bundle(0))[0].identifier());
        assertEquals(331, fixture.translate(bundle(1))[0].identifier());
        assertEquals(6, one.getItem(0).netId());
    }

    @Test
    void missingOrMistypedIdentityDoesNotAliasTheZeroBundle() throws ReflectiveOperationException {
        final Fixture fixture = new Fixture();
        fixture.register(0);
        final BedrockItem item = new BedrockItem(864);
        assertNull(fixture.translate(item));
        item.setTag(new CompoundTag());
        assertNull(fixture.translate(item));
        item.tag().putByte("bundle_id", (byte) 0);
        assertNull(fixture.translate(item));
        item.tag().putLong("bundle_id", 0L);
        assertNull(fixture.translate(item));
        item.tag().putString("bundle_id", "0");
        assertNull(fixture.translate(item));
        assertNull(fixture.translate(bundle(2)));
        assertEquals(0, fixture.translate(bundle(0)).length);
    }

    @Test
    void dynamicWireIdentityDistinguishesZeroFromAbsenceAndKeepsAllUnsignedBits() {
        final FullContainerName absent = new FullContainerName(ContainerEnumName.DynamicContainer, null);
        assertNotEquals(absent, BundleContainer.storageContainerName(bundle(0)));
        for (final int id : new int[] {0, 1, Integer.MAX_VALUE, Integer.MIN_VALUE, -1}) {
            final FullContainerName name = BundleContainer.storageContainerName(bundle(id));
            assertEquals(ContainerEnumName.DynamicContainer, name.name());
            assertEquals(id, name.dynamicId());
            final ByteBuf buffer = Unpooled.buffer();
            try {
                BedrockTypes.FULL_CONTAINER_NAME.write(buffer, name);
                assertEquals(name, BedrockTypes.FULL_CONTAINER_NAME.read(buffer));
                assertEquals(0, buffer.readableBytes());
            } finally {
                buffer.release();
            }
        }
    }

    private static BedrockItem bundle(final int id) {
        final BedrockItem bundle = new BedrockItem(864);
        final CompoundTag tag = new CompoundTag();
        tag.putInt("bundle_id", id);
        bundle.setTag(tag);
        return bundle;
    }

    private static BedrockItem item(final int identifier, final int amount, final int networkId) {
        final BedrockItem item = new BedrockItem(identifier);
        item.setAmount(amount);
        item.setNetId(networkId);
        return item;
    }

    private static final class Fixture {
        private final Map<FullContainerName, BundleContainer> registry = new HashMap<>();
        private final UserConnection user;
        private final Map<Class<?>, Object> storage = new HashMap<>();

        private Fixture() {
            this.user = (UserConnection) Proxy.newProxyInstance(
                    UserConnection.class.getClassLoader(), new Class<?>[]{UserConnection.class},
                    (proxy, method, args) -> method.getName().equals("get") ? this.storage.get(args[0]) : null);
            this.storage.put(InventoryTracker.class, new InventoryTracker(this.user) {
                @Override
                public BundleContainer getDynamicContainer(final FullContainerName containerName) {
                    return Fixture.this.registry.get(containerName);
                }
            });
        }

        private BundleContainer register(final int id) {
            final FullContainerName name = new FullContainerName(ContainerEnumName.DynamicContainer, id);
            final BundleContainer container = new BundleContainer(this.user, name) {
                @Override
                public Item[] getJavaBundleItems() {
                    return Arrays.stream(this.getItems()).map(item -> item.isEmpty()
                            ? StructuredItem.empty()
                            : new StructuredItem(item.identifier(), item.amount(), new StructuredDataContainer()))
                            .toArray(Item[]::new);
                }
            };
            this.registry.put(name, container);
            return container;
        }

        private Item[] translate(final BedrockItem source) throws ReflectiveOperationException {
            final StructuredDataContainer data = new StructuredDataContainer();
            final FullMappings mappings = (FullMappings) Proxy.newProxyInstance(FullMappings.class.getClassLoader(),
                    new Class<?>[]{FullMappings.class}, (proxy, method, args) -> 0);
            final Field lookup = StructuredDataContainer.class.getDeclaredField("lookup");
            lookup.setAccessible(true);
            lookup.set(data, mappings);
            final Item result = new StructuredItem(1, 1, data);
            new BundleItemRewriter().toJava(this.user, source, result);
            return result.dataContainer().get(VersionedTypes.V26_3.structuredDataKeys().bundleContents);
        }

    }

}
