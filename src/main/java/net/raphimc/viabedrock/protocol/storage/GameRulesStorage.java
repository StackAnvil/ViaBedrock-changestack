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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StoredObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.State;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.java.EntityEvent;
import net.raphimc.viabedrock.protocol.data.enums.java.GameEventType;
import net.raphimc.viabedrock.protocol.model.GameRule;
import net.raphimc.viabedrock.protocol.packet.WorldPackets;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;

public class GameRulesStorage extends StoredObject {

    // Maybe important: recipesUnlock, showRecipeMessages, showBorderEffect

    private final Map<String, Object> gameRules;
    private final Map<String, GameRule> receivedGameRules = new HashMap<>();

    public GameRulesStorage(final UserConnection user, final GameRule[] gameRules) {
        this(user, gameRules, BedrockProtocol.MAPPINGS.getBedrockGameRules());
    }

    GameRulesStorage(final UserConnection user, final GameRule[] gameRules, final Map<String, Object> defaults) {
        super(user);
        this.gameRules = new HashMap<>(defaults);

        this.updateGameRules(gameRules);
    }

    public void updateGameRules(final GameRule[] gameRules) {
        final State state = this.user().getProtocolInfo().getServerState();
        for (GameRule gameRule : gameRules) {
            // Native rule names use ASCII case folding. Unicode lookalikes must not alias known rules.
            if (gameRule.value() != null && gameRule.name().chars().allMatch(ch -> ch < 128)) {
                final String name = gameRule.name().toLowerCase(Locale.ROOT);
                final Object previousValue = this.gameRules.get(name);
                if (previousValue == null) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received unknown game rule: " + gameRule.name());
                    continue;
                }
                // Protocol 2259 registers only boolean and integer rules. JSON defaults use Number.
                if (previousValue instanceof Boolean && !(gameRule.value() instanceof Boolean)
                        || previousValue instanceof Number && !(gameRule.value() instanceof Integer)) {
                    continue;
                }

                this.receivedGameRules.put(name, gameRule);
                this.gameRules.put(name, gameRule.value());
                if (!previousValue.equals(gameRule.value()) && state == State.PLAY) {
                    if (gameRule.name().equalsIgnoreCase("showTags")) {
                        this.refreshItemDescriptions();
                    } else if (gameRule.name().equalsIgnoreCase("showCoordinates") && ViaBedrock.getConfig().shouldTranslateShowCoordinatesGameRule()) {
                        final ClientPlayerEntity clientPlayer = this.user().get(EntityTracker.class).getClientPlayer();
                        PacketFactory.sendJavaEntityEvent(this.user(), clientPlayer, (boolean) gameRule.value() ? EntityEvent.FULL_DEBUG_INFO : EntityEvent.REDUCED_DEBUG_INFO);
                    } else if (gameRule.name().equalsIgnoreCase("doImmediateRespawn")) {
                        PacketFactory.sendJavaGameEvent(this.user(), GameEventType.IMMEDIATE_RESPAWN, (boolean) gameRule.value() ? 1F : 0F);
                    } else if (gameRule.name().equalsIgnoreCase("showDeathMessages")) {
                        PacketFactory.sendJavaDeathMessage(this.user());
                    } else if (gameRule.name().equalsIgnoreCase("doLimitedCrafting")) {
                        PacketFactory.sendJavaGameEvent(this.user(), GameEventType.LIMITED_CRAFTING, (boolean) gameRule.value() ? 1F : 0F);
                    } else if (gameRule.name().equalsIgnoreCase("doDayLightCycle")) {
                        WorldPackets.updateDayCycle(this.user(), (boolean) gameRule.value());
                    }
                }
            }
        }
    }

    private void refreshItemDescriptions() {
        // The server can change what tooltips show without sending replacement stacks.
        final InventoryTracker inventory = this.user().get(InventoryTracker.class);
        if (inventory == null) {
            return;
        }
        PacketFactory.sendJavaContainerSetContent(this.user(), inventory.getInventoryContainer());
        final var menu = inventory.getCurrentContainer();
        if (menu != null && !(menu instanceof InventoryContainer)) {
            PacketFactory.sendJavaContainerSetContent(this.user(), menu);
        }
    }

    public <T> T getGameRule(final String name) {
        return (T) this.gameRules.get(name.toLowerCase(Locale.ROOT));
    }

    public Map<String, String> getJavaGameRuleValues() {
        return GameRuleMappings.toJavaValues(this.receivedGameRules.values());
    }

    public String toBedrockGameRuleCommand(final int javaId, final String value) {
        return GameRuleMappings.command(this.receivedGameRules, javaId, value);
    }

}
