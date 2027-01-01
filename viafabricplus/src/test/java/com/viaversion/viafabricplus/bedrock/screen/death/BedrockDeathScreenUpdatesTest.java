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
package com.viaversion.viafabricplus.bedrock.screen.death;

import com.viaversion.viafabricplus.bedrock.injection.mixin.features.screen.DeathScreenAccess;
import com.viaversion.viafabricplus.bedrock.input.BedrockInputPermissions;
import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.MockedStatic;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BedrockDeathScreenUpdatesTest {

    private MockedStatic<Minecraft> singleton;

    @BeforeEach
    void client() {
        final var client = mock(Minecraft.class);
        this.singleton = mockStatic(Minecraft.class);
        this.singleton.when(Minecraft::getInstance).thenReturn(client);
    }

    @AfterEach
    void closeClient() {
        this.singleton.close();
    }

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void reasonChangesKeepTheExistingButtonDeadlineAndEnabledControls() throws Exception {
        final var fixture = new Fixture();
        final var screen = fixture.screen("Initial reason");
        final var button = mock(Button.class);
        button.active = false;
        screen.exitButtons().add(button);
        assertFalse(fixture.receive(null, screen), "The first death must still open a screen");
        for (int tick = 0; tick < 19; tick++) {
            screen.tick();
        }
        assertTrue(fixture.receive(screen, fixture.screen("Late reason")));
        assertEquals("Late reason", screen.bedrockDeathReason().getString());
        assertFalse(button.active);
        screen.tick();
        assertTrue(button.active, "A text update must not restart the existing button deadline");
        assertTrue(fixture.receive(screen, fixture.screen("")));
        assertEquals("", screen.bedrockDeathReason().getString());
        assertTrue(button.active, "Hiding the reason must retain enabled controls");
    }

    @Test
    void lateTextUpdatesTheRetainedScreenWithoutReplacingTheModalOrPendingRespawn() {
        final var fixture = new Fixture();
        final var screen = fixture.screen("Initial reason");
        assertFalse(fixture.receive(null, screen));
        final var confirmation = mock(Screen.class);
        assertTrue(fixture.receive(confirmation, fixture.screen("While confirming")));
        assertEquals("While confirming", screen.bedrockDeathReason().getString());
        assertTrue(fixture.receive(null, fixture.screen("While respawning")));
        assertEquals("While respawning", screen.bedrockDeathReason().getString());
    }

    @Test
    void adoptsThePlayersAlreadyOpenDeathScreenBeforeTheFirstReasonPacket() throws Exception {
        final var fixture = new Fixture();
        final var automatic = fixture.screen("");
        for (int tick = 0; tick < 9; tick++) {
            automatic.tick();
        }
        assertTrue(fixture.receive(automatic, fixture.screen("First reason")));
        assertEquals("First reason", automatic.bedrockDeathReason().getString());
        assertEquals(9, automatic.field("delayTicker"));
    }

    @Test
    void updatesTheVisibleReplacementInsteadOfAnOlderRetainedScreen() {
        final var fixture = new Fixture();
        final var old = fixture.screen("Original");
        assertFalse(fixture.receive(null, old));
        final var replacement = fixture.screen("Replacement");
        assertTrue(fixture.receive(replacement, fixture.screen("Current reason")));
        assertEquals("Current reason", replacement.bedrockDeathReason().getString());
        assertEquals("Original", old.bedrockDeathReason().getString());
    }

    @Test
    void respawnAndConnectionReplacementRetireOldReasonsEvenWhenPlayerIdsRepeat() {
        final var fixture = new Fixture();
        final var old = fixture.screen("Old death");
        assertFalse(fixture.receive(null, old));
        fixture.dead.set(false);
        fixture.updates.tick(fixture.owner, fixture.player);
        fixture.dead.set(true);
        final var next = fixture.screen("Next death");
        assertFalse(fixture.receive(null, next));
        assertEquals("Old death", old.bedrockDeathReason().getString());

        final var replacementOwner = fixture.listener();
        final var replacementPlayer = mock(LocalPlayer.class);
        when(replacementPlayer.isDeadOrDying()).thenReturn(true);
        when(replacementPlayer.getId()).thenReturn(7);
        fixture.updates.tick(replacementOwner, replacementPlayer);
        assertTrue(fixture.updates.receive(fixture.owner, replacementOwner, replacementPlayer, null,
            new TestDeathScreen("Stale packet", replacementPlayer)));
        final var current = new TestDeathScreen("Current death", replacementPlayer);
        assertFalse(fixture.updates.receive(replacementOwner, replacementOwner, replacementPlayer, null, current));
        assertEquals("Next death", next.bedrockDeathReason().getString());
        assertTrue(fixture.updates.receive(replacementOwner, replacementOwner, replacementPlayer, current,
            new TestDeathScreen("Current update", replacementPlayer)));
        assertEquals("Current update", current.bedrockDeathReason().getString());
    }

    @Test
    void automaticRespawnSendsOnceThenWaitsForTheLoadingStageAndRetryDeadline() {
        final var fixture = new Fixture();
        fixture.updates.respawn(fixture.owner, fixture.owner, fixture.player, null);
        for (int time = 0; time < 500; time += 50) {
            fixture.tick(time, null);
            fixture.updates.respawn(fixture.owner, fixture.owner, fixture.player, null);
        }
        verify(fixture.player).respawn();
        fixture.tick(500, null);
        fixture.tick(1499, null);
        verify(fixture.player).respawn();
        fixture.tick(1500, null);
        verify(fixture.player, times(2)).respawn();
        fixture.tick(2499, null);
        verify(fixture.player, times(2)).respawn();
        fixture.tick(2500, null);
        verify(fixture.player, times(3)).respawn();
    }

    @Test
    void pendingManualRespawnRetainsTheScreenReasonAndDeadlineThroughJavaReentry() {
        final var fixture = new Fixture();
        final var screen = fixture.screen("Initial reason");
        fixture.receive(null, screen);
        fixture.time = 1000;
        fixture.updates.respawn(fixture.owner, fixture.owner, fixture.player, screen);
        fixture.tick(1250, screen);
        assertTrue(fixture.receive(screen, fixture.screen("Late reason")));
        fixture.updates.respawn(fixture.owner, fixture.owner, fixture.player, screen);
        assertSame(screen, fixture.updates.automaticScreen(fixture.owner, fixture.player, fixture.screen("")));
        assertEquals("Late reason", screen.bedrockDeathReason().getString());
        fixture.tick(1500, screen);
        fixture.tick(2499, screen);
        verify(fixture.player).respawn();
        fixture.tick(2500, screen);
        verify(fixture.player, times(2)).respawn();
    }

    @Test
    void delayedTimerDeliveryDoesNotBurstObsoleteRespawnRequests() {
        final var fixture = new Fixture();
        fixture.updates.respawn(fixture.owner, fixture.owner, fixture.player, null);
        fixture.tick(5000, null);
        fixture.tick(5999, null);
        verify(fixture.player).respawn();
        fixture.tick(6000, null);
        verify(fixture.player, times(2)).respawn();
        fixture.tick(10000, null);
        fixture.tick(10999, null);
        verify(fixture.player, times(3)).respawn();
        fixture.tick(11000, null);
        verify(fixture.player, times(4)).respawn();
    }

    @Test
    void alivePlayerDisconnectedOwnerReplacementAndHiddenRouteCancelRetries() {
        for (int boundary = 0; boundary < 5; boundary++) {
            final var fixture = new Fixture();
            fixture.updates.respawn(fixture.owner, fixture.owner, fixture.player, null);
            fixture.tick(500, null);
            fixture.time = 1500;
            switch (boundary) {
                case 0 -> {
                    fixture.dead.set(false);
                    fixture.updates.tick(fixture.owner, fixture.player, null);
                }
                case 1 -> {
                    when(fixture.owner.getConnection().isConnected()).thenReturn(false);
                    fixture.updates.tick(fixture.owner, fixture.player, null);
                }
                case 2 -> fixture.updates.tick(fixture.listener(), fixture.player, null);
                case 3 -> fixture.updates.tick(fixture.owner, mock(LocalPlayer.class), null);
                case 4 -> fixture.updates.tick(fixture.owner, fixture.player, mock(Screen.class));
            }
            fixture.tick(10000, null);
            verify(fixture.player, description("Boundary " + boundary)).respawn();
        }
        final var fixture = new Fixture();
        fixture.updates.respawn(fixture.owner, fixture.owner, fixture.player, null);
        fixture.dead.set(false);
        fixture.tick(500, null);
        fixture.dead.set(true);
        fixture.updates.respawn(fixture.owner, fixture.owner, fixture.player, null);
        verify(fixture.player, times(2)).respawn();
    }

    @Test
    void commandBridgeDropsOldPlayerActionsAndLeavesJavaSessionsToTheirOriginalPath() {
        final var fixture = new Fixture();
        final var client = Minecraft.getInstance();
        client.player = fixture.player;
        when(client.getConnection()).thenReturn(fixture.owner);
        final var oldPlayer = mock(LocalPlayer.class);
        try (var permissions = mockStatic(BedrockInputPermissions.class)) {
            permissions.when(BedrockInputPermissions::isBedrockConnection).thenReturn(true);
            assertTrue(BedrockDeathScreenUpdates.requestRespawn(oldPlayer, null));
            verifyNoInteractions(oldPlayer);
            verify(fixture.player, never()).respawn();
            assertTrue(BedrockDeathScreenUpdates.requestRespawn(fixture.player, null));
            verify(fixture.player).respawn();
            permissions.when(BedrockInputPermissions::isBedrockConnection).thenReturn(false);
            assertFalse(BedrockDeathScreenUpdates.requestRespawn(fixture.player, null));
            verify(fixture.player).respawn();
        }
    }

    @Test
    void controlsAppearAfterOneSecondAndJavaWidgetRebuildsDoNotRestartTheStage() {
        final var fixture = new Fixture();
        final var screen = fixture.screen("Initial reason");
        screen.rebuild(0, false);
        for (int tick = 0; tick < BedrockDeathScreenStages.MESSAGE_TICKS; tick++) {
            assertFalse(BedrockDeathScreenStages.messageShown(screen, false), "Tick " + tick);
            screen.tickStage(false);
        }
        assertTrue(BedrockDeathScreenStages.messageShown(screen, false));
        for (int tick = BedrockDeathScreenStages.MESSAGE_TICKS; tick < BedrockDeathScreenStages.BUTTON_TICKS; tick++) {
            assertFalse(screen.exitButtons().getFirst().isVisible(), "Tick " + tick);
            screen.tickStage(false);
        }
        assertEquals(List.of("deathScreen.respawn", "menu.game"), screen.labels());
        assertTrue(screen.exitButtons().stream().allMatch(button -> button.isVisible() && button.active));

        // Java restarts delayTicker in init after a resize or when the game menu returns to the screen.
        screen.rebuild((int) screen.field("delayTicker"), false);
        assertTrue(screen.exitButtons().stream().allMatch(button -> button.isVisible() && button.active));
    }

    @Test
    void hardcorePlacesExitWorldAboveSpectateWorld() {
        final var fixture = new Fixture();
        final var screen = new TestDeathScreen("Reason", fixture.player, true);
        screen.rebuild(BedrockDeathScreenStages.BUTTON_TICKS, false);
        final var spectate = screen.exitButtons().get(0);
        final var exit = screen.exitButtons().get(1);
        assertEquals(List.of("deathScreen.spectate", "death_screen.viafabricplus.exit_world"), screen.labels());
        assertTrue(exit.getY() < spectate.getY(), "Exit world is the primary action");
        assertEquals("death_screen.viafabricplus.saving", key(BedrockDeathScreenStages.progress(screen)));
    }

    @Test
    void respawnRequestHidesTheContentThenShowsProgressAfterTheInitialWait() {
        final var fixture = new Fixture();
        final var client = Minecraft.getInstance();
        client.player = fixture.player;
        when(client.getConnection()).thenReturn(fixture.owner);
        final var screen = fixture.screen("Reason");
        screen.rebuild(BedrockDeathScreenStages.BUTTON_TICKS, false);
        fixture.updates.respawn(fixture.owner, fixture.owner, fixture.player, screen);
        assertTrue(BedrockDeathScreenUpdates.respawning(screen));
        screen.tickStage(true);
        assertFalse(BedrockDeathScreenStages.messageShown(screen, true));
        assertTrue(screen.exitButtons().stream().noneMatch(button -> button.isVisible() || button.active));
        assertFalse(BedrockDeathScreenUpdates.loading(screen));
        fixture.tick(500, screen);
        assertTrue(BedrockDeathScreenUpdates.loading(screen));
        assertEquals("death_screen.viafabricplus.respawning", key(BedrockDeathScreenStages.progress(screen)));
        verify(fixture.player).respawn();
    }

    @Test
    void gameMenuNeedsEnabledControlsAndReturnsToTheRetainedScreen() {
        final var fixture = new Fixture();
        final var screen = fixture.screen("Initial reason");
        screen.rebuild(BedrockDeathScreenStages.BUTTON_TICKS - 1, false);
        assertFalse(fixture.updates.gameMenu(fixture.owner, fixture.player, screen), "Controls are not shown yet");
        screen.tickStage(false);
        assertTrue(fixture.updates.gameMenu(fixture.owner, fixture.player, screen));
        assertTrue(fixture.receive(mock(Screen.class), fixture.screen("Late reason")), "The menu stays open");

        final var reentry = fixture.updates.automaticScreen(fixture.owner, fixture.player, fixture.screen(""));
        assertSame(screen, reentry, "Closing the menu returns to the same death screen");
        assertEquals("Late reason", screen.bedrockDeathReason().getString());

        fixture.updates.respawn(fixture.owner, fixture.owner, fixture.player, screen);
        assertFalse(fixture.updates.gameMenu(fixture.owner, fixture.player, screen), "A pending respawn keeps the route");
    }

    @Test
    void formsWaitBehindTheDeathScreenUntilThePlayerIsAliveAndInGame() {
        final var fixture = new Fixture();
        final var opened = new AtomicInteger();
        final var screen = fixture.screen("Reason");
        assertTrue(fixture.updates.deferForm(fixture.player, opened::incrementAndGet));
        fixture.tick(0, screen);
        assertEquals(0, opened.get(), "The death route outranks forms");

        final var respawned = mock(LocalPlayer.class);
        fixture.updates.tick(fixture.owner, respawned, mock(LevelLoadingScreen.class));
        assertEquals(0, opened.get(), "Java's terrain screen is still loading");
        fixture.updates.tick(fixture.owner, respawned, null);
        fixture.updates.tick(fixture.owner, respawned, null);
        assertEquals(1, opened.get());
        assertFalse(fixture.updates.deferForm(respawned, opened::incrementAndGet), "Alive players see forms at once");
    }

    @Test
    void closeFormRequestDropsTheFormHeldBehindTheDeathScreen() {
        final var fixture = new Fixture();
        final var opened = new AtomicInteger();
        fixture.updates.deferForm(fixture.player, opened::incrementAndGet);
        fixture.updates.clearForm();
        fixture.dead.set(false);
        fixture.updates.tick(fixture.owner, fixture.player, null);
        assertEquals(0, opened.get());
    }

    private static String key(final Component component) {
        return ((TranslatableContents) component.getContents()).getKey();
    }

    private static final class Fixture {
        private long time;
        private final BedrockDeathScreenUpdates updates = new BedrockDeathScreenUpdates(() -> this.time);
        private final ClientPacketListener owner = this.listener();
        private final LocalPlayer player = mock(LocalPlayer.class);
        private final AtomicBoolean dead = new AtomicBoolean(true);

        private Fixture() {
            when(this.player.isDeadOrDying()).thenAnswer(_ -> this.dead.get());
            when(this.player.getId()).thenReturn(7);
        }

        private ClientPacketListener listener() {
            final var listener = mock(ClientPacketListener.class, withSettings().extraInterfaces(BedrockDeathScreenUpdates.Owner.class));
            when(((BedrockDeathScreenUpdates.Owner) listener).bedrockDeathScreens()).thenReturn(this.updates);
            final var connection = mock(Connection.class);
            when(listener.getConnection()).thenReturn(connection);
            when(connection.isConnected()).thenReturn(true);
            return listener;
        }

        private TestDeathScreen screen(final String reason) {
            return new TestDeathScreen(reason, this.player);
        }

        private boolean receive(final Screen foreground, final TestDeathScreen incoming) {
            return this.updates.receive(this.owner, this.owner, this.player, foreground, incoming);
        }

        private void tick(final long time, final Screen foreground) {
            this.time = time;
            this.updates.tick(this.owner, this.player, foreground);
        }
    }

    /** Headless bridge for the fields supplied by DeathScreenAccess in the installed client. */
    private static final class TestDeathScreen extends DeathScreen implements DeathScreenAccess {
        private TestDeathScreen(final String reason, final LocalPlayer player) {
            this(reason, player, false);
        }

        private TestDeathScreen(final String reason, final LocalPlayer player, final boolean hardcore) {
            super(Component.literal(reason), hardcore, player);
        }

        /** Mirrors Java's rebuildWidgets plus the installed init injections. */
        private void rebuild(final int previousDelay, final boolean pending) {
            this.clearWidgets();
            this.init();
            BedrockDeathScreenStages.arrange(this, previousDelay, pending);
        }

        /** Mirrors Java's tick plus the installed tick injection. */
        private void tickStage(final boolean pending) {
            this.tick();
            BedrockDeathScreenStages.update(this, pending);
        }

        private List<String> labels() {
            return this.exitButtons().stream().map(button -> key(button.getMessage())).toList();
        }

        private Object field(final String name) {
            try {
                final Field field = DeathScreen.class.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(this);
            } catch (final ReflectiveOperationException error) {
                throw new AssertionError(error);
            }
        }

        @SuppressWarnings("unchecked")
        private List<Button> exitButtons() {
            return (List<Button>) this.field("exitButtons");
        }

        @Override
        public List<Button> bedrockDeathButtons() {
            return this.exitButtons();
        }

        @Override
        public int bedrockDeathDelay() {
            return (int) this.field("delayTicker");
        }

        @Override
        public void bedrockDeathDelay(final int delay) {
            this.set("delayTicker", delay);
        }

        @Override
        public LocalPlayer bedrockDeathPlayer() {
            return (LocalPlayer) this.field("player");
        }

        @Override
        public boolean bedrockDeathHardcore() {
            return (boolean) this.field("hardcore");
        }

        @Override
        public Component bedrockDeathReason() {
            return (Component) this.field("causeOfDeath");
        }

        @Override
        public void bedrockDeathReason(final Component reason) {
            this.set("causeOfDeath", reason);
        }

        private void set(final String name, final Object value) {
            try {
                final Field field = DeathScreen.class.getDeclaredField(name);
                field.setAccessible(true);
                field.set(this, value);
            } catch (final ReflectiveOperationException error) {
                throw new AssertionError(error);
            }
        }
    }

}
