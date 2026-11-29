/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.provider;

import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.api.model.NativeSkinFragment;
import net.raphimc.viabedrock.protocol.model.SkinData;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StartGameSkinRestrictionTest {

    @Test
    void untrustedCustomSkinShowsTheDefaultSkinWhenCustomSkinsAreDisabled() {
        final SkinData custom = skin(false, "False");

        final SkinData shown = SkinProvider.displayedSkin(custom, false, true);

        assertNull(shown.skinData());
        assertEquals("", shown.skinId());
        assertEquals("True", shown.trustedSkinFlag());
        assertSame(custom, SkinProvider.displayedSkin(custom, true, false));
    }

    @Test
    void trustedCustomSkinKeepsItsAppearanceWhenCustomSkinsAreDisabled() {
        final SkinData trusted = skin(false, "True");

        assertSame(trusted, SkinProvider.displayedSkin(trusted, false, true));
    }

    @Test
    void personaFollowsOnlyThePersonaRestriction() {
        final SkinData persona = skin(true, "True");

        assertSame(persona, SkinProvider.displayedSkin(persona, false, true));
        assertNull(SkinProvider.displayedSkin(persona, true, false).skinData());
    }

    @Test
    void defaultSkinSurvivesTheNativeSkinTransport() {
        final byte[] encoded = NativeSkinFragment.encode(SkinProvider.DEFAULT_SKIN);
        final SkinData decoded = BedrockTypes.SKIN.read(Unpooled.wrappedBuffer(encoded));

        assertNull(decoded.skinData());
        assertFalse(decoded.persona());
        assertEquals("True", decoded.trustedSkinFlag());
    }

    private static SkinData skin(final boolean persona, final String trustedSkinFlag) {
        return new SkinData("custom", "{}", new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB), List.of(), null,
                "{}", "1.0.0", "", false, persona, false, false, "", "custom-full", "Wide", "#0",
                List.of(), List.of(), false, trustedSkinFlag, "");
    }

}
