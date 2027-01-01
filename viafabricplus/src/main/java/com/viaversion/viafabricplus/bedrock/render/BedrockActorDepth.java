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

import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/** Material depth uses native near-zero depth; Java pipelines use reversed depth. */
public record BedrockActorDepth(CompareOp comparison, boolean write) {

    // Native materials default to depthFunc Less: the 1.26.60.5 material constructor (0x144df1f90) stores 3 at +0x18a,
    // and the comparison name table (0x1456e14c0) maps 3 to Less. Java pipelines use reversed depth.
    public static final BedrockActorDepth DEFAULT = new BedrockActorDepth(CompareOp.GREATER_THAN, true);
    public static final BedrockActorDepth DISABLED = new BedrockActorDepth(null, false);

    public BedrockActorDepth {
        if (comparison == null && write) {
            throw new IllegalArgumentException("Disabled depth testing cannot write depth");
        }
    }

    public static Optional<BedrockActorDepth> read(final String function, final Set<String> states) {
        final CompareOp comparison = switch (function) {
            case "Always" -> CompareOp.ALWAYS_PASS;
            case "Equal" -> CompareOp.EQUAL;
            case "NotEqual" -> CompareOp.NOT_EQUAL;
            case "Less" -> CompareOp.GREATER_THAN;
            case "LessEqual" -> CompareOp.GREATER_THAN_OR_EQUAL;
            case "Greater" -> CompareOp.LESS_THAN;
            case "GreaterEqual" -> CompareOp.LESS_THAN_OR_EQUAL;
            default -> null;
        };
        if (comparison == null) {
            return Optional.empty();
        }
        return Optional.of(states.contains("DisableDepthTest") ? DISABLED : new BedrockActorDepth(comparison, !states.contains("DisableDepthWrite")));
    }

    public Optional<DepthStencilState> state() {
        return this.comparison == null ? Optional.empty() : Optional.of(new DepthStencilState(this.comparison, this.write));
    }

    public String suffix() {
        return this.comparison == null ? "disabled" : this.comparison.name().toLowerCase(Locale.ROOT) + "_" + this.write;
    }

    /** A split emission pass sees the buffer after its body has written depth. */
    public boolean repeatable() {
        return !this.write || this.comparison == CompareOp.ALWAYS_PASS || this.comparison == CompareOp.EQUAL
                || this.comparison == CompareOp.GREATER_THAN_OR_EQUAL || this.comparison == CompareOp.LESS_THAN_OR_EQUAL
                || this.comparison == CompareOp.GREATER_THAN || this.comparison == CompareOp.LESS_THAN;
    }

    /** The comparison a later pass uses to land on the depth its body wrote; a strict test would reject that depth. */
    public static CompareOp repeated(final CompareOp comparison) {
        return switch (comparison) {
            case GREATER_THAN -> CompareOp.GREATER_THAN_OR_EQUAL;
            case LESS_THAN -> CompareOp.LESS_THAN_OR_EQUAL;
            default -> comparison;
        };
    }

}
