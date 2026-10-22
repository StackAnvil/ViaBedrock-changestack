/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.types.item;

import com.google.gson.JsonParser;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemVersion;
import net.raphimc.viabedrock.protocol.model.ItemRegistry;
import net.raphimc.viabedrock.protocol.model.ItemEntry;
import net.raphimc.viabedrock.protocol.model.ItemStackHeader;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.recipe.ItemRecipeKey;
import net.raphimc.viabedrock.api.chunk.blockstate.BlockItemDescriptor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;

class BedrockRecipeResultTypeTest {

    private static final NetworkItemStackContext CONTEXT = new NetworkItemStackContext() {
        private final ItemRegistry registry = new ItemRegistry(new ItemEntry[]{
            new ItemEntry("minecraft:stripped_oak_wood", -819, false, ItemVersion.Legacy, null)});

        @Override
        public BedrockItem createNetworkItem(final int identifier, final short metadata, final byte amount, final int runtimeId) {
            return this.registry.createNetworkItem(identifier, metadata, amount,
                    runtimeId != 0 ? new ItemStackHeader.Block(runtimeId, 64717) : null,
                    () -> new ItemStackHeader.Block(123, 64717));
        }

        @Override
        public ItemRecipeKey recipeKey(final BedrockItem item) {
            return this.registry.recipeKey(item, item.hasBlockState() ? new BlockItemDescriptor(1074, (short) 0) : null);
        }
    };

    @Test
    void decodesSignedWireCountsAndConstructsNativeBlockResults() {
        final int[][] counts = {
            {0, 0}, {1, 1}, {127, 127}, {128, 128}, {255, 255},
            {256, 0}, {257, 1}, {32767, 255}, {32768, 0}, {65535, 0}
        };
        final var codec = new BedrockRecipeResultType(0, CONTEXT);
        final var buffer = Unpooled.buffer();
        try {
            for (final int[] count : counts) {
                writeResult(buffer, count[0]);
                final var item = codec.read(buffer);
                assertEquals(count[1], item.amount());
                assertEquals(count[1] == 0, item.isEmpty());
                assertEquals(0, item.data());
                assertEquals(count[1] != 0, item.hasBlockState());
                assertEquals(count[1] != 0 ? 123 : 0, item.blockRuntimeId());
                assertFalse(buffer.isReadable());
                buffer.clear();
            }
        } finally {
            buffer.release();
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_RECIPE_REGISTRATION", matches = ".+")
    void matchesEveryNativeSignedWireCountConversion() throws Exception {
        final var root = Path.of(System.getenv("STACKANVIL_NATIVE_RECIPE_REGISTRATION"));
        final var fixture = JsonParser.parseString(Files.readString(root.resolve("recipe-result-count-reference.json"))).getAsJsonObject();
        final var digest = MessageDigest.getInstance("SHA-256");
        final var codec = new BedrockRecipeResultType(0, CONTEXT);
        final var buffer = Unpooled.buffer();
        try {
            for (int wire = 0; wire <= 0xFFFF; wire++) {
                writeResult(buffer, wire);
                final var item = codec.read(buffer);
                digest.update((byte) item.amount());
                assertEquals(item.amount() == 0, item.isEmpty());
                assertFalse(buffer.isReadable());
                buffer.clear();
            }
        } finally {
            buffer.release();
        }
        assertEquals(65536, fixture.get("cases").getAsInt());
        assertEquals(fixture.get("outputSha256").getAsString(), HexFormat.of().formatHex(digest.digest()));
    }

    private static void writeResult(final ByteBuf buffer, final int count) {
        BedrockTypes.VAR_INT.write(buffer, -819);
        buffer.writeShortLE(count);
        BedrockTypes.UNSIGNED_VAR_INT.write(buffer, 8);
        BedrockTypes.VAR_INT.write(buffer, 123);
        BedrockTypes.UNSIGNED_VAR_INT.write(buffer, 2);
        buffer.writeShortLE(0);
    }

}
