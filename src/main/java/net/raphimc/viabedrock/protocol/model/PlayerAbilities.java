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
package net.raphimc.viabedrock.protocol.model;

import net.raphimc.viabedrock.protocol.data.enums.bedrock.AbilitiesIndex;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.GameType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.SerializedAbilitiesData_SerializedAbilitiesLayer;
import net.raphimc.viabedrock.protocol.rewriter.GameTypeRewriter;

import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record PlayerAbilities(long entityUniqueId, byte playerPermission, byte commandPermission, Map<SerializedAbilitiesData_SerializedAbilitiesLayer, AbilitiesLayer> abilityLayers) {

    private static final List<SerializedAbilitiesData_SerializedAbilitiesLayer> LAYER_PRIORITY = Arrays.stream(SerializedAbilitiesData_SerializedAbilitiesLayer.values())
            .sorted(Comparator.comparingInt(SerializedAbilitiesData_SerializedAbilitiesLayer::getValue).reversed()).toList();

    public PlayerAbilities(final long entityUniqueId, final byte playerPermission, final byte commandPermission) {
        this(entityUniqueId, playerPermission, commandPermission, new EnumMap<>(SerializedAbilitiesData_SerializedAbilitiesLayer.class));

        final Set<AbilitiesIndex> abilitiesSet = EnumSet.allOf(AbilitiesIndex.class);
        abilitiesSet.remove(AbilitiesIndex.Invalid);
        this.abilityLayers.put(SerializedAbilitiesData_SerializedAbilitiesLayer.Base, new AbilitiesLayer(
            abilitiesSet,
            EnumSet.of(AbilitiesIndex.Build, AbilitiesIndex.Mine, AbilitiesIndex.DoorsAndSwitches, AbilitiesIndex.OpenContainers, AbilitiesIndex.AttackPlayers, AbilitiesIndex.AttackMobs),
            0.1F, 0.05F, 1F
        ));
    }

    public boolean getBooleanValue(final AbilitiesIndex ability) {
        final AbilitiesLayer layer = this.layer(ability);
        return layer != null && layer.abilityValues().contains(ability);
    }

    public float getFloatValue(final AbilitiesIndex ability) {
        final AbilitiesLayer layer = this.layer(ability);
        if (layer == null) {
            return 0F;
        }
        return switch (ability) {
            case WalkSpeed -> layer.walkSpeed();
            case FlySpeed -> layer.flySpeed();
            case VerticalFlySpeed -> layer.verticalFlySpeed();
            default -> throw new IllegalArgumentException("Ability " + ability + " is not a float value");
        };
    }

    /** Clear stale Base flight on landing without disturbing a higher layer such as Spectator. */
    public boolean stopGroundedFlight(final boolean grounded, final GameType playerMode, final GameType levelMode) {
        if (!grounded || !this.getBooleanValue(AbilitiesIndex.Flying)
                || GameTypeRewriter.isCreativeMode(playerMode, levelMode) && this.getBooleanValue(AbilitiesIndex.MayFly)) {
            return false;
        }
        final AbilitiesLayer base = this.abilityLayers.get(SerializedAbilitiesData_SerializedAbilitiesLayer.Base);
        if (base == null || this.layer(AbilitiesIndex.Flying) != base) {
            return false;
        }
        base.setAbility(AbilitiesIndex.Flying, false);
        return true;
    }

    private AbilitiesLayer layer(final AbilitiesIndex ability) {
        for (final var priority : LAYER_PRIORITY) {
            final AbilitiesLayer layer = this.abilityLayers.get(priority);
            if (layer != null && layer.abilitiesSet().contains(ability)) {
                return layer;
            }
        }
        return null;
    }

    /** Native mode changes clear Spectator, update Base, and leave higher policy layers intact. */
    public void applyGameType(final GameType playerGameType, final GameType levelGameType) {
        this.abilityLayers.remove(SerializedAbilitiesData_SerializedAbilitiesLayer.Spectator);
        final GameType effective = playerGameType == GameType.Default ? levelGameType : playerGameType;
        switch (effective) {
            case Survival, Adventure, WorldDefault -> {
                final AbilitiesLayer base = this.getOrCreateLayer(SerializedAbilitiesData_SerializedAbilitiesLayer.Base);
                base.setAbility(AbilitiesIndex.Flying, false);
                base.setAbility(AbilitiesIndex.MayFly, false);
                base.setAbility(AbilitiesIndex.Instabuild, false);
                base.setAbility(AbilitiesIndex.Invulnerable, false);
                base.setAbility(AbilitiesIndex.NoClip, false);
            }
            case Creative -> {
                final AbilitiesLayer base = this.getOrCreateLayer(SerializedAbilitiesData_SerializedAbilitiesLayer.Base);
                base.setAbility(AbilitiesIndex.MayFly, true);
                base.setAbility(AbilitiesIndex.Instabuild, true);
                base.setAbility(AbilitiesIndex.Invulnerable, true);
                base.setAbility(AbilitiesIndex.NoClip, false);
            }
            case Spectator -> {
                final AbilitiesLayer spectator = this.getOrCreateLayer(SerializedAbilitiesData_SerializedAbilitiesLayer.Spectator);
                for (final var ability : List.of(AbilitiesIndex.Build, AbilitiesIndex.Mine, AbilitiesIndex.DoorsAndSwitches,
                        AbilitiesIndex.OpenContainers, AbilitiesIndex.AttackPlayers, AbilitiesIndex.AttackMobs,
                        AbilitiesIndex.MayFly, AbilitiesIndex.Instabuild)) {
                    spectator.setAbility(ability, false);
                }
                spectator.setAbility(AbilitiesIndex.Flying, true);
                spectator.setAbility(AbilitiesIndex.Invulnerable, true);
                spectator.setAbility(AbilitiesIndex.NoClip, true);
            }
            default -> { }
        }
    }

    public AbilitiesLayer getOrCreateLayer(final SerializedAbilitiesData_SerializedAbilitiesLayer layer) {
        return this.abilityLayers.computeIfAbsent(layer, key -> new PlayerAbilities.AbilitiesLayer(EnumSet.noneOf(AbilitiesIndex.class), EnumSet.noneOf(AbilitiesIndex.class), 0F, 0F, 0F));
    }

    public record AbilitiesLayer(Set<AbilitiesIndex> abilitiesSet, Set<AbilitiesIndex> abilityValues, float walkSpeed, float flySpeed, float verticalFlySpeed) {

        public void setAbility(final AbilitiesIndex ability, final boolean value) {
            this.abilitiesSet.add(ability);
            if (value) {
                this.abilityValues.add(ability);
            } else {
                this.abilityValues.remove(ability);
            }
        }

    }

}
