/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;

/** Target-verified Molang reads from the actor's typed integer metadata, without Java entity substitutions. */
public final class NativeActorIntegerQueries {

    private static final Map<String, ActorDataIds> FIELDS = Map.of(
            "skin_id", ActorDataIds.SKIN_ID, "trade_tier", ActorDataIds.TRADE_TIER,
            "max_trade_tier", ActorDataIds.MAX_TRADE_TIER,
            "structural_integrity", ActorDataIds.STRUCTURAL_INTEGRITY);

    private NativeActorIntegerQueries() {
    }

    public static Set<String> names() {
        return FIELDS.keySet();
    }

    /** A null view is unavailable in older channel revisions; an empty view has native zero defaults. */
    public static Map<String, Float> values(final Map<ActorDataIds, Integer> metadata) {
        if (metadata == null) {
            return Map.of();
        }
        final Map<String, Float> values = new HashMap<>();
        FIELDS.forEach((name, id) -> values.put(name, metadata.getOrDefault(id, 0).floatValue()));
        return Map.copyOf(values);
    }

}
