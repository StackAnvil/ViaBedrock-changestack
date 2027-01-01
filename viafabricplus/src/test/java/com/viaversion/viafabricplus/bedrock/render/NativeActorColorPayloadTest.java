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

import io.netty.buffer.Unpooled;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.raphimc.viabedrock.api.model.NativeActorMessage;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class NativeActorColorPayloadTest {

    @Test
    void decodesNativeColorsAndReplacesThemWithUnknownContextOnLegacyPayloads() {
        final var uuid = UUID.randomUUID();
        final var snapshot = new NativeActorMessage.Snapshot(uuid, UUID.randomUUID(), false, 91,
                "minecraft:cat", "", .4F, Set.of(ActorFlags.BABY), 0, 0, null, Map.of(), -7L, 0L,
                Map.of(), new NativeActorMessage.Colors(14, 0));
        final var bytes = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        BedrockActorState.clear();
        try {
            NativeActorColorPayload.CODEC.encode(bytes, new NativeActorColorPayload(snapshot));
            final var received = NativeActorColorPayload.CODEC.decode(bytes);
            assertEquals(snapshot, received.message());
            BedrockActorState.apply(received.message(), null);
            final var colored = BedrockActorState.state(uuid);
            assertEquals(snapshot.colors(), colored.colors());
            bytes.clear();
            NativeActorMetadataPayload.CODEC.encode(bytes, new NativeActorMetadataPayload(snapshot));
            final var legacy = NativeActorMetadataPayload.CODEC.decode(bytes);
            BedrockActorState.apply(legacy.message(), null);
            assertNull(BedrockActorState.state(uuid).colors());
            assertEquals(snapshot.colors(), colored.colors());
            bytes.clear();
            NativeActorColorPayload.CODEC.encode(bytes, received);
            BedrockActorState.apply(NativeActorColorPayload.CODEC.decode(bytes).message(), null);
            assertEquals(snapshot, BedrockActorState.state(uuid));
        } finally {
            bytes.release();
            BedrockActorState.clear();
        }
    }

}
