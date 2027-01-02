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
package net.raphimc.viabedrock.api.model;

import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import net.raphimc.viabedrock.protocol.model.CameraAimAssistData;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** Native packet-321 requests and their connection-scoped client context. BDS owns the resulting settings. */
public final class CameraAimAssistActivation {

    private long epoch = -1;
    private long preset = Long.MIN_VALUE;
    private Boolean allowed;
    private boolean frontView;

    /** A changed command snapshot does not reactivate the same camera or create a packet feedback loop. */
    public Request update(final long epoch, final CameraAimAssistView.Context camera, final CameraAimAssistData.Definitions definitions, final boolean allowed) {
        return this.update(epoch, camera, definitions, allowed, false);
    }

    public Request update(final long epoch, final CameraAimAssistView.Context camera, final CameraAimAssistData.Definitions definitions,
                          final boolean allowed, final boolean localFrontView) {
        final boolean front = camera == null && allowed && localFrontView;
        final long preset = camera == null ? -1 : camera.presetIndex();
        if (this.epoch == epoch && this.preset == preset && this.frontView == front && Objects.equals(this.allowed, allowed)) {
            return null;
        }
        this.epoch = epoch;
        this.preset = preset;
        this.allowed = allowed;
        this.frontView = front;
        return request(camera, definitions, allowed);
    }

    /** The first preset table does not replace a local camera selected before registration. */
    public void registerPresets(final long epoch) {
        if (this.epoch == 0 && this.preset == -1) {
            this.epoch = epoch;
        }
    }

    public Request refresh(final long epoch, final CameraAimAssistView.Context camera, final CameraAimAssistData.Definitions definitions) {
        if (this.allowed == null || this.epoch != epoch || this.preset != (camera == null ? -1 : camera.presetIndex())) {
            return null;
        }
        return request(camera, definitions, this.allowed);
    }

    private static Request request(final CameraAimAssistView.Context camera, final CameraAimAssistData.Definitions definitions, final boolean allowed) {
        if (!allowed || camera == null || camera.preset().aimAssist() == null) {
            return new Request("", 1, allowed);
        }
        final var aim = camera.preset().aimAssist();
        final String name = aim.preset() == null ? "minecraft:aim_assist_default" : aim.preset();
        if (definitions.presets().stream().noneMatch(p -> p.name().equals(name))) {
            return null;
        }
        return new Request(camera.preset().name(), 0, true);
    }

    public static boolean allowed(final CameraAimAssistView.Context camera, final boolean localFirstPerson) {
        if (camera == null) {
            return perspectiveAllowed(localFirstPerson ? 0 : 1);
        }
        return switch (camera.base()) {
            case FIRST_PERSON -> perspectiveAllowed(0);
            case THIRD_PERSON, THIRD_PERSON_FRONT -> perspectiveAllowed(1);
            case FREE, FOLLOW_ORBIT, FIXED_BOOM -> perspectiveAllowed(null);
        };
    }

    static boolean perspectiveAllowed(final Integer option) {
        return option == null || option != 0;
    }

    public record Control(long viewSequence, boolean allowed, boolean frontView) {
        public static final String CHANNEL = "viabedrock:camera_aim_assist_control_v1";
        public static final Type<Control> TYPE = new Type<>(Control.class) {
            @Override
            public Control read(final ByteBuf b) {
                if (Types.VAR_INT.readPrimitive(b) != 1 || Types.VAR_INT.readPrimitive(b) != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) {
                    throw new IllegalArgumentException("Unsupported aim-assist control format");
                }
                final long sequence = b.readLong();
                final int perspective = b.readUnsignedByte();
                if (perspective > 2) {
                    throw new IllegalArgumentException("Invalid aim-assist control perspective");
                }
                final var control = new Control(sequence, perspective != 0, perspective == 2);
                if (b.isReadable()) {
                    throw new IllegalArgumentException("Unexpected aim-assist control fields");
                }
                return control;
            }

            @Override
            public void write(final ByteBuf b, final Control value) {
                Types.VAR_INT.writePrimitive(b, 1);
                Types.VAR_INT.writePrimitive(b, ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
                // Older v1 receivers read this byte as a boolean and accept both third-person views.
                b.writeLong(value.viewSequence).writeByte(value.frontView ? 2 : value.allowed ? 1 : 0);
            }
        };

        public Control(final long viewSequence, final boolean allowed) {
            this(viewSequence, allowed, false);
        }

        public Control {
            if (frontView && !allowed) {
                throw new IllegalArgumentException("Invalid front camera perspective");
            }
            if (viewSequence < 0) {
                throw new IllegalArgumentException("Invalid aim-assist view sequence");
            }
        }
    }

    public record Request(String cameraPreset, int action, boolean allowed) {
        public static final Type<Request> TYPE = new Type<>(Request.class) {
            @Override
            public Request read(final ByteBuf b) {
                final int length = BedrockTypes.UNSIGNED_VAR_INT.readPrimitive(b);
                if (length < 0 || length > 64 || length > b.readableBytes()) {
                    throw new IllegalArgumentException("Invalid aim-assist camera name length");
                }
                return new Request(b.readCharSequence(length, StandardCharsets.UTF_8).toString(), b.readUnsignedByte(), b.readBoolean());
            }

            @Override
            public void write(final ByteBuf b, final Request value) {
                final byte[] name = value.cameraPreset.getBytes(StandardCharsets.UTF_8);
                final int length = Math.min(64, name.length);
                BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(b, length);
                b.writeBytes(name, 0, length).writeByte(value.action).writeBoolean(value.allowed);
            }
        };

        public Request {
            Objects.requireNonNull(cameraPreset);
            if (cameraPreset.length() > 1024 || action < 0 || action > 255) {
                throw new IllegalArgumentException("Invalid aim-assist activation request");
            }
        }
    }

}
