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

import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockShaderTintTest {

    @Test
    void scopesPreparedTintAcrossNestedJavaDrawsThreadsAndFailure() {
        final var tint = new BedrockActorTint(.2F, .7F, .4F, 0F);
        final var failure = new IllegalStateException();
        assertNull(BedrockShaderTint.current());
        BedrockShaderTint.bind(tint, () -> {
            assertSame(tint, BedrockShaderTint.current());
            assertNull(CompletableFuture.supplyAsync(BedrockShaderTint::current).join());
            assertSame(failure, assertThrows(IllegalStateException.class,
                () -> BedrockShaderTint.bind(null, () -> {
                    assertNull(BedrockShaderTint.current());
                    throw failure;
                })));
            assertSame(tint, BedrockShaderTint.current());
        });
        assertNull(BedrockShaderTint.current());
    }

}
