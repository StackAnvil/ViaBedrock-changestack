/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.api.type.Types;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.model.CameraInstruction;
import net.raphimc.viabedrock.protocol.storage.CameraEffectsStorage;

public final class CameraPackets {

    public static void register(final BedrockProtocol protocol) {
        protocol.registerClientbound(ClientboundBedrockPackets.CAMERA_INSTRUCTION, null, wrapper -> {
            wrapper.cancel();
            final CameraInstruction instruction = wrapper.read(CameraInstruction.TYPE);
            if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                throw new IllegalArgumentException("Unexpected camera instruction fields");
            }
            try {
                wrapper.user().get(CameraEffectsStorage.class).apply(instruction);
            } catch (final IllegalArgumentException exception) {
                ViaBedrock.getPlatform().getLogger().warning("Ignoring invalid camera effect: " + exception.getMessage());
            }
        });
    }

    private CameraPackets() { }

}
