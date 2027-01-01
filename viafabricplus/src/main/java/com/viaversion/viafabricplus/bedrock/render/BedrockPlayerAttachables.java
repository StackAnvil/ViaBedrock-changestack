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
package com.viaversion.viafabricplus.bedrock.render;

import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import com.viaversion.viafabricplus.bedrock.json.GsonTrees;
import com.mojang.blaze3d.platform.NativeImage;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorAnimation;
import net.pistonmaster.stackanvil.molang.BedrockQueryLayer;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockItemMetadata;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockAttachableSelection;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockAttachableBindings;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockEquipmentResources;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockBoneAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockPlayerControllers;

import java.io.IOException;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import com.viaversion.viaversion.libs.gson.JsonObject;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.api.util.StringUtil;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.pistonmaster.cubeconverter.data.bedrock.BedrockAttachableData;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.joml.Matrix4f;
import net.pistonmaster.cubeconverter.molang.runtime.value.MutableObjectBinding;
import net.pistonmaster.cubeconverter.molang.runtime.value.Value;

/** Native equipped pack models, with independent equipment lifetimes and connection-owned resources. */
public final class BedrockPlayerAttachables {

    private static final List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND);
    private static final List<EquipmentSlot> HANDS = List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND);
    private static final Set<String> ARMOR_ITEMS = armorItems();
    private static final String TRANSPARENT_TAG = "transparentattachable";
    private static final Map<LivingEntity, BedrockEquipmentCache<Equipped>> EQUIPPED = new WeakHashMap<>();
    private static final Map<LivingEntity, BedrockAttachableSelection> SELECTORS = new WeakHashMap<>();
    private static final Map<String, Optional<Resource>> RESOURCES = new HashMap<>();
    private static final Map<String, Identifier> TEXTURES = new HashMap<>();
    private static final Set<String> FAILED_SELECTIONS = new HashSet<>();
    private static final Map<String, BedrockAttachableBindings> BINDINGS = new HashMap<>();
    private static final Map<String, JsonObject> TEXTURE_MESHES = new HashMap<>();
    private static final Map<LivingEntity, BedrockEquipmentCache<Equipped>> FIRST_PERSON = new WeakHashMap<>();
    private static final Map<Avatar, Value> OWNER_VARIABLES = new WeakHashMap<>();
    private static final Map<MaterialKey, RenderType> RENDER_TYPES = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(final Map.Entry<MaterialKey, RenderType> eldest) {
            return this.size() > 256;
        }
    };
    private static ResourcePackStorage currentPacks;
    private static Object currentLevel;
    private static BedrockActorMaterialDefinitions materials;
    private static Optional<BedrockShieldAtlas> shieldAtlas;

    private BedrockPlayerAttachables() {
    }

    public static List<Surface> extract(final Avatar entity, final AvatarRenderState state, final float partialTick) {
        return extract(entity, state, partialTick, BedrockPlayerSkins.actorQueries(entity, state, partialTick));
    }

    /** Extracts equipped attachables with the actor queries already extracted for this avatar frame. */
    public static List<Surface> extract(final Avatar entity, final AvatarRenderState state, final float partialTick,
                                        final Map<String, Object> actorQueries) {
        return extract(entity, state, partialTick, false, null, null,
                new BedrockActorAnimation.Frame(actorQueries, Map.of()), OWNER_VARIABLES.get(entity));
    }

    static List<Surface> firstPerson(final Avatar entity, final AvatarRenderState state, final float partialTick,
                                      final ItemStack main, final ItemStack off, final BedrockActorAnimation.Frame input,
                                      final Value ownerVariables) {
        return extract(entity, state, partialTick, true, main, off, input, ownerVariables);
    }

    private static ResourcePackStorage resources(final LivingEntity entity) {
        if (!FeelFeature.NATIVE_ATTACHABLES.enabled()) {
            return null;
        }
        final ResourcePackStorage packs;
        try {
            packs = BedrockEquipmentResources.get(BedrockActorResources.get());
        } catch (final IOException invalid) {
            ViaFabricPlusBedrock.impl().logger().warn("Could not read native equipment resources", invalid);
            return null;
        }
        if (packs == null || !packs.isLoadedOnJavaClient() || packs.getAttachables() == null) {
            if (currentPacks != null) {
                clear();
            }
            return null;
        }
        if (packs != currentPacks || entity.level() != currentLevel) {
            clear();
            currentPacks = packs;
            currentLevel = entity.level();
            materials = BedrockActorMaterialDefinitions.load(packs);
            explicitBindings(packs);
        }
        return packs;
    }

    /** Collects current equipment setup before the owner evaluates its animation graph. */
    static List<BedrockActorAnimation.ParentSetup> parentSetup(final Avatar entity, final AvatarRenderState state,
            final BedrockActorAnimation.Frame input, final boolean firstPerson, final ItemStack main, final ItemStack off) {
        final var packs = resources(entity);
        if (packs == null) {
            return List.of();
        }
        final var gui = BedrockGuiActorContext.current();
        final Map<LivingEntity, BedrockAttachableSelection> selectors = gui == null ? SELECTORS
                : gui.resource(packs, "attachable_selectors", WeakHashMap::new);
        final List<BedrockActorAnimation.ParentSetup> result = new ArrayList<>();
        final Map<String, Object> ownerQueries = new HashMap<>(BedrockAttachableBindings.queries(entity.level().getGameTime()));
        ownerQueries.put("owner_identifier", "minecraft:player");
        ownerQueries.put("is_owner_identifier_any", (BedrockActorAnimation.Query) names -> names.contains("minecraft:player"));
        // Every slot's frame shares these queries, which layer over the owner's instead of copying them.
        final Map<String, Object> slotQueries = BedrockQueryLayer.of(input.queries(), ownerQueries);
        final var actor = BedrockActorState.state(entity.getUUID());
        final Map<String, Object> properties = actor == null ? Map.of() : actor.properties();
        final var rendering = BedrockPlayerSkins.options(state.skin).rendering();
        for (final EquipmentSlot slot : firstPerson ? HANDS : SLOTS) {
            final var stack = firstPerson ? slot == EquipmentSlot.MAINHAND ? main : off : entity.getItemBySlot(slot);
            if (!admits(entity, slot, stack, firstPerson, rendering)) {
                continue;
            }
            final var context = context(firstPerson, slot);
            try {
                final var identity = identify(stack, packs, selectors.computeIfAbsent(entity, _ -> new BedrockAttachableSelection()),
                        properties, new BedrockActorAnimation.Frame(slotQueries, input.variables(), context));
                if (identity == null || !identity.variant().equals("default")) {
                    continue;
                }
                final var resource = RESOURCES.computeIfAbsent(identity.identifier(), _ -> load(identity.identifier(), packs)).orElse(null);
                if (resource == null) {
                    continue;
                }
                if ((slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND)
                        && !hasHeldGeometry(resource, packs)) {
                    continue;
                }
                final String key = slotName(slot) + firstPerson;
                var setup = resource.parentSetup.get(key);
                if (setup == null) {
                    setup = new BedrockActorAnimation.ParentSetup(resource.definition.scripts().parentSetup(), context);
                    resource.parentSetup.put(key, setup);
                }
                result.add(setup);
            } catch (IOException | RuntimeException _) {
                // Unresolved equipment retains its Java draw and cannot modify the native owner.
            }
        }
        return List.copyOf(result);
    }

    /** World actors supply their own geometry queries and draw armor in a separate layer. */
    static List<Surface> worldHands(final LivingEntity entity, final EntityRenderState state, final float partialTick,
                                    final Map<String, Object> queries) {
        if (entity.getMainHandItem().isEmpty() && entity.getOffhandItem().isEmpty()) {
            EQUIPPED.remove(entity);
            SELECTORS.remove(entity);
            return List.of();
        }
        return extract(entity, state, partialTick, false, null, null, new BedrockActorAnimation.Frame(queries, Map.of()), null);
    }

    private static List<Surface> extract(final LivingEntity entity, final EntityRenderState state, final float partialTick,
                                          final boolean firstPerson, final ItemStack main, final ItemStack off,
                                          final BedrockActorAnimation.Frame input, final Value ownerVariables) {
        final ResourcePackStorage packs = resources(entity);
        if (packs == null) {
            return List.of();
        }
        final var glintFrame = BedrockActorGlintFrames.current();
        final var gui = BedrockGuiActorContext.current();
        final Map<LivingEntity, BedrockEquipmentCache<Equipped>> equipmentCache = firstPerson ? FIRST_PERSON : gui == null ? EQUIPPED
                : gui.resource(packs, "attachable_equipment", WeakHashMap::new);
        final Map<LivingEntity, BedrockAttachableSelection> selectors = gui == null ? SELECTORS
                : gui.resource(packs, "attachable_selectors", WeakHashMap::new);
        final BedrockEquipmentCache<Equipped> equipment = equipmentCache.computeIfAbsent(entity, _ -> new BedrockEquipmentCache<>());
        final List<Surface> result = new ArrayList<>();
        final var actor = BedrockActorState.state(entity.getUUID());
        final Map<String, Object> properties = actor == null ? Map.of() : actor.properties();
        final Map<String, Object> ownerQueries = new HashMap<>(BedrockAttachableBindings.queries(entity.level().getGameTime()));
        final Map<String, Boolean> rendering;
        final Map<String, Object> baseQueries;
        final String identifier;
        if (entity instanceof Avatar player && state instanceof AvatarRenderState avatar) {
            identifier = "minecraft:player";
            rendering = BedrockPlayerSkins.options(avatar.skin).rendering();
            ownerQueries.putAll(BedrockPlayerSkins.geometryQueries(avatar));
            baseQueries = input == null ? BedrockPlayerSkins.actorQueries(player, avatar, partialTick) : input.queries();
        } else {
            if (actor == null) {
                return List.of();
            }
            identifier = actor.identifier();
            rendering = Map.of();
            baseQueries = input.queries();
        }
        ownerQueries.put("is_invisible", state.isInvisible);
        if (gui != null) {
            ownerQueries.put("is_in_ui", true);
        }
        ownerQueries.put("owner_identifier", identifier);
        ownerQueries.put("is_owner_identifier_any", (BedrockActorAnimation.Query) names -> names.contains(identifier));
        final Map<String, Object> queries = BedrockQueryLayer.of(baseQueries, ownerQueries);
        for (final EquipmentSlot slot : firstPerson || !(entity instanceof Avatar) ? HANDS : SLOTS) {
            final ItemStack stack = firstPerson ? slot == EquipmentSlot.MAINHAND ? main : off : entity.getItemBySlot(slot);
            if (!admits(entity, slot, stack, firstPerson, rendering)) {
                continue;
            }
            final boolean hand = slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND;
            final var appearance = BedrockShieldPatterns.get(stack);
            if (hand && requiresBannerAtlas(stack) && !appearance.patterned()) {
                continue;
            }
            // Without a sampled holder, owner variable reads find nothing, as for an unset native variable.
            final Map<String, Object> context = Map.of("is_first_person", firstPerson ? 1F : 0F, "item_slot", slotName(slot),
                    "owning_entity", 1F, "owning_entity_variables", ownerVariables == null ? new MutableObjectBinding() : ownerVariables);
            final boolean usingBow = hand && (stack.is(Items.BOW) || stack.is(Items.CROSSBOW)) && entity.isUsingItem()
                    && slot == (entity.getUsedItemHand() == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND)
                    && ItemStack.isSameItemSameComponents(stack, entity.getUseItem());
            final Map<String, Object> itemQueries = BedrockQueryLayer.of(queries, Map.of("get_animation_frame",
                    BedrockFirstPersonItemRendering.animationFrame(stack, usingBow,
                            usingBow ? entity.getTicksUsingItem(partialTick) : 0F,
                            slot == EquipmentSlot.MAINHAND ? entity.getOffhandItem() : entity.getMainHandItem())));
            final Map<String, Float> variables = Map.of("is_first_person", firstPerson ? 1F : 0F,
                    "is_enchanted", stack.hasFoil() ? 1F : 0F,
                    "is_patterned", appearance.patterned() ? 1F : 0F);
            ItemIdentity identity;
            try {
                identity = identify(stack, packs, selectors.computeIfAbsent(entity, _ -> new BedrockAttachableSelection()), properties,
                        new BedrockActorAnimation.Frame(itemQueries, variables, context));
            } catch (IOException | RuntimeException invalid) {
                if (FAILED_SELECTIONS.add(stack.getItem().toString())) {
                    ViaFabricPlusBedrock.impl().logger().warn("Could not select equipped attachable for {}", stack.getItem(), invalid);
                }
                identity = null;
            }
            final ItemIdentity selectedIdentity = identity;
            final var entry = equipment.update(slot, identity != null && identity.variant().equals("default") ? identity : null, state.ageInTicks, () -> {
                final Resource resource = RESOURCES.computeIfAbsent(selectedIdentity.identifier(), _ -> load(selectedIdentity.identifier(), packs)).orElse(null);
                return resource == null ? null : new Equipped(resource,
                        new BedrockPlayerControllers(resource.definition, packs.getRenderControllers().renderControllers()),
                        resource.animation == null ? null : resource.animation.playback());
            });
            if (entry == null) {
                continue;
            }
            final Equipped equipped = entry.value();
            final Map<String, Object> slotVariables = new HashMap<>(variables);
            final String trimPath = hand ? null : BedrockArmorTrims.register(stack, slot == EquipmentSlot.LEGS,
                    equipped.resource.definition.resources().textures().get("default"));
            slotVariables.put("has_trim", trimPath == null ? 0F : 1F);
            if (trimPath != null) {
                slotVariables.put("trim_path", trimPath);
            }
            try {
                final float elapsed = entry.elapsed(state.ageInTicks);
                final Map<String, BedrockBoneAnimation.Transform> pose = equipped.playback == null ? Map.of()
                        : equipped.playback.sample(elapsed, new BedrockActorAnimation.Frame(itemQueries, slotVariables, context), false, null);
                final var selection = equipped.playback == null
                        ? equipped.controllers.select(elapsed, properties, itemQueries, slotVariables, context)
                        : equipped.playback.renderControllers(equipped.controllers);
                final List<Surface> slotSurfaces = new ArrayList<>();
                boolean supported = true;
                final Set<GeometryModelKey> activeModels = new HashSet<>();
                for (final var selected : selection.surfaces()) {
                    final String sourceKey = selected.geometry() + "\n" + selected.textures().getFirst();
                    if (equipped.resource.unsupportedModels.contains(sourceKey)) {
                        supported = false;
                        break;
                    }
                    var geometry = packs.getModels().entityModels().get(selected.geometry());
                    final var spriteGeometry = TEXTURE_MESHES.get(selected.geometry());
                    if (spriteGeometry != null) {
                        geometry = equipped.resource.materialized.get(sourceKey);
                        if (geometry == null) {
                            try {
                                geometry = BedrockTextureMeshes.materialize(spriteGeometry, texturePixels(selected.textures().getFirst(), packs),
                                    selected.textures().getFirst(), equipped.resource.definition.resources().textures());
                                equipped.resource.materialized.put(sourceKey, geometry);
                            } catch (final IllegalArgumentException _) {
                                equipped.resource.unsupportedModels.add(sourceKey);
                                supported = false;
                                break;
                            }
                        }
                    }
                    if (geometry == null || geometry.bones().stream().allMatch(parent -> parent.getCubes().isEmpty())) {
                        supported = false;
                        break;
                    }
                    final var binding = BINDINGS.get(selected.geometry());
                    final BedrockAttachableBindings.Resolved bindings = binding == null ? BedrockAttachableBindings.Resolved.EMPTY : equipped.playback == null
                            ? equipped.controllers.bindings(binding) : equipped.playback.bindings(binding);
                    if (hand) {
                        var heldBindings = equipped.resource.heldBindings.get(sourceKey);
                        if (heldBindings == null) {
                            heldBindings = new BedrockHeldAttachableBindings(geometry);
                            equipped.resource.heldBindings.put(sourceKey, heldBindings);
                        }
                        if (!heldBindings.hasBindingPath(bindings.declared())) {
                            supported = false;
                            break;
                        }
                    }
                    for (final var group : BedrockGeometry.partitionMaterials(geometry, Map.of(), selected.materials()).entrySet()) {
                        final var material = (hand && gui == null ? materials.heldItemMaterial(group.getKey()) : materials.material(group.getKey())).orElse(null);
                        if (material == null || material.glint() && glintFrame == null || selected.textures().size() < material.textureCount()) {
                            supported = false;
                            break;
                        }
                        final var atlas = material.pattern() ? shieldAtlas(packs) : null;
                        final var pattern = atlas == null ? null : appearance.draw(atlas);
                        if (material.pattern() && pattern == null) {
                            supported = false;
                            break;
                        }
                        final List<Identifier> textures = new ArrayList<>();
                        for (int index = 0; index < material.textureCount(); index++) {
                            final Identifier texture = texture(selected.textures().get(index), packs);
                            if (texture == null) {
                                supported = false;
                                break;
                            }
                            textures.add(texture);
                        }
                        if (!supported) {
                            break;
                        }
                        final var key = new GeometryModelKey(sourceKey, group.getValue());
                        activeModels.add(key);
                        Model<Draw> model = equipped.resource.models.get(key);
                        if (model == null) {
                            model = model(geometry, group.getValue());
                            equipped.resource.models.put(key, model);
                        }
                        slotSurfaces.add(new Surface(slot, model, selected, pose, bindings, renderType(List.copyOf(textures), selected, material, glintFrame, pattern)));
                    }
                    if (!supported) {
                        break;
                    }
                }
                equipped.resource.models.keySet().retainAll(activeModels);
                if (supported) {
                    result.addAll(slotSurfaces);
                }
            } catch (IOException | RuntimeException invalid) {
                if (!equipped.failed) {
                    ViaFabricPlusBedrock.impl().logger().warn("Could not evaluate equipped attachable {}", identity.identifier(), invalid);
                }
                equipped.failed = true;
            }
        }
        if (!firstPerson && state instanceof AvatarRenderState avatar) {
            for (final Surface surface : result) {
                switch (surface.slot()) {
                    case HEAD -> {
                        avatar.headItem.clear();
                        avatar.headEquipment = ItemStack.EMPTY;
                    }
                    case CHEST -> avatar.chestEquipment = ItemStack.EMPTY;
                    case LEGS -> avatar.legsEquipment = ItemStack.EMPTY;
                    case FEET -> avatar.feetEquipment = ItemStack.EMPTY;
                    case MAINHAND, OFFHAND -> {
                        final boolean right = (surface.slot() == EquipmentSlot.MAINHAND) == (entity.getMainArm() == HumanoidArm.RIGHT);
                        if (right) {
                            avatar.rightHandItemState.clear();
                        } else {
                            avatar.leftHandItemState.clear();
                        }
                    }
                    default -> throw new IllegalStateException("Unsupported equipped attachable slot: " + surface.slot());
                }
            }
        }
        return List.copyOf(result);
    }

    private static boolean hasHeldGeometry(final Resource resource, final ResourcePackStorage packs) {
        for (final String identifier : resource.definition.resources().geometries().values()) {
            final var binding = BINDINGS.get(identifier);
            final var geometry = resource.heldBindings.computeIfAbsent(identifier,
                    _ -> new BedrockHeldAttachableBindings(packs.getModels().entityModels().get(identifier), textureMeshBones(identifier)));
            if (geometry.hasBindingPath(binding == null ? Set.of() : binding.bones())) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> textureMeshBones(final String identifier) {
        final var geometry = TEXTURE_MESHES.get(identifier);
        if (geometry == null) {
            return Set.of();
        }
        final Set<String> bones = new HashSet<>();
        for (final var value : geometry.getAsJsonArray("bones")) {
            final var bone = value.getAsJsonObject();
            if (bone.has("texture_meshes") && !bone.getAsJsonArray("texture_meshes").isEmpty()) {
                bones.add(bone.get("name").getAsString());
            }
        }
        return Set.copyOf(bones);
    }

    private static void explicitBindings(final ResourcePackStorage packs) {
        for (final var pack : packs.getPackStackBottomToTop()) {
            for (final String path : pack.content().files("models/entity/", ".json")) {
                try {
                    final var document = pack.content().getJson(path);
                    if (document.has("minecraft:geometry")) {
                        for (final var value : document.getAsJsonArray("minecraft:geometry")) {
                            final var geometry = value.getAsJsonObject();
                            binding(geometry.getAsJsonObject("description").get("identifier").getAsString(), geometry);
                        }
                    } else {
                        for (final var entry : document.entrySet()) {
                            if (entry.getKey().startsWith("geometry.") && entry.getValue().isJsonObject()) {
                                binding(entry.getKey(), entry.getValue().getAsJsonObject());
                            }
                        }
                    }
                } catch (final RuntimeException invalid) {
                    ViaFabricPlusBedrock.impl().logger().warn("Could not inspect attachable geometry bindings {}", path, invalid);
                }
            }
        }
    }

    private static void binding(final String identifier, final JsonObject geometry) {
        try {
            BINDINGS.put(identifier, new BedrockAttachableBindings(GsonTrees.toMinecraft(geometry).getAsJsonObject()));
            TEXTURE_MESHES.remove(identifier);
            if (geometry.has("bones") && geometry.getAsJsonArray("bones").asList().stream()
                    .anyMatch(value -> value.getAsJsonObject().has("texture_meshes"))) {
                TEXTURE_MESHES.put(identifier, geometry.deepCopy());
            }
        } catch (final IOException invalid) {
            throw new IllegalArgumentException("Invalid native binding", invalid);
        }
    }

    public static boolean armorHidden(final Avatar entity) {
        final var actor = BedrockActorState.state(entity.getUUID());
        return actor != null && actor.flags().contains(ActorFlags.HIDE_ARMOR)
                && entity instanceof DamageState damage && entity.tickCount >= damage.bedrockArmorRevealUntil();
    }

    static boolean hiddenEquipment(final boolean armor, final String identifier, final EquipmentSlot slot) {
        if (!armor || slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND) {
            return false;
        }
        return !"minecraft:elytra".equals(identifier) && !"minecraft:carved_pumpkin".equals(identifier)
                && (identifier == null || !identifier.endsWith("_head") && !identifier.endsWith("_skull"));
    }

    private static boolean admits(final LivingEntity entity, final EquipmentSlot slot, final ItemStack stack, final boolean firstPerson,
                                  final Map<String, Boolean> rendering) {
        final var item = BedrockItemMetadata.get(stack == null ? null : stack.get(DataComponents.CUSTOM_DATA));
        final List<String> tags = item.animation().tags();
        final boolean armor = armor(item.identifier(), tags, item.animation().wearableArmor());
        if (hiddenEquipment(armor, item.identifier(), slot) && entity instanceof Avatar player && armorHidden(player)) {
            return false;
        }
        return admits(slot, armor, tags.contains(TRANSPARENT_TAG), firstPerson, entity.isSpectator(), rendering);
    }

    /**
     * Native admission precedes the per-slot setup, which alone runs parent_setup. An owner that disables
     * attachables or is a spectator admits no slot. A transparentattachable item has no first-person attachable.
     * Armor never uses a held attachable, and hide_armor or the first-person view removes it from armor slots.
     */
    static boolean admits(final EquipmentSlot slot, final boolean armor, final boolean transparent, final boolean firstPerson,
                          final boolean spectator, final Map<String, Boolean> rendering) {
        if (!rendering.getOrDefault("enable_attachables", true) || spectator) {
            return false;
        }
        if (firstPerson && transparent) {
            return false;
        }
        if (!armor) {
            return true;
        }
        return slot != EquipmentSlot.MAINHAND && slot != EquipmentSlot.OFFHAND && !firstPerson
                && !rendering.getOrDefault("hide_armor", false);
    }

    /**
     * The native armor check accepts ArmorItem, wolf armor by name and items tagged minecraft:harness. A component
     * item also counts when its minecraft:wearable slot is an armor slot, which ViaBedrock marks in the item data.
     */
    static boolean armor(final String identifier, final List<String> tags, final boolean wearableArmor) {
        return identifier != null && (ARMOR_ITEMS.contains(identifier) || identifier.equals("minecraft:wolf_armor"))
                || tags.contains("minecraft:harness") || wearableArmor;
    }

    /** Every vanilla item constructed as a native ArmorItem. */
    private static Set<String> armorItems() {
        final Set<String> items = new HashSet<>(Set.of("minecraft:turtle_helmet", "minecraft:elytra"));
        for (final String material : List.of("leather", "chainmail", "iron", "diamond", "golden", "netherite", "copper")) {
            for (final String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
                items.add("minecraft:" + material + "_" + piece);
            }
        }
        return Set.copyOf(items);
    }

    /** Records the world-perspective variables an owner's scripts hold after it samples its animation graph. */
    static void ownerVariables(final Avatar entity, final Value variables) {
        OWNER_VARIABLES.put(entity, variables);
    }

    /** Attachable scripts read their holder through context.owning_entity, for example c.owning_entity->q.variant. */
    private static Map<String, Object> context(final boolean firstPerson, final EquipmentSlot slot) {
        return Map.of("is_first_person", firstPerson ? 1F : 0F, "item_slot", slotName(slot), "owning_entity", 1F);
    }

    /** Native context.item_slot names; legs and feet have empty names. */
    static String slotName(final EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> "head";
            case CHEST -> "torso";
            case BODY -> "body";
            case MAINHAND -> "main_hand";
            case OFFHAND -> "off_hand";
            default -> "";
        };
    }

    static boolean requiresBannerAtlas(final ItemStack stack) {
        final var patterns = stack.get(DataComponents.BANNER_PATTERNS);
        return stack.has(DataComponents.BASE_COLOR) || patterns != null && !patterns.layers().isEmpty();
    }

    private static ItemIdentity identify(final ItemStack stack, final ResourcePackStorage packs, final BedrockAttachableSelection selector,
                                         final Map<String, Object> properties, final BedrockActorAnimation.Frame frame) throws IOException {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        final var nativeData = stack.get(DataComponents.CUSTOM_DATA);
        final String nativeIdentifier = BedrockItemMetadata.get(nativeData).identifier();
        if (nativeIdentifier != null) {
            final var definition = selector.select(packs.getAttachables(), nativeIdentifier, properties, frame);
            return definition == null ? null : new ItemIdentity(definition.identifier(), "default");
        }
        final Identifier model = stack.get(DataComponents.ITEM_MODEL);
        final var data = stack.get(DataComponents.CUSTOM_MODEL_DATA);
        return identify(model, data == null ? List.of() : data.strings(), packs.getAttachables().attachables().keySet());
    }

    static ItemIdentity identify(final Identifier model, final List<String> variants, final Set<String> identifiers) {
        if (model == null || !model.getNamespace().equals("viabedrock") || !model.getPath().startsWith("attachables/")) {
            return null;
        }
        String identifier = null;
        for (final String candidate : identifiers) {
            if (!model.getPath().equals("attachables/" + StringUtil.makeIdentifierValueSafe(candidate))) {
                continue;
            }
            // A lossy safe-path collision is not enough evidence to choose one native item.
            if (identifier != null) {
                return null;
            }
            identifier = candidate;
        }
        return identifier == null ? null : new ItemIdentity(identifier, variants.isEmpty() ? "default" : variants.getFirst());
    }

    private static Optional<Resource> load(final String identifier, final ResourcePackStorage packs) {
        try {
            final var definition = packs.getAttachables().attachables().get(identifier).attachableData();
            return Optional.of(new Resource(definition, BedrockActorAnimation.serverAttachable(packs, identifier)));
        } catch (IOException | RuntimeException invalid) {
            ViaFabricPlusBedrock.impl().logger().warn("Could not load equipped attachable {}", identifier, invalid);
            return Optional.empty();
        }
    }

    private static Model<Draw> model(final BedrockGeometryModel geometry, final Set<String> bones) {
        final BedrockAnimatedModel animated = BedrockGeometry.animatedModel(geometry, Map.of(), bones);
        return new Model<>(animated.model().root(), RenderTypes::entityCutout) {
            @Override
            public void setupAnim(final Draw draw) {
                animated.pose(draw.pose());
                animated.bind(draw.deformations(), draw.ownerBones(), draw.bindings());
                animated.visibility(draw.selection().visibility());
            }
        };
    }

    private static BufferedImage texturePixels(final String path, final ResourcePackStorage packs) {
        for (final var pack : packs.getPackStackTopToBottom()) {
            final var image = pack.content().getShortnameImage(path);
            if (image != null) {
                return image.getImage();
            }
        }
        return null;
    }

    private static BedrockShieldAtlas shieldAtlas(final ResourcePackStorage packs) {
        if (shieldAtlas == null) {
            shieldAtlas = Optional.ofNullable(BedrockShieldAtlas.build(path -> texturePixels(path, packs)));
        }
        return shieldAtlas.orElse(null);
    }

    private static Identifier texture(final String path, final ResourcePackStorage packs) {
        final Identifier cached = TEXTURES.get(path);
        if (cached != null) {
            return cached;
        }
        if (path.equals("atlas.shield")) {
            final var atlas = shieldAtlas(packs);
            return atlas == null ? null : uploadTexture(path, atlas.image());
        }
        final var trimmed = BedrockArmorTrims.pixels(path, layer -> texturePixels(layer, packs));
        final var pixels = trimmed != null ? trimmed : texturePixels(path, packs);
        return pixels == null ? null : uploadTexture(path, pixels);
    }

    private static Identifier uploadTexture(final String path, final BufferedImage pixels) {
        if (pixels.getWidth() < 1 || pixels.getHeight() < 1 || pixels.getWidth() > 4096 || pixels.getHeight() > 4096) {
            return null;
        }
        final NativeImage nativeImage = new NativeImage(pixels.getWidth(), pixels.getHeight(), false);
        for (int y = 0; y < pixels.getHeight(); y++) {
            for (int x = 0; x < pixels.getWidth(); x++) {
                final int argb = pixels.getRGB(x, y);
                nativeImage.setPixelABGR(x, y, (argb & 0xFF00FF00) | ((argb & 0xFF) << 16) | ((argb >>> 16) & 0xFF));
            }
        }
        final Identifier id = Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "attachables/" + TEXTURES.size());
        Minecraft.getInstance().getTextureManager().registerProvider(id, new BedrockDynamicTexture(id::toString, nativeImage));
        TEXTURES.put(path, id);
        return id;
    }

    private static RenderType renderType(final List<Identifier> textures, final BedrockPlayerControllers.Surface selection,
                                         final BedrockActorMaterialDefinitions.Material material, final BedrockActorGlintFrames.Frame frame,
                                         final BedrockActorPattern pattern) {
        final boolean nether = BedrockActorRenderTypes.usesNetherLighting();
        if (material.glint()) {
            if (pattern != null) {
                return BedrockActorRenderTypes.createPattern(textures, material, selection.ignoreLighting(),
                    selection.lightMultiplier(), BedrockActorUvTransform.IDENTITY, nether, pattern, frame);
            }
            // Target item renderers supply UVScale(.5,.5); retain this extraction frame for the queued draw.
            return BedrockActorRenderTypes.createFrameGlint(textures, material, selection.ignoreLighting(),
                    selection.lightMultiplier(), frame, .5F, .5F, nether);
        }
        final MaterialKey key = new MaterialKey(textures, material, selection.ignoreLighting(), selection.lightMultiplier(),
                selection.uv(), nether, pattern);
        return RENDER_TYPES.computeIfAbsent(key, value -> {
            final var uv = value.uv();
            if (value.pattern() != null) {
                return BedrockActorRenderTypes.createPattern(value.textures(), value.material(),
                    value.ignoreLighting(), value.multiplier(),
                    new BedrockActorUvTransform(uv.offsetX(), uv.offsetY(), uv.scaleX(), uv.scaleY()), value.nether(), value.pattern(), null);
            }
            return BedrockActorRenderTypes.create(value.textures(), value.material(), value.ignoreLighting(),
                    value.multiplier(), new BedrockActorUvTransform(uv.offsetX(), uv.offsetY(), uv.scaleX(), uv.scaleY()), value.nether());
        });
    }

    public static void clear() {
        EQUIPPED.clear();
        SELECTORS.clear();
        RESOURCES.clear();
        if (!TEXTURES.isEmpty()) {
            TEXTURES.values().forEach(Minecraft.getInstance().getTextureManager()::release);
        }
        RENDER_TYPES.clear();
        BINDINGS.clear();
        TEXTURE_MESHES.clear();
        FIRST_PERSON.clear();
        OWNER_VARIABLES.clear();
        FAILED_SELECTIONS.clear();
        TEXTURES.clear();
        BedrockArmorTrims.clear();
        currentPacks = null;
        currentLevel = null;
        materials = null;
        shieldAtlas = null;
        BedrockShieldPatterns.clear();
    }

    public interface DamageState {
        int bedrockArmorRevealUntil();
    }

    public interface State {
        boolean bedrockArmorHidden();

        void bedrockArmorHidden(boolean hidden);

        List<Surface> bedrockAttachables();

        void bedrockAttachables(List<Surface> surfaces);
    }

    record ItemIdentity(String identifier, String variant) {
    }

    public record Surface(EquipmentSlot slot, Model<Draw> model, BedrockPlayerControllers.Surface selection,
                          Map<String, BedrockBoneAnimation.Transform> pose, BedrockAttachableBindings.Resolved bindings, RenderType renderType) {
    }

    public record Draw(Map<String, Matrix4f> deformations, Map<String, Matrix4f> ownerBones, BedrockAttachableBindings.Resolved bindings, BedrockPlayerControllers.Surface selection,
                       Map<String, BedrockBoneAnimation.Transform> pose) {
    }

    private record MaterialKey(List<Identifier> textures, BedrockActorMaterialDefinitions.Material material,
                               boolean ignoreLighting, float multiplier, BedrockPlayerControllers.Uv uv, boolean nether, BedrockActorPattern pattern) {
    }

    private record GeometryModelKey(String source, Set<String> bones) {
    }

    private static final class Resource {
        private final BedrockAttachableData definition;
        private final BedrockActorAnimation animation;
        private final Map<GeometryModelKey, Model<Draw>> models = new HashMap<>();
        private final Map<String, BedrockGeometryModel> materialized = new HashMap<>();
        private final Set<String> unsupportedModels = new HashSet<>();
        private final Map<String, BedrockHeldAttachableBindings> heldBindings = new HashMap<>();
        private final Map<String, BedrockActorAnimation.ParentSetup> parentSetup = new HashMap<>();

        private Resource(final BedrockAttachableData definition, final BedrockActorAnimation animation) {
            this.definition = definition;
            this.animation = animation;
        }
    }

    private static final class Equipped {
        private final Resource resource;
        private final BedrockPlayerControllers controllers;
        private final BedrockActorAnimation.Playback playback;
        private boolean failed;

        private Equipped(final Resource resource,
                         final BedrockPlayerControllers controllers, final BedrockActorAnimation.Playback playback) {
            this.resource = resource;
            this.controllers = controllers;
            this.playback = playback;
        }
    }

}
