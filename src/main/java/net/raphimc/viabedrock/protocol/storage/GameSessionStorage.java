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

import com.vdurmont.semver4j.Semver;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.StoredObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.util.Key;
import com.viaversion.viaversion.libs.mcstructs.text.TextComponent;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.model.DimensionDefinition;
import net.raphimc.viabedrock.protocol.model.ServerBiomeRegistry;
import net.raphimc.viabedrock.protocol.model.BaseGameVersion;
import net.raphimc.viabedrock.protocol.data.JavaRegistries;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.GeneratorType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ChatRestrictionLevel;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.GameType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.Difficulty;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.SimulationType;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;

public class GameSessionStorage extends StoredObject {

    private String bedrockBaseGameVersionText = "";
    private CompoundTag javaRegistries;
    private ServerBiomeRegistry serverBiomes;
    private Map<Integer, Integer> customBiomeIds = Map.of();
    private final Map<String, DimensionDefinition> bedrockDimensionDefinitions = new HashMap<>();
    private final Set<String> availableEntityIdentifiers = new HashSet<>(BedrockProtocol.MAPPINGS.getBedrockEntities().keySet());
    private final Map<String, EntityTypes26_4> entityBaseTypes = new HashMap<>();
    private Semver bedrockVanillaVersion;
    private BaseGameVersion bedrockBaseGameVersion = BaseGameVersion.INVALID;
    private boolean flatGenerator;
    private int bedrockGenerator = GeneratorType.Undefined.getValue();
    private int movementRewindHistorySize;
    private GameType levelGameType;
    private SimulationType simulationType = SimulationType.Game;
    private final CopyOnWriteArrayList<BiConsumer<SimulationType, SimulationType>> simulationListeners = new CopyOnWriteArrayList<>();
    private Difficulty difficulty = Difficulty.Unknown;
    private long levelTime;
    private boolean hardcoreMode;
    private ChatRestrictionLevel chatRestrictionLevel;
    private boolean selfSigned;
    private boolean managedChat;
    private volatile StoreEntry storeEntry;
    private volatile String richPresenceId;
    private boolean emoteChatMuted;
    private boolean commandsEnabled;
    private boolean worldTemplateOptionLocked;
    private boolean offhandParity;
    private boolean inventoryServerAuthoritative;
    private boolean itemRegistryReceived;
    private boolean blockBreakingServerAuthoritative;
    private boolean soundServerAuthoritative;

    private volatile ServerStats serverStats;
    private volatile long entitlementRevision;
    private AdventureSettings adventureSettings;
    private TextComponent deathMessage;
    private String deathMessageSource;

    public GameSessionStorage(final UserConnection user) {
        super(user);

        this.bedrockDimensionDefinitions.put("minecraft:the_nether", new DimensionDefinition(0, 128, 0, false));
    }

    public void setSelfSigned(final boolean selfSigned) {
        this.selfSigned = selfSigned;
    }

    public StoreEntry getStoreEntry() {
        return this.storeEntry;
    }

    public void setStoreEntry(final StoreEntry storeEntry) {
        this.storeEntry = storeEntry;
    }

    public String getRichPresenceId() {
        return this.richPresenceId;
    }

    public void setRichPresenceId(final String richPresenceId) {
        this.richPresenceId = richPresenceId;
    }

    public void setManagedChat(final boolean managedChat) {
        this.managedChat = managedChat;
    }

    public boolean requiresChatSignIn() {
        return this.managedChat && this.selfSigned;
    }

    public boolean isEmoteChatMuted() {
        return this.emoteChatMuted;
    }

    public void setEmoteChatMuted(final boolean emoteChatMuted) {
        this.emoteChatMuted = emoteChatMuted;
    }

    public CompoundTag getJavaRegistries() {
        if (this.javaRegistries == null) {
            this.javaRegistries = JavaRegistries.createJavaRegistries(this, this.user().get(ResourcePackStorage.class));
        }
        return this.javaRegistries;
    }

    public CompoundTag getBedrockBiomeDefinitions() {
        return this.serverBiomes == null ? BedrockProtocol.MAPPINGS.getBedrockBiomeDefinitions() : this.serverBiomes.definitions();
    }

    public ServerBiomeRegistry getServerBiomes() {
        return this.serverBiomes;
    }

    public void setServerBiomes(final ServerBiomeRegistry registry) {
        this.serverBiomes = registry;
        final Map<Integer, Integer> ids = new HashMap<>();
        final int firstId = BedrockProtocol.MAPPINGS.getJavaBiomes().size();
        for (int id : registry.customBiomes().keySet()) {
            ids.put(id, firstId + ids.size());
        }
        this.customBiomeIds = ids;
        this.javaRegistries = null;
    }

    public Integer javaBiomeId(final int bedrockId) {
        final String name = BedrockProtocol.MAPPINGS.getBedrockBiomes().inverse().get(bedrockId);
        return name != null ? BedrockProtocol.MAPPINGS.getJavaBiomes().get(name) : this.customBiomeIds.get(bedrockId);
    }

    public Map<String, DimensionDefinition> getBedrockDimensionDefinitions() {
        return this.bedrockDimensionDefinitions;
    }

    public void putBedrockDimensionDefinition(final String dimensionIdentifier, final DimensionDefinition dimensionDefinition) {
        this.bedrockDimensionDefinitions.put(dimensionIdentifier, dimensionDefinition);
        this.javaRegistries = null;
    }

    public Set<String> getAvailableEntityIdentifiers() {
        return this.availableEntityIdentifiers;
    }

    public void addEntityIdentifiers(final CompoundTag identifiers) {
        for (final CompoundTag entry : identifiers.getListTag("idlist", CompoundTag.class)) {
            final String name = entry.getString("id", "");
            if (name.isEmpty()) {
                continue;
            }
            final String identifier = Key.namespaced(name);
            // The native actor factory skips names it already knows, including built-in actors.
            if (!this.availableEntityIdentifiers.add(identifier)) {
                continue;
            }
            final String base = entry.getString("bid", "");
            if (!base.isEmpty()) {
                final EntityTypes26_4 type = BedrockProtocol.MAPPINGS.getBedrockToJavaEntities().get(Key.namespaced(base));
                // A player requires a profile and the separate AddPlayer path.
                if (type != null && type != EntityTypes26_4.PLAYER) {
                    this.entityBaseTypes.put(identifier, type);
                }
            }
        }
    }

    public EntityTypes26_4 getEntityBaseType(final String identifier) {
        return this.entityBaseTypes.get(identifier);
    }

    public BaseGameVersion getBedrockBaseGameVersion() {
        return this.bedrockBaseGameVersion;
    }

    public void setBedrockBaseGameVersion(final BaseGameVersion bedrockBaseGameVersion) {
        this.bedrockBaseGameVersion = bedrockBaseGameVersion;
    }

    public Semver getBedrockVanillaVersion() {
        return this.bedrockVanillaVersion;
    }

    public void setBedrockVanillaVersion(final Semver bedrockVanillaVersion) {
        this.bedrockVanillaVersion = bedrockVanillaVersion;
    }

    public String getBedrockBaseGameVersionText() {
        return this.bedrockBaseGameVersionText;
    }

    public void setBedrockBaseGameVersionText(final String version) {
        this.bedrockBaseGameVersionText = version;
    }

    public int getBedrockGenerator() {
        return this.bedrockGenerator;
    }

    public void setBedrockGenerator(final int generator) {
        this.bedrockGenerator = generator;
    }

    public boolean isFlatGenerator() {
        return this.flatGenerator;
    }

    public void setFlatGenerator(final boolean flatGenerator) {
        this.flatGenerator = flatGenerator;
    }

    public int getMovementRewindHistorySize() {
        return this.movementRewindHistorySize;
    }

    public void setMovementRewindHistorySize(final int movementRewindHistorySize) {
        this.movementRewindHistorySize = movementRewindHistorySize;
    }

    public SimulationType getSimulationType() {
        return this.simulationType;
    }

    public AutoCloseable onSimulationTypeChange(final BiConsumer<SimulationType, SimulationType> listener) {
        this.simulationListeners.add(listener);
        return () -> this.simulationListeners.remove(listener);
    }

    public void setSimulationType(final SimulationType type) {
        if (type == null || type == SimulationType.INVALID || this.simulationType == type) {
            return;
        }
        // The native level notifies observers while the previous type is still active.
        for (final var listener : this.simulationListeners) {
            listener.accept(this.simulationType, type);
        }
        this.simulationType = type;
    }

    public GameType getLevelGameType() {
        return this.levelGameType;
    }

    public void setLevelGameType(final GameType levelGameType) {
        this.levelGameType = levelGameType;
    }

    public Difficulty getDifficulty() {
        return this.difficulty;
    }

    public void setDifficulty(final Difficulty difficulty) {
        this.difficulty = difficulty;
    }

    public long getLevelTime() {
        return this.levelTime;
    }

    public void setLevelTime(final long levelTime) {
        this.levelTime = levelTime;
    }

    public boolean isHardcoreMode() {
        return this.hardcoreMode;
    }

    public void setHardcoreMode(final boolean hardcoreMode) {
        this.hardcoreMode = hardcoreMode;
    }

    public ChatRestrictionLevel getChatRestrictionLevel() {
        return this.chatRestrictionLevel;
    }

    public void setChatRestrictionLevel(final ChatRestrictionLevel chatRestrictionLevel) {
        this.chatRestrictionLevel = chatRestrictionLevel;
    }

    public boolean isWorldTemplateOptionLocked() {
        return this.worldTemplateOptionLocked;
    }

    public void setWorldTemplateOptionLocked(final boolean locked) {
        this.worldTemplateOptionLocked = locked;
    }

    public boolean areCommandsEnabled() {
        return this.commandsEnabled;
    }

    public void setCommandsEnabled(final boolean commandsEnabled) {
        this.commandsEnabled = commandsEnabled;
    }

    public boolean isOffhandParity() {
        return this.offhandParity;
    }

    public void setOffhandParity(final boolean offhandParity) {
        this.offhandParity = offhandParity;
    }

    public boolean isItemRegistryReceived() {
        return this.itemRegistryReceived;
    }

    public void setItemRegistryReceived(final boolean itemRegistryReceived) {
        this.itemRegistryReceived = itemRegistryReceived;
    }

    public boolean isInventoryServerAuthoritative() {
        return this.inventoryServerAuthoritative;
    }

    public void setInventoryServerAuthoritative(final boolean inventoryServerAuthoritative) {
        this.inventoryServerAuthoritative = inventoryServerAuthoritative;
    }

    public boolean isBlockBreakingServerAuthoritative() {
        return this.blockBreakingServerAuthoritative;
    }

    public void setBlockBreakingServerAuthoritative(final boolean blockBreakingServerAuthoritative) {
        this.blockBreakingServerAuthoritative = blockBreakingServerAuthoritative;
    }

    public boolean isSoundServerAuthoritative() {
        return this.soundServerAuthoritative;
    }

    public void setSoundServerAuthoritative(final boolean soundServerAuthoritative) {
        this.soundServerAuthoritative = soundServerAuthoritative;
    }

    public long getEntitlementRevision() {
        return this.entitlementRevision;
    }

    public void invalidateEntitlements() {
        this.entitlementRevision++;
    }

    public ServerStats getServerStats() {
        return this.serverStats;
    }

    public void setServerStats(final ServerStats serverStats) {
        this.serverStats = serverStats;
    }

    public boolean isImmutableWorld() {
        return this.adventureSettings != null && this.adventureSettings.immutableWorld();
    }

    public AdventureSettings getAdventureSettings() {
        return this.adventureSettings;
    }

    public void setAdventureSettings(final AdventureSettings adventureSettings) {
        this.adventureSettings = adventureSettings;
    }

    public String getDeathMessageSource() {
        return this.deathMessageSource;
    }

    public void setDeathMessageSource(final String deathMessageSource) {
        this.deathMessageSource = deathMessageSource;
    }

    public TextComponent getDeathMessage() {
        return this.deathMessage;
    }

    public void setDeathMessage(final TextComponent deathMessage) {
        this.deathMessage = deathMessage;
    }

    public record AdventureSettings(boolean noPlayerVsMobs, boolean noMobsVsPlayer, boolean immutableWorld, boolean showNameTags, boolean autoJump) {
    }

    public record ServerStats(float serverTime, float networkTime) {
    }

    public record StoreEntry(String id, String name) {
    }

}
