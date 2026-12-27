/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.api.model.scoreboard;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.libs.fastutil.longs.Long2ObjectMap;
import com.viaversion.viaversion.libs.fastutil.longs.Long2ObjectOpenHashMap;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.IdentityDefinition_Type;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ObjectiveSortOrder;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Map;
import java.util.Set;
import java.util.List;
import java.util.Comparator;
import net.raphimc.viabedrock.api.resourcepack.ui.ScoreboardUi;

public class ScoreboardObjective {

    // A Bedrock objective may occupy all three slots. Java attaches team prefixes to
    // sidebar owners and shares number formatting between slots of the same objective.
    public enum Display {
        SIDEBAR, PLAYERS
    }

    private final String name;
    private final Set<Display> displays = EnumSet.noneOf(Display.class);
    private ObjectiveSortOrder sortOrder;
    private Map<Character, Integer> formattingColors = Map.of();
    private boolean numbersShown;
    private final Long2ObjectMap<ScoreboardEntry> entries = new Long2ObjectOpenHashMap<>();

    public ScoreboardObjective(final String name, final ObjectiveSortOrder sortOrder) {
        this.name = name;
        this.sortOrder = sortOrder;
    }

    public String javaName(final Display display) {
        return (display == Display.SIDEBAR ? "s:" : "p:") + this.name;
    }

    public boolean hasDisplay(final Display display) {
        return this.displays.contains(display);
    }

    /** Send existing rows after Java has received the new objective. */
    public void addDisplay(final UserConnection user, final Display display) {
        if (this.displays.add(display)) {
            for (final ScoreboardEntry entry : this.entries.values()) {
                this.sendScore(user, entry, display);
            }
        }
    }

    /** Reapply Java sort keys and fixed numbers when Bedrock redisplays an existing objective. */
    public void setPresentation(final UserConnection user, final ObjectiveSortOrder order, final boolean shown) {
        final boolean refresh = this.sortOrder != order || (this.numbersShown != shown && order == ObjectiveSortOrder.Ascending);
        this.sortOrder = order;
        this.numbersShown = shown;
        if (refresh && this.hasDisplay(Display.SIDEBAR)) {
            for (final ScoreboardEntry entry : this.entries.values()) {
                this.sendScore(user, entry, Display.SIDEBAR);
            }
        }
    }

    public List<ScoreboardUi.Row> sidebarRows() {
        Comparator<ScoreboardEntry> order = Comparator.comparingInt(ScoreboardEntry::score);
        if (this.sortOrder != ObjectiveSortOrder.Ascending) {
            order = order.reversed();
        }
        return this.entries.values().stream().filter(ScoreboardEntry::visibleOnSidebar)
                .sorted(order.thenComparing(ScoreboardEntry::javaName))
                .map(entry -> new ScoreboardUi.Row(entry.javaName(), entry.score())).toList();
    }

    public void setFormattingColors(final UserConnection user, final Map<Character, Integer> colors) {
        if (this.formattingColors.equals(colors)) {
            return;
        }
        this.formattingColors = Map.copyOf(colors);
        if (this.hasDisplay(Display.SIDEBAR)) {
            for (final ScoreboardEntry entry : this.entries.values()) {
                this.sendScore(user, entry, Display.SIDEBAR);
            }
        }
    }

    public ScoreboardEntry getEntry(final long scoreboardId) {
        return this.entries.get(scoreboardId);
    }

    public void removePreviousTarget(final UserConnection user, final ScoreboardEntry entry) {
        // A new ID for an existing target also takes over its named removals.
        final var iterator = this.entries.long2ObjectEntrySet().iterator();
        while (iterator.hasNext()) {
            final var current = iterator.next();
            if (current.getLongKey() != entry.scoreboardId() && current.getValue().isSameTarget(entry)) {
                this.removeEntry0(user, current.getValue());
                iterator.remove();
                return;
            }
        }
    }

    public boolean refreshPlayers(final UserConnection user, final Set<Long> actorIds) {
        return this.refreshEntries(user, this.entries.values().stream()
                .filter(entry -> entry.type() == IdentityDefinition_Type.Player && actorIds.contains(entry.entityUniqueId()))
                .toList());
    }

    public boolean refreshEntries(final UserConnection user, final List<ScoreboardEntry> entries) {
        final List<ScoreboardEntry> changed = new ArrayList<>();
        for (final ScoreboardEntry entry : entries) {
            final String previousName = entry.javaName();
            final String previousProfile = entry.profileName();
            entry.updateJavaName(user);
            final boolean labelChanged = !previousName.equals(entry.javaName());
            final boolean profileChanged = !Objects.equals(previousProfile, entry.profileName());
            if (profileChanged) {
                this.resetScore(user, previousProfile, Display.PLAYERS);
            }
            if (labelChanged || profileChanged) {
                if (!entry.visibleOnSidebar()) {
                    this.resetScore(user, entry.sidebarOwner(), Display.SIDEBAR);
                }
                changed.add(entry);
            }
        }
        // Clear all former owners first so swapped profiles cannot remove a new score.
        for (final ScoreboardEntry entry : changed) {
            this.updateEntry0(user, entry);
        }
        return !changed.isEmpty();
    }

    public void addEntry(final UserConnection user, final ScoreboardEntry entry) {
        this.entries.put(entry.scoreboardId(), entry);
        entry.updateJavaName(user);
        this.updateEntry0(user, entry);
    }

    public void updateEntryInPlace(final UserConnection user, final ScoreboardEntry entry) {
        this.updateEntry0(user, entry);
    }

    public void removeEntry(final UserConnection user, final long scoreboardId) {
        this.removeEntry0(user, this.entries.remove(scoreboardId));
    }

    private void updateEntry0(final UserConnection user, final ScoreboardEntry entry) {
        for (final Display display : this.displays) {
            this.sendScore(user, entry, display);
        }
    }

    private void sendScore(final UserConnection user, final ScoreboardEntry entry, final Display display) {
        if (display == Display.SIDEBAR ? !entry.visibleOnSidebar() : entry.profileName() == null) {
            return;
        }
        final PacketWrapper setScore = PacketWrapper.create(ClientboundPackets26_4.SET_SCORE, user);
        if (display == Display.SIDEBAR) {
            this.writeJavaScore(setScore, entry);
        } else {
            setScore.write(Types.STRING, entry.profileName());
            setScore.write(Types.STRING, this.javaName(display));
            setScore.write(Types.VAR_INT, entry.score());
            setScore.write(Types.OPTIONAL_TAG, null); // Java supplies the player label
            setScore.write(Types.BOOLEAN, false); // use each slot's default number style
        }
        setScore.send(BedrockProtocol.class);
    }

    void writeJavaScore(final PacketWrapper setScore, final ScoreboardEntry entry) {
        setScore.write(Types.STRING, entry.sidebarOwner()); // score holder
        setScore.write(Types.STRING, this.javaName(Display.SIDEBAR)); // objective name
        // Complement reverses the full signed range, including Integer.MIN_VALUE.
        setScore.write(Types.VAR_INT, this.sortOrder == ObjectiveSortOrder.Ascending ? ~entry.score() : entry.score()); // score
        setScore.write(Types.OPTIONAL_TAG, TextUtil.stringToNbt(entry.javaName(), this.formattingColors)); // display name
        final boolean fixed = this.numbersShown && this.sortOrder == ObjectiveSortOrder.Ascending;
        setScore.write(Types.BOOLEAN, fixed); // has number format
        if (fixed) {
            setScore.write(Types.VAR_INT, 2); // fixed number format
            setScore.write(Types.TAG, TextUtil.stringToNbt("§c" + entry.score())); // the native sidebar's red score
        }
    }

    private void removeEntry0(final UserConnection user, final ScoreboardEntry entry) {
        if (entry.visibleOnSidebar()) {
            this.resetScore(user, entry.sidebarOwner(), Display.SIDEBAR);
        }
        this.resetScore(user, entry.profileName(), Display.PLAYERS);
    }

    private void resetScore(final UserConnection user, final String name, final Display display) {
        if (name == null || !this.hasDisplay(display)) {
            return;
        }
        final PacketWrapper resetScore = PacketWrapper.create(ClientboundPackets26_4.RESET_SCORE, user);
        resetScore.write(Types.STRING, name); // player name
        resetScore.write(Types.OPTIONAL_STRING, this.javaName(display)); // objective name
        resetScore.send(BedrockProtocol.class);
    }

}
