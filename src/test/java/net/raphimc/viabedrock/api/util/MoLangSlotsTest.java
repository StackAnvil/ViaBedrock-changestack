/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 ViaVersion and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.util;

import org.junit.jupiter.api.Test;
import org.redlance.mocha.runtime.value.StringValue;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MoLangSlotsTest {

    @Test
    void copiedMembersReadBackAndKeepTheTargetsOwnMembers() {
        final MoLangSlots source = new MoLangSlots();
        source.set(1, 2.5F);
        source.set(2, StringValue.of("y"));
        source.set(20, StringValue.of("x"));
        final MoLangSlots target = new MoLangSlots();
        target.set(3, 1F);

        target.putAll(source, value -> value);
        assertEquals(2.5F, target.number(1));
        assertEquals(1F, target.number(3));
        assertEquals("y", target.value(2).getAsString());
        assertEquals("x", target.value(20).getAsString());

        target.set(1, 4F);
        assertEquals(4F, target.number(1));
        assertEquals(2.5F, source.number(1));
    }

}
