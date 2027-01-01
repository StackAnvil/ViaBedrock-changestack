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
package net.raphimc.viabedrock.protocol.model;

import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class CameraInstructionTest {

    @Test
    void completeInstructionsPreserveAbsentAndFalseOptionsAndSignedActorIds() {
        final var vec = new CameraInstruction.Vec3(-3.25F, 80, 7.5F);
        final var set = new CameraInstruction.SetCamera(0xFFFFFFFFL, new CameraInstruction.Ease(31, 2), vec,
                new CameraInstruction.Vec2(25, -30), vec, new CameraInstruction.Vec2(1, 2), vec, false, true);
        final var spline = new CameraInstruction.Spline(5, 1, List.of(vec), List.of(new CameraInstruction.Progress(.25F, 2, "in_quad")),
                List.of(new CameraInstruction.Rotation(vec, 3, "linear")), "example:route", false);
        for (final long id : new long[]{Long.MIN_VALUE, -1, Long.MAX_VALUE}) {
            final var instruction = new CameraInstruction(set, false, new CameraInstruction.Fade(null, vec), new CameraInstruction.Target(vec, id),
                    true, new CameraInstruction.FieldOfView(30, .5F, "in_out_cubic", true), spline, id, false);
            final var buffer = Unpooled.buffer();
            try {
                CameraInstruction.TYPE.write(buffer, instruction);
                assertEquals(instruction, CameraInstruction.TYPE.read(buffer));
                assertFalse(buffer.isReadable());
            } finally {
                buffer.release();
            }
        }
    }

    @Test
    void rejectsUnboundedSplineCountsBeforeAllocation() {
        final var buffer = Unpooled.buffer();
        try {
            buffer.writeZero(6).writeBoolean(true).writeFloatLE(1).writeBoolean(false);
            BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(buffer, Integer.MAX_VALUE);
            assertThrows(IllegalArgumentException.class, () -> CameraInstruction.TYPE.read(buffer));
        } finally {
            buffer.release();
        }
    }

    @Test
    void matchingServerInstructionsConsumeEveryWireField() throws Exception {
        final String source = System.getenv("STACKANVIL_NATIVE_CAMERA_WIRE");
        assumeTrue(source != null);
        int count = 0;
        for (final String line : Files.readAllLines(Path.of(source))) {
            if (!line.contains(" bytes=")) {
                continue;
            }
            final String hex = line.split(" bytes=", 2)[1].split(" ", 2)[0];
            final var buffer = Unpooled.wrappedBuffer(HexFormat.of().parseHex(hex));
            final var output = Unpooled.buffer();
            try {
                final var instruction = CameraInstruction.TYPE.read(buffer);
                assertFalse(buffer.isReadable());
                CameraInstruction.TYPE.write(output, instruction);
                assertEquals(hex, HexFormat.of().formatHex(Types.REMAINING_BYTES.read(output)));
                count++;
            } finally {
                buffer.release();
                output.release();
            }
        }
        assertEquals(7, count);
    }

}
