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

import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.exception.InformativeException;
import net.pistonmaster.stackanvil.camera.CameraShakeState;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.CameraShakeAction;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.CameraShakeType;
import net.raphimc.viabedrock.protocol.model.CameraAimAssistData;
import net.raphimc.viabedrock.protocol.model.CameraAimAssistRegistry;
import net.raphimc.viabedrock.protocol.model.CameraInstruction;
import net.raphimc.viabedrock.protocol.model.CameraPreset;
import net.raphimc.viabedrock.protocol.model.CameraPresetRegistry;
import net.raphimc.viabedrock.protocol.model.CameraSplineDefinition;
import net.raphimc.viabedrock.protocol.model.CameraSplineRegistry;
import net.raphimc.viabedrock.protocol.storage.CameraEffectsStorage;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.util.function.BiConsumer;
import java.util.function.Function;

public final class CameraPackets {

    public static void register(final BedrockProtocol protocol) {
        registerUpdate(protocol, ClientboundBedrockPackets.CONTROL_SCHEME_SET, wrapper -> wrapper.read(Types.UNSIGNED_BYTE),
                (storage, scheme) -> storage.setControlScheme(scheme));
        registerAimAssist(protocol, ClientboundBedrockPackets.CAMERA_AIM_ASSIST, CameraAimAssistData.Command.TYPE, CameraAimAssistRegistry::submit);
        registerAimAssist(protocol, ClientboundBedrockPackets.CAMERA_AIM_ASSIST_PRESETS, CameraAimAssistData.Definitions.TYPE, CameraAimAssistRegistry::apply);
        registerAimAssist(protocol, ClientboundBedrockPackets.CAMERA_AIM_ASSIST_ACTOR_PRIORITY, CameraAimAssistData.ActorPriorities.TYPE, CameraAimAssistRegistry::apply);
        registerUpdate(protocol, ClientboundBedrockPackets.CAMERA_SPLINE, wrapper -> wrapper.read(CameraSplineDefinition.LIST_TYPE),
                (storage, definitions) -> storage.setSplines(new CameraSplineRegistry(definitions)));
        registerUpdate(protocol, ClientboundBedrockPackets.CAMERA_PRESETS, wrapper -> wrapper.read(CameraPreset.LIST_TYPE), (storage, presets) -> {
            final CameraPresetRegistry registry = new CameraPresetRegistry(presets);
            storage.setPresets(registry);
            if (!registry.unresolved().isEmpty()) {
                ViaBedrock.getPlatform().getLogger().warning("Unresolved camera presets: " + registry.unresolved());
            }
        });
        registerUpdate(protocol, ClientboundBedrockPackets.CAMERA_SHAKE, CameraPackets::readShake, CameraEffectsStorage::applyShake);
        registerUpdate(protocol, ClientboundBedrockPackets.CAMERA_INSTRUCTION, wrapper -> wrapper.read(CameraInstruction.TYPE), CameraEffectsStorage::apply);
    }

    private static CameraShakeState.Command readShake(final PacketWrapper wrapper) {
        final float intensity = wrapper.read(BedrockTypes.FLOAT_LE);
        final float duration = wrapper.read(BedrockTypes.FLOAT_LE);
        final int type = wrapper.read(Types.UNSIGNED_BYTE);
        final int action = wrapper.read(Types.UNSIGNED_BYTE);
        if (action == CameraShakeAction.Stop.getValue()) {
            return new CameraShakeState.Command(true, 0, 0, 0);
        }
        if (action != CameraShakeAction.Add.getValue() || CameraShakeType.getByValue(type) == null
                || !Float.isFinite(intensity) || intensity <= 0 || !Float.isFinite(duration) || duration <= 0) {
            return null;
        }
        return new CameraShakeState.Command(false, type, intensity, duration);
    }

    private static <T> void registerAimAssist(final BedrockProtocol protocol, final ClientboundBedrockPackets packet, final Type<T> type,
                                              final BiConsumer<CameraAimAssistRegistry, T> apply) {
        registerUpdate(protocol, packet, wrapper -> wrapper.read(type), (storage, data) -> apply.accept(storage.aimAssist(), data));
    }

    private static <T> void registerUpdate(final BedrockProtocol protocol, final ClientboundBedrockPackets packet,
                                           final Function<PacketWrapper, T> decode, final BiConsumer<CameraEffectsStorage, T> apply) {
        protocol.registerClientbound(packet, null, wrapper -> {
            wrapper.cancel();
            final T update;
            try {
                update = decode.apply(wrapper);
                if (update == null || wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    return;
                }
            } catch (final InformativeException | IllegalArgumentException malformed) {
                // A partial update must leave the active camera and its registries intact.
                return;
            }
            try {
                apply.accept(wrapper.user().get(CameraEffectsStorage.class), update);
            } catch (final IllegalArgumentException exception) {
                ViaBedrock.getPlatform().getLogger().warning("Ignoring invalid " + packet + " update: " + exception.getMessage());
            }
        });
    }

    private CameraPackets() { }

}
