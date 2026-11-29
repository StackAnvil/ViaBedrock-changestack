/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model;

import java.util.Map;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NativeActorIntegerQueriesTest {

    @Test
    void preservesSignedFloatConversionDefaultsAndUnavailableLegacyMetadata() {
        assertTrue(NativeActorIntegerQueries.values(null).isEmpty());
        final var empty = NativeActorIntegerQueries.values(Map.of());
        assertEquals(0F, empty.get("skin_id"));
        assertEquals(0F, empty.get("trade_tier"));
        assertEquals(0F, empty.get("max_trade_tier"));
        assertEquals(0F, empty.get("structural_integrity"));
        for (final int value : new int[]{0, 1, -1, 4, 5, 16777217, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            final var values = NativeActorIntegerQueries.values(Map.of(ActorDataIds.SKIN_ID, value, ActorDataIds.TRADE_TIER, value,
                    ActorDataIds.MAX_TRADE_TIER, -value, ActorDataIds.STRUCTURAL_INTEGRITY, value));
            assertEquals((float) value, values.get("skin_id"));
            assertEquals((float) value, values.get("trade_tier"));
            assertEquals((float) -value, values.get("max_trade_tier"));
            assertEquals((float) value, values.get("structural_integrity"));
            assertEquals(4, values.size());
            assertThrows(UnsupportedOperationException.class, values::clear);
        }
    }

}
