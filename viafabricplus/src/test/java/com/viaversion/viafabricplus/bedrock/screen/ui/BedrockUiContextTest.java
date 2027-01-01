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
package com.viaversion.viafabricplus.bedrock.screen.ui;

import com.viaversion.viafabricplus.bedrock.hud.BedrockHudVisibility;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import net.raphimc.viabedrock.api.model.HudVisibilityState;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.HudElement;
import com.viaversion.viafabricplus.bedrock.MinecraftFixture;
import java.util.List;
import java.util.Optional;
import com.viaversion.viafabricplus.bedrock.render.BedrockAcceptedResources;
import com.viaversion.viaversion.libs.gson.JsonObject;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.server.packs.PackResources;
import net.raphimc.viabedrock.api.resourcepack.ui.NativeUiContext;
import net.minecraft.server.packs.resources.ResourceManager;
import net.raphimc.viabedrock.api.resourcepack.NativeActorLibrary;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BedrockUiContextTest {

    @Test
    void ignoredHotbarControlsLeaveCustomRenderersAndTheExperienceBarAvailable() {
        final var program = new JsonUiProgram(List.of(Map.of("ui/hud_screen.json", """
                {"namespace":"hud","heart_renderer":{"ignored":true},"hunger_renderer":{"ignored":true},
                 "mob_effects_renderer":{"ignored":true},
                 "progress_text_label":{"ignored":true},"armor_renderer":{"ignored":false},
                 "bubbles_renderer":{"ignored":"(bad expression"}}
                """.getBytes(StandardCharsets.UTF_8))));
        try {
            BedrockUiContext.publish("a".repeat(64), program);
            assertTrue(BedrockHudVisibility.hiddenDefault(HudElement.Health));
            assertTrue(BedrockHudVisibility.hiddenDefault(HudElement.Hunger));
            assertTrue(BedrockHudVisibility.hiddenDefault(HudElement.StatusEffects));
            assertFalse(BedrockHudVisibility.hidden(HudElement.StatusEffects));
            assertFalse(BedrockHudVisibility.hiddenDefault(HudElement.Armor));
            assertFalse(BedrockHudVisibility.hiddenDefault(HudElement.AirBubbles));
            assertFalse(BedrockHudVisibility.hidden(HudElement.Health));
            assertTrue(BedrockHudVisibility.hiddenLevel());
            assertFalse(BedrockHudVisibility.hidden(HudElement.ProgressBar));

            BedrockHudVisibility.accept(new HudVisibilityState(Set.of(HudElement.Hunger.getValue())));
            BedrockUiContext.publish("b".repeat(64), new JsonUiProgram(List.of()));
            assertFalse(BedrockHudVisibility.hiddenDefault(HudElement.Health));
            assertTrue(BedrockHudVisibility.hiddenDefault(HudElement.Hunger));
            assertFalse(BedrockHudVisibility.hiddenLevel());
        } finally {
            BedrockUiContext.clear();
            BedrockHudVisibility.clear();
        }
    }

    @Test
    void unavailableProgramWithdrawsTheBackendConfirmation() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var client = mock(Minecraft.class);
        when(client.getConnection()).thenReturn(mock(ClientPacketListener.class));
        final int generation = BedrockUiContext.publish("c".repeat(64), new JsonUiProgram(List.of()));
        try (var _ = MinecraftFixture.use(client);
             var networking = mockStatic(ClientPlayNetworking.class)) {
            new BedrockUiContext().apply(null, mock(ResourceManager.class), null);
            assertNull(BedrockUiContext.program(generation));
            networking.verify(() -> ClientPlayNetworking.send(new NativeUiContextPayload(NativeUiContext.Confirmation.withdrawal())));
        }
    }

    @Test
    void matchingSourceIndexCannotReuseProgramWhenCurrentPayloadsAreRejected() throws Exception {
        final var resources = mock(ResourceManager.class);
        final var index = new JsonObject();
        index.addProperty("fixture", "ui-program-reuse-validation");
        final var source = new BedrockAcceptedResources.Source(mock(PackResources.class), index);
        final var archive = mock(NativeActorLibrary.Archive.class);
        when(archive.layers()).thenReturn(List.of());
        try (var accepted = mockStatic(BedrockAcceptedResources.class)) {
            accepted.when(() -> BedrockAcceptedResources.source(resources)).thenReturn(source);
            accepted.when(() -> BedrockAcceptedResources.archive(source)).thenReturn(Optional.of(archive), Optional.empty());
            final var listener = new BedrockUiContext();
            assertNotNull(listener.prepare(resources, null));
            // The advertised index is unchanged, but the current source owner did not supply accepted bytes.
            assertNull(listener.prepare(resources, null));
        }
    }

    @Test
    void replacementAndDisconnectPreventResolutionWithAnEarlierProgram() {
        final var first = new JsonUiProgram(List.of());
        final int before = BedrockUiContext.publish("a".repeat(64), first);
        assertSame(first, BedrockUiContext.program(before));
        final var replacement = new JsonUiProgram(List.of());
        final int after = BedrockUiContext.publish("b".repeat(64), replacement);
        assertNull(BedrockUiContext.program(before));
        assertSame(replacement, BedrockUiContext.program(after));
        BedrockUiContext.clear();
        assertNull(BedrockUiContext.program(after));
        // A reconnect with identical sources still gets another generation.
        final int reconnect = BedrockUiContext.publish("b".repeat(64), replacement);
        assertNotEquals(after, reconnect);
        assertNull(BedrockUiContext.program(after));
        assertSame(replacement, BedrockUiContext.program(reconnect));
        BedrockUiContext.clear();
    }

}
