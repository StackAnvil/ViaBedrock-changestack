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
package com.viaversion.viafabricplus.bedrock.settings.base;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import com.viaversion.viafabricplus.bedrock.MinecraftFixture;
import com.viaversion.viafabricplus.bedrock.screen.FeelPresetScreen;
import com.viaversion.viafabricplus.api.settings.base.BooleanSetting;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viafabricplus.protocoltranslator.ProtocolTranslationImpl;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.raphimc.viabedrock.api.BedrockProtocolVersion;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class FeelPresetTest {

    @Test
    void upgradingJavaFeelKeepsNewFeaturesOffAndRespectsAnExplicitOverride() {
        final var profile = new JsonObject();
        profile.addProperty("always_use_java_hand", true);
        for (final var key : List.of("native_lighting", "native_inventory_screens", "screen_animations", "bedrock_fonts",
                "native_name_tags", "native_sidebar", "allow_camera_shake", "native_mouse_sensitivity")) {
            profile.addProperty(key, false);
        }
        final var titles = new FeelSetting(FeelFeature.NATIVE_TITLES);
        titles.read(profile);
        assertFalse(titles.isActive());
        titles.setActive(true);
        titles.write(profile);
        final var restored = new FeelSetting(FeelFeature.NATIVE_TITLES);
        restored.read(profile);
        assertTrue(restored.isActive());
        profile.addProperty("native_sidebar", true);
        final var mixed = new FeelSetting(FeelFeature.NATIVE_HOTBAR);
        mixed.read(profile);
        assertTrue(mixed.isActive());
    }

    @Test
    void mixedPresentationStaysNegotiatedUntilReconnectAndRevertingClearsTheWarning() {
        final var session = new FeelFeature.Session();
        final var selected = EnumSet.of(FeelFeature.NATIVE_TITLES, FeelFeature.NATIVE_HOTBAR);
        final var first = new Object();
        session.begin(first, selected::contains);
        selected.clear();
        selected.add(FeelFeature.NATIVE_CUSTOM_ENTITIES);
        session.begin(first, selected::contains);
        assertTrue(session.enabled(FeelFeature.NATIVE_TITLES, selected::contains));
        assertFalse(session.enabled(FeelFeature.NATIVE_CUSTOM_ENTITIES, selected::contains));
        assertFalse(session.enabled(FeelFeature.NATIVE_HOTBAR, selected::contains));
        assertTrue(session.pending(selected::contains));
        selected.clear();
        selected.add(FeelFeature.NATIVE_TITLES);
        assertFalse(session.pending(selected::contains));

        selected.clear();
        session.begin(new Object(), selected::contains);
        session.end(first);
        selected.add(FeelFeature.NATIVE_TITLES);
        assertFalse(session.enabled(FeelFeature.NATIVE_TITLES, selected::contains));
        assertTrue(session.pending(selected::contains));
    }

    @Test
    void cyclingSwitchesNativeLooksAndTheInvertedJavaHandTogether() {
        final var nativeScreens = new Toggle(true);
        final var javaHand = new Toggle(false);
        final var choices = List.of(new FeelPreset.Choice(nativeScreens, true), new FeelPreset.Choice(javaHand, false));
        assertEquals(FeelPreset.BEDROCK, FeelPreset.current(choices));

        FeelPreset.applyNext(choices);
        assertFalse(nativeScreens.isActive());
        assertTrue(javaHand.isActive());
        assertEquals(FeelPreset.JAVA, FeelPreset.current(choices));

        FeelPreset.applyNext(choices);
        assertTrue(nativeScreens.isActive());
        assertFalse(javaHand.isActive());
        assertEquals(FeelPreset.BEDROCK, FeelPreset.current(choices));
    }

    @Test
    void aManuallyChangedSettingMakesTheCustomMixThatCyclesBackToBedrock() {
        final var nativeScreens = new Toggle(true);
        final var nativeNameTags = new Toggle(false);
        final var choices = List.of(new FeelPreset.Choice(nativeScreens, true), new FeelPreset.Choice(nativeNameTags, true));
        assertNull(FeelPreset.current(choices));

        FeelPreset.applyNext(choices);
        assertTrue(nativeScreens.isActive());
        assertTrue(nativeNameTags.isActive());
    }

    @Test
    void firstJoinRemembersEitherChoiceWithoutOverwritingLaterChanges() {
        for (final var preset : FeelPreset.values()) {
            final var hand = new Toggle(false);
            final var choices = List.of(new FeelPreset.Choice(hand, false));
            final var profile = new JsonObject();
            final var first = new FeelPresetAction(Component::empty, () -> FeelPreset.applyNext(choices));
            assertFalse(first.needsChoice(ProtocolVersion.v1_21));
            first.write(profile);
            first.read(profile);
            assertTrue(first.needsChoice(BedrockProtocolVersion.BEDROCK_LATEST));

            first.choose(preset, choices);
            assertEquals(preset == FeelPreset.JAVA, hand.isActive());
            assertFalse(first.needsChoice(BedrockProtocolVersion.BEDROCK_LATEST));

            hand.setActive(!hand.isActive());
            first.write(profile);
            final var restored = new FeelPresetAction(Component::empty, () -> FeelPreset.applyNext(choices));
            restored.read(profile);
            assertFalse(restored.needsChoice(BedrockProtocolVersion.BEDROCK_LATEST));
            assertEquals(preset == FeelPreset.BEDROCK, hand.isActive());
        }
    }

    @Test
    void choosingInSettingsBeforeJoiningAlsoDismissesThePrompt() {
        final var hand = new Toggle(false);
        final var choices = List.of(new FeelPreset.Choice(hand, false));
        final var action = new FeelPresetAction(Component::empty, () -> FeelPreset.applyNext(choices));
        action.run();
        assertTrue(hand.isActive());
        assertFalse(action.needsChoice(BedrockProtocolVersion.BEDROCK_LATEST));
    }

    @Test
    void escapeReturnsToParentWithoutChoosingJavaAndReleasesConnector() throws ReflectiveOperationException {
        final var client = mock(Minecraft.class);
        final var gui = mock(Gui.class);
        MinecraftFixture.attachGui(client, gui);
        final var parent = mock(Screen.class);
        final var cancel = mock(Runnable.class);
        try (var _ = MinecraftFixture.use(client)) {
            final var prompt = new FeelPresetScreen(parent, preset -> fail("Escape selected " + preset), cancel);
            assertTrue(prompt.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false)));
            verify(gui).setScreen(parent);
            prompt.removed();
            verify(cancel).run();
        }
    }

    @Test
    void cancellingBeforeChannelCreationLeavesNoRollbackForTheNextDisconnect() {
        final var translation = new ProtocolTranslationImpl();
        final var bedrock = BedrockProtocolVersion.BEDROCK_LATEST;
        FeelPresetJoin.run(_ -> false, () -> {
            if (FeelPresetJoin.allowChange(bedrock, true)) {
                translation.setTargetVersion(bedrock, true);
            }
            assertTrue(FeelPresetJoin.cancelled());
        });
        translation.setTargetVersion(ProtocolVersion.v1_21);
        final var channel = new EmbeddedChannel();
        translation.injectionPreviousVersionHandler(channel);
        channel.finishAndReleaseAll();
        assertEquals(ProtocolVersion.v1_21, translation.targetVersion());
    }

    @Test
    void lateCancellationCannotUndoAnotherJoinToTheSameProtocol() {
        final var translation = new ProtocolTranslationImpl();
        final var bedrock = BedrockProtocolVersion.BEDROCK_LATEST;
        FeelPresetJoin.run(_ -> {
            FeelPresetJoin.run(_ -> true, () -> {
                if (FeelPresetJoin.allowChange(bedrock, true)) {
                    translation.setTargetVersion(bedrock, true);
                }
                assertFalse(FeelPresetJoin.cancelled());
            });
            return false;
        }, () -> {
            assertFalse(FeelPresetJoin.allowChange(bedrock, true));
            assertTrue(FeelPresetJoin.cancelled());
        });
        assertEquals(bedrock, translation.targetVersion());
        assertFalse(FeelPresetJoin.cancelled());
    }

    private static final class Toggle implements BooleanSetting {
        private boolean active;

        private Toggle(final boolean active) {
            this.active = active;
        }

        @Override
        public boolean isActive() {
            return this.active;
        }

        @Override
        public void setActive(final boolean active) {
            this.active = active;
        }

        @Override
        public boolean defaultValue() {
            return true;
        }

        @Override
        public Component name() {
            return Component.empty();
        }

        @Override
        public void write(final JsonObject object) {
        }

        @Override
        public void read(final JsonObject object) {
        }
    }

}
