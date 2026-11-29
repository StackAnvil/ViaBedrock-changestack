/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ActorEventEffectsTest {

    @Test
    void fleeingSquidsUseTheirOwnInkAndSquirtSound() {
        assertEquals(new EntityPackets.SquidInk("minecraft:squid_ink", "squid.ink_squirt", 20),
                EntityPackets.squidInk(EntityTypes26_3.SQUID, false));
        assertEquals(new EntityPackets.SquidInk("minecraft:glow_squid_ink", "glow_squid.ink_squirt", 13),
                EntityPackets.squidInk(EntityTypes26_3.GLOW_SQUID, true));
    }

    @Test
    void fleeingEventIsIgnoredForOtherActors() {
        // Only the native Squid and GlowSquid classes override the fleeing event.
        assertNull(EntityPackets.squidInk(EntityTypes26_3.COD, false));
    }

}
