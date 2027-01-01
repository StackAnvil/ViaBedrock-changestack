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
package net.raphimc.viabedrock.api.model.entity;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.UnderwaterMovementAttribute;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.AbilitiesIndex;
import net.raphimc.viabedrock.protocol.data.enums.java.EntityEvent;
import net.raphimc.viabedrock.protocol.data.enums.java.UpdateMobEffectFlag;
import net.raphimc.viabedrock.protocol.data.generated.java.Attributes;
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;
import net.raphimc.viabedrock.protocol.model.EntityAttribute;
import net.raphimc.viabedrock.protocol.model.EntityEffect;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;

public class LivingEntity extends Entity {

    /** The Bedrock death animation lasts 20 ticks; the white death cloud replaces the body when it ends. */
    static final int DEATH_CLOUD_TICKS = 20;

    protected final Map<String, EntityAttribute> attributes = new HashMap<>();
    /** Ticks since the Bedrock death event while the death cloud is pending, otherwise -1. */
    private int deathTicks = -1;
    private int flowerTicks;
    private int flowerRefreshTicks;
    protected final Map<String, EntityEffect> effects = new HashMap<>();
    private final Map<String, NavigableMap<Integer, EntityEffect>> hiddenEffects = new HashMap<>();

    private boolean wearingWolfArmor;

    public LivingEntity(final UserConnection user, final long uniqueId, final long runtimeId, final String type, final int javaId, final UUID javaUuid, final EntityTypes26_4 javaType) {
        super(user, uniqueId, runtimeId, type, javaId, javaUuid, javaType);
        this.attributes.put("minecraft:health", new EntityAttribute("minecraft:health", 20F, 0, 20F));
    }

    public boolean isWearingWolfArmor() {
        return this.wearingWolfArmor;
    }

    public void setWearingWolfArmor(final boolean wearingWolfArmor) {
        this.wearingWolfArmor = wearingWolfArmor;
    }

    public EntityEvent offerFlower(final int ticks) {
        this.flowerTicks = ticks;
        this.flowerRefreshTicks = 399; // Java status 11 lasts 400 ticks.
        return ticks == 0 ? EntityEvent.STOP_OFFER_FLOWER : EntityEvent.OFFER_FLOWER;
    }

    @Override
    public void tick() {
        if (this.flowerTicks != 0) {
            // Bedrock decrements only positive timers. An explicit stop also removes a persistent offer.
            if (this.flowerTicks > 0 && --this.flowerTicks == 0) {
                PacketFactory.sendJavaEntityEvent(this.user, this, EntityEvent.STOP_OFFER_FLOWER);
            } else if (--this.flowerRefreshTicks == 0 && this.flowerTicks != 1) {
                PacketFactory.sendJavaEntityEvent(this.user, this, this.offerFlower(this.flowerTicks));
            }
        }
        super.tick();

        if (this.tickDeathCloud()) {
            this.spawnDeathCloud();
        }

        // Weaker effects continue counting down while a stronger one is visible.
        for (final var hidden : this.hiddenEffects.values()) {
            hidden.values().removeIf(LivingEntity::tickEffect);
        }
        final Set<String> expired = new HashSet<>();
        for (final EntityEffect effect : this.effects.values()) {
            if (tickEffect(effect)) {
                expired.add(effect.identifier());
            }
        }
        for (final String identifier : expired) {
            final var hidden = this.hiddenEffects.get(identifier);
            if (hidden != null && !hidden.isEmpty()) {
                final EntityEffect next = hidden.pollLastEntry().getValue();
                this.effects.put(identifier, next);
                final PacketWrapper update = PacketWrapper.create(ClientboundPackets26_4.UPDATE_MOB_EFFECT, this.user);
                this.writeEffect(next, update, false);
                update.send(BedrockProtocol.class);
                continue;
            }
            final PacketWrapper removeMobEffect = PacketWrapper.create(ClientboundPackets26_4.REMOVE_MOB_EFFECT, this.user);
            this.removeEffect(identifier, removeMobEffect);
            removeMobEffect.send(BedrockProtocol.class);
        }
    }

    public final void sendAttribute(final String name) {
        final EntityAttribute attribute = this.attributes.get(name);
        if (attribute != null) {
            this.updateAttributes(attribute);
        }
    }

    public final void updateAttributes(final EntityAttribute... attributes) {
        final PacketWrapper updateAttributes = PacketWrapper.create(ClientboundPackets26_4.UPDATE_ATTRIBUTES, this.user);
        this.updateAttributes(attributes, updateAttributes);
        updateAttributes.send(BedrockProtocol.class);
    }

    public final void updateAttributes(final EntityAttribute[] attributes, final PacketWrapper javaAttributes) {
        javaAttributes.write(Types.VAR_INT, this.javaId); // entity id
        javaAttributes.write(Types.VAR_INT, 0); // attribute count
        final AtomicInteger attributeCount = new AtomicInteger(0);
        final List<EntityData> javaEntityData = new ArrayList<>();
        boolean underwaterChanged = false;
        boolean flightChanged = false;
        for (EntityAttribute attribute : attributes) {
            if (attribute.name().equals("minecraft:health") && this instanceof PlayerEntity player && player.abilities().getBooleanValue(AbilitiesIndex.Invulnerable)) {
                final EntityAttribute oldAttribute = this.attributes.get(attribute.name());
                // An explicit resend publishes the stored value, including SetHealth and respawn corrections.
                if (attribute != oldAttribute && attribute.computeClampedValue() <= oldAttribute.computeClampedValue()) {
                    continue;
                }
            }
            this.storeAttribute(attribute);
            underwaterChanged |= attribute.name().equals("minecraft:underwater_movement");
            flightChanged |= attribute.name().equals("minecraft:air_drag_modifier") || attribute.name().equals("minecraft:friction_modifier");
            if (!this.translateAttribute(attribute, javaAttributes, attributeCount, javaEntityData)) {
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Received unknown entity attribute: " + attribute.name() + " for entity type: " + this.javaType());
            }
        }
        if (attributeCount.get() > 0) {
            javaAttributes.set(Types.VAR_INT, 1, attributeCount.get());
        }
        if (!javaEntityData.isEmpty()) {
            final PacketWrapper setEntityData = PacketWrapper.create(ClientboundPackets26_4.SET_ENTITY_DATA, this.user);
            setEntityData.write(Types.VAR_INT, this.javaId); // entity id
            setEntityData.write(VersionedTypes.V26_4.entityDataList, javaEntityData); // entity data
            setEntityData.send(BedrockProtocol.class);
        }
        if (flightChanged && this instanceof ClientPlayerEntity player) {
            player.sendFlightMovementSnapshot();
        }
        if (underwaterChanged) {
            this.sendUnderwaterMovementSnapshot();
        }
        this.refreshVehiclePrediction();
    }

    public final void sendUnderwaterMovementSnapshot() {
        final EntityAttribute attribute = this.attributes.get("minecraft:underwater_movement");
        if (attribute == null || this.user.getProtocolInfo().getServerState() != State.PLAY
                || !this.user.get(EntityTracker.class).nativeActorsJoined()
                || !this.user.get(ChannelStorage.class).hasChannel(UnderwaterMovementAttribute.CHANNEL)) {
            return;
        }
        final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, this.user);
        packet.write(Types.STRING, UnderwaterMovementAttribute.CHANNEL);
        packet.write(UnderwaterMovementAttribute.TYPE, new UnderwaterMovementAttribute(this.javaId, attribute.computeClampedValue()));
        packet.send(BedrockProtocol.class);
    }

    private static boolean tickEffect(final EntityEffect effect) {
        return effect.duration().get() != -1 && effect.duration().decrementAndGet() <= 0;
    }

    private static boolean outlasts(final EntityEffect first, final EntityEffect second) {
        final int duration = first.duration().get();
        final int other = second.duration().get();
        return other != -1 && (duration == -1 || duration > other);
    }

    private void hideEffect(final EntityEffect effect) {
        final var hidden = this.hiddenEffects.computeIfAbsent(effect.identifier(), ignored -> new TreeMap<>());
        final EntityEffect previous = hidden.putIfAbsent(effect.amplifier(), effect);
        if (previous != null && outlasts(effect, previous)) {
            previous.duration().set(effect.duration().get());
        }
    }

    public final void sendEffects() {
        for (EntityEffect effect : this.effects.values()) {
            final PacketWrapper updateMobEffect = PacketWrapper.create(ClientboundPackets26_4.UPDATE_MOB_EFFECT, this.user);
            this.writeEffect(effect, updateMobEffect, false);
            updateMobEffect.send(BedrockProtocol.class);
        }
    }

    /**
     * @param blend whether the client fades the effect in, as for a newly added effect. Native 1.26.60.5 fades
     *              darkness in over about one second and nausea over several seconds after an add event.
     */
    public final void updateEffect(final EntityEffect effect, final PacketWrapper javaEffect, final boolean blend) {
        final EntityEffect active = this.effects.get(effect.identifier());
        if (active != null) {
            if (effect.amplifier() < active.amplifier()) {
                if (outlasts(effect, active)) {
                    this.hideEffect(effect);
                }
                javaEffect.cancel();
                return;
            }
            if (outlasts(active, effect)) {
                if (effect.amplifier() == active.amplifier()) {
                    effect.duration().set(active.duration().get());
                } else {
                    this.hideEffect(active);
                }
            }
        }
        this.effects.put(effect.identifier(), effect);
        this.writeEffect(effect, javaEffect, blend);
    }

    private void writeEffect(final EntityEffect effect, final PacketWrapper javaEffect, final boolean blend) {
        javaEffect.write(Types.VAR_INT, this.javaId); // entity id
        javaEffect.write(Types.VAR_INT, BedrockProtocol.MAPPINGS.getJavaEffects().get(BedrockProtocol.MAPPINGS.getBedrockToJavaEffects().get(effect.identifier()))); // effect id
        javaEffect.write(Types.VAR_INT, effect.amplifier()); // amplifier
        javaEffect.write(Types.VAR_INT, effect.duration().get() != -1 ? Math.max(effect.duration().get(), 0) : -1); // duration
        byte flags = UpdateMobEffectFlag.SHOW_ICON.getBit();
        if (effect.ambient()) {
            flags |= UpdateMobEffectFlag.AMBIENT.getBit();
        }
        if (effect.showParticles()) {
            flags |= UpdateMobEffectFlag.VISIBLE.getBit();
        }
        if (blend) {
            flags |= UpdateMobEffectFlag.BLEND.getBit();
        }
        javaEffect.write(Types.BYTE, flags); // flags
    }

    public final void removeEffect(final String identifier, final PacketWrapper javaEffect) {
        this.effects.remove(identifier);
        this.hiddenEffects.remove(identifier);
        javaEffect.write(Types.VAR_INT, this.javaId); // entity id
        javaEffect.write(Types.VAR_INT, BedrockProtocol.MAPPINGS.getJavaEffects().get(BedrockProtocol.MAPPINGS.getBedrockToJavaEffects().get(identifier))); // effect id
    }

    public final void clearEffects() {
        this.effects.clear();
        this.hiddenEffects.clear();
    }

    /** Starts the death animation. The death cloud follows when it ends, as on the Bedrock client. */
    public void startDeath() {
        this.deathTicks = 0;
    }

    /** Advances the death animation and returns true once, on the tick its cloud is due. */
    boolean tickDeathCloud() {
        if (this.deathTicks < 0 || ++this.deathTicks < DEATH_CLOUD_TICKS) {
            return false;
        }
        this.deathTicks = -1;
        return true;
    }

    /** Spawns a still pending death cloud now, before the server removes the body. */
    public void flushDeathCloud() {
        if (this.deathTicks >= 0) {
            this.deathTicks = -1;
            this.spawnDeathCloud();
        }
    }

    private void spawnDeathCloud() {
        PacketFactory.sendJavaEntityEvent(this.user, this, EntityEvent.POOF);
    }

    public boolean isDead() {
        return this.attributes.get("minecraft:health").computeClampedValue() <= 0F;
    }

    public void setHealth(final float health) {
        this.storeAttribute(this.attributes.get("minecraft:health").withValue(health));
        this.refreshVehiclePrediction();
    }

    private void storeAttribute(final EntityAttribute attribute) {
        this.attributes.put(attribute.name(), attribute);
        if (this.deathTicks >= 0 && attribute.name().equals("minecraft:health") && !this.isDead()) {
            this.deathTicks = -1;
        }
    }

    public Map<String, EntityAttribute> attributes() {
        return this.attributes;
    }

    public Map<String, EntityEffect> effects() {
        return this.effects;
    }

    protected boolean translateAttribute(final EntityAttribute attribute, final PacketWrapper javaAttributes, final AtomicInteger attributeCount, final List<EntityData> javaEntityData) {
        return switch (attribute.name()) {
            case "minecraft:movement", Attributes.ATTACK_DAMAGE, Attributes.KNOCKBACK_RESISTANCE, Attributes.SCALE,
                    Attributes.AIR_DRAG_MODIFIER, Attributes.FRICTION_MODIFIER, Attributes.BOUNCINESS -> {
                final String javaName = attribute.name().equals("minecraft:movement") ? Attributes.MOVEMENT_SPEED : attribute.name();
                javaAttributes.write(Types.VAR_INT, BedrockProtocol.MAPPINGS.getJavaEntityAttributes().get(javaName)); // attribute id
                javaAttributes.write(Types.DOUBLE, (double) attribute.computeClampedValue()); // base value
                javaAttributes.write(Types.VAR_INT, 0); // modifier count
                attributeCount.incrementAndGet();
                yield true;
            }
            case "minecraft:health" -> {
                javaEntityData.add(new EntityData(this.getJavaEntityDataIndex(EntityDataFields.HEALTH), VersionedTypes.V26_4.entityDataTypes.floatType, attribute.computeClampedValue()));
                javaAttributes.write(Types.VAR_INT, BedrockProtocol.MAPPINGS.getJavaEntityAttributes().get(Attributes.MAX_HEALTH)); // attribute id
                javaAttributes.write(Types.DOUBLE, (double) attribute.maxValue()); // base value
                javaAttributes.write(Types.VAR_INT, 0); // modifier count
                attributeCount.incrementAndGet();
                yield true;
            }
            case "minecraft:absorption", "minecraft:follow_range", "minecraft:luck" -> true; // Ignore for generic entities
            case "minecraft:underwater_movement" -> true; // Retained and transported to registered clients after the batch
            case "minecraft:lava_movement" -> true; // Java Edition has no corresponding attribute
            default -> false;
        };
    }

}
