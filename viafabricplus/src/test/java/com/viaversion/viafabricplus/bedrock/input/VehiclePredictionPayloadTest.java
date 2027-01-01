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
package com.viaversion.viafabricplus.bedrock.input;

import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.raphimc.viabedrock.api.model.VehiclePrediction;
import net.raphimc.viabedrock.api.model.VehiclePredictionContext;
import net.raphimc.viabedrock.protocol.model.Position3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

final class VehiclePredictionPayloadTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void transportsContextAndCompletedMotionThroughActualFabricCodecs() {
        final var context = context();
        final var prediction = new VehiclePrediction(7, context, new Position3f(7, 63, -9), new Position3f(-.125F, .25F, .375F));
        final var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            VehiclePredictionContextPayload.CODEC.encode(buffer, new VehiclePredictionContextPayload(context));
            assertEquals(context, VehiclePredictionContextPayload.CODEC.decode(buffer).context());
            assertFalse(buffer.isReadable());
            buffer.clear();
            VehiclePredictionPayload.CODEC.encode(buffer, new VehiclePredictionPayload(prediction));
            final var decoded = VehiclePredictionPayload.CODEC.decode(buffer).prediction();
            assertEquals(prediction, decoded);
            assertEquals(-17L, decoded.context().vehicle().uniqueId());
            assertEquals(23L, decoded.context().vehicle().runtimeId());
            assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }
    }

    @Test
    void transportsClearAndRefusesTrailingContextOrFrameData() {
        final var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            final var clear = new VehiclePredictionContextPayload(new VehiclePredictionContext(8, null));
            VehiclePredictionContextPayload.CODEC.encode(buffer, clear);
            assertEquals(clear, VehiclePredictionContextPayload.CODEC.decode(buffer));
            buffer.clear();
            VehiclePredictionContextPayload.CODEC.encode(buffer, clear);
            buffer.writeByte(1);
            assertThrows(IllegalArgumentException.class, () -> VehiclePredictionContextPayload.CODEC.decode(buffer));
            buffer.clear();
            VehiclePredictionPayload.CODEC.encode(buffer, new VehiclePredictionPayload(new VehiclePrediction(8, context(),
                    new Position3f(0, 0, 0), new Position3f(0, 0, 0))));
            buffer.writeByte(1);
            assertThrows(IllegalArgumentException.class, () -> VehiclePredictionPayload.CODEC.decode(buffer));
        } finally {
            buffer.release();
        }
    }

    private static VehiclePredictionContext context() {
        return new VehiclePredictionContext(4, new VehiclePredictionContext.Identity(2, UUID.randomUUID(), UUID.randomUUID(), 23, -17));
    }

}
