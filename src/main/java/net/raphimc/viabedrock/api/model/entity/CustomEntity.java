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
package net.raphimc.viabedrock.api.model.entity;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.Vector3d;
import com.viaversion.viaversion.api.minecraft.Vector3f;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.NativeActorIntegerQueries;
import net.raphimc.viabedrock.api.modinterface.ViaBedrockUtilityInterface;
import net.raphimc.viabedrock.api.model.NativeCustomEntityMessage;
import net.raphimc.viabedrock.api.resourcepack.definition.EntityDefinitions;
import net.raphimc.viabedrock.api.util.MathUtil;
import net.pistonmaster.cubeconverter.molang.MoLangEngine;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;
import net.raphimc.viabedrock.protocol.model.Position3f;
import net.raphimc.viabedrock.protocol.rewriter.resourcepack.CustomEntityResourceRewriter;
import net.raphimc.viabedrock.protocol.rewriter.resourcepack.ItemModelResourceRewriter;
import net.raphimc.viabedrock.protocol.storage.ChannelStorage;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.pistonmaster.cubeconverter.data.bedrock.BedrockActorData;
import net.pistonmaster.cubeconverter.data.bedrock.controller.BedrockRenderController;
import net.pistonmaster.cubeconverter.molang.runtime.Scope;
import net.pistonmaster.cubeconverter.molang.runtime.binding.JavaObjectBinding;
import net.pistonmaster.cubeconverter.molang.runtime.standard.MochaMath;
import net.pistonmaster.cubeconverter.molang.runtime.value.MutableObjectBinding;
import net.pistonmaster.cubeconverter.molang.runtime.value.Value;

import java.io.IOException;
import java.util.*;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import java.util.logging.Level;

public class CustomEntity extends Entity {

    private static final Scope BASE_SCOPE = Scope.create();

    static {
        //noinspection UnstableApiUsage
        BASE_SCOPE.set("math", JavaObjectBinding.of(MochaMath.class, null, new MochaMath()));
        BASE_SCOPE.readOnly(true);
    }

    private final EntityDefinitions.EntityDefinition entityDefinition;
    private final Map<String, String> inverseGeometryMap = new HashMap<>();
    private final Map<String, String> inverseTextureMap = new HashMap<>();
    private final Scope entityScope = BASE_SCOPE.copy();
    private final MoLangEngine.CompiledExpressions expressions = new MoLangEngine.CompiledExpressions();
    private final List<EvaluatedModel> models = new ArrayList<>();
    private final List<ItemDisplayEntity> partEntities = new ArrayList<>();
    private boolean spawned;
    private float renderedScale = 1F;

    public CustomEntity(final UserConnection user, final long uniqueId, final long runtimeId, final String type, final int javaId, final EntityDefinitions.EntityDefinition entityDefinition) {
        super(user, uniqueId, runtimeId, type, javaId, UUID.randomUUID(), EntityTypes26_4.INTERACTION);
        this.entityDefinition = entityDefinition;

        final MutableObjectBinding variableBinding = new MutableObjectBinding();
        this.entityScope.set("variable", variableBinding);
        this.entityScope.set("v", variableBinding);
        try {
            for (String initExpression : this.entityDefinition.entityData().scripts().initialize()) {
                this.expressions.eval(this.entityScope, initExpression);
            }
        } catch (final Throwable e) {
            ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to initialize custom entity variables", e);
        }

        final MutableObjectBinding geometryBinding = new MutableObjectBinding();
        for (Map.Entry<String, String> entry : entityDefinition.entityData().resources().geometries().entrySet()) {
            geometryBinding.set(entry.getKey(), Value.of(entry.getValue()));
            this.inverseGeometryMap.putIfAbsent(entry.getValue(), entry.getKey());
        }
        geometryBinding.block();
        this.entityScope.set("geometry", geometryBinding);

        final MutableObjectBinding textureBinding = new MutableObjectBinding();
        for (Map.Entry<String, String> entry : entityDefinition.entityData().resources().textures().entrySet()) {
            textureBinding.set(entry.getKey(), Value.of(entry.getValue()));
            this.inverseTextureMap.putIfAbsent(entry.getValue(), entry.getKey());
        }
        textureBinding.block();
        this.entityScope.set("texture", textureBinding);

        final MutableObjectBinding materialBinding = new MutableObjectBinding();
        for (Map.Entry<String, String> entry : entityDefinition.entityData().resources().materials().entrySet()) {
            materialBinding.set(entry.getKey(), Value.of(entry.getValue()));
        }
        materialBinding.block();
        this.entityScope.set("material", materialBinding);

        this.entityScope.readOnly(true);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.spawned && this.evaluateRenderControllerChange()) {
            this.syncModels();
        }
    }

    @Override
    public void setPosition(final Position3f position) {
        super.setPosition(position);

        if (!this.spawned) {
            this.evaluateRenderControllerChange();
            this.syncModels();
        } else {
            this.partEntities.forEach(ItemDisplayEntity::updatePositionAndRotation);
        }
    }

    @Override
    public void setRotation(final Position3f rotation) {
        super.setRotation(rotation);

        if (this.spawned) {
            this.partEntities.forEach(ItemDisplayEntity::updatePositionAndRotation);
        }
    }

    @Override
    public void remove() {
        super.remove();
        if (this.nativeRendererAvailable()) {
            this.sendNativeState(new NativeCustomEntityMessage.Remove(this.javaUuid()));
        }
        this.despawn();
    }

    @Override
    protected void onEntityDataChanged() {
        super.onEntityDataChanged();

        if (this.evaluateRenderControllerChange()) {
            this.syncModels();
        }
    }

    public void refreshNativeRenderer() {
        if (this.spawned && this.nativeRendererAvailable()) {
            this.syncModels();
        }
    }

    private boolean nativeRendererAvailable() {
        return this.user.getProtocolInfo().getServerState() == State.PLAY
                && NativeCustomEntityMessage.channel(this.user.get(ChannelStorage.class)::hasChannel) != null;
    }

    private void sendNativeState(final NativeCustomEntityMessage message) {
        final PacketWrapper payload = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, this.user);
        final String channel = NativeCustomEntityMessage.channel(this.user.get(ChannelStorage.class)::hasChannel);
        if (channel == null) {
            return;
        }
        payload.write(Types.STRING, channel);
        payload.write(NativeCustomEntityMessage.type(channel), message);
        payload.send(BedrockProtocol.class);
    }

    private void syncModels() {
        this.spawned = true;
        if (this.nativeRendererAvailable()) {
            this.removePartsFrom(0);
            this.sendNativeState(new NativeCustomEntityMessage.Snapshot(this.javaUuid(), this.entityDefinition.identifier(), this.scale(), this.models));
            return;
        }
        if (this.models.isEmpty()) {
            this.removePartsFrom(0);
            return;
        }

        final EntityTracker entityTracker = this.user.get(EntityTracker.class);
        final ResourcePackStorage resourcePackStorage = this.user.get(ResourcePackStorage.class);
        final ChannelStorage channelStorage = this.user.get(ChannelStorage.class);
        if (channelStorage.hasChannel(ViaBedrockUtilityInterface.CONFIRM_CHANNEL)) {
            this.removePartsFrom(0);
            ViaBedrockUtilityInterface.spawnCustomEntity(this.user, this.javaUuid(), this.entityDefinition.identifier(), this.entityData());
            return;
        }

        int index = 0;
        for (EvaluatedModel model : this.models) {
            if (!model.visibleOnDisplay(resourcePackStorage, index)) {
                continue;
            }
            final String key = "ce_" + this.entityDefinition.identifier() + "_" + model.key() + "_scale";
            if (!(resourcePackStorage.getConverterData().get(key) instanceof Number fitted)) {
                continue;
            }
            final float scale = fitted.floatValue() * this.scale();
            if (!Float.isFinite(scale)) {
                continue;
            }
            // Reuse the display while a controller animates its texture or scale.
            if (index == this.partEntities.size()) {
                final ItemDisplayEntity part = new ItemDisplayEntity(entityTracker.getNextJavaEntityId());
                this.partEntities.add(part);
                this.spawnPart(part);
            }
            final ItemDisplayEntity part = this.partEntities.get(index++);
            final DisplayState next = new DisplayState(model.key(), scale, model.ignoreLighting());
            final List<EntityData> changes = next.changes(part.display, part::getJavaEntityDataIndex, () -> this.displayItem(model.key()));
            if (!changes.isEmpty()) {
                final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_4.SET_ENTITY_DATA, this.user);
                packet.write(Types.VAR_INT, part.javaId());
                packet.write(VersionedTypes.V26_4.entityDataList, changes);
                packet.send(BedrockProtocol.class);
                part.display = next;
            }
        }
        this.removePartsFrom(index);
    }

    private StructuredItem displayItem(final String key) {
        final StructuredDataContainer data = ProtocolConstants.createStructuredDataContainer();
        data.set(StructuredDataKey.ITEM_MODEL, CustomEntityResourceRewriter.getItemModel(this.entityDefinition.identifier()));
        data.set(StructuredDataKey.CUSTOM_MODEL_DATA1_21_4, CustomEntityResourceRewriter.getCustomModelData(key));
        return new StructuredItem(BedrockProtocol.MAPPINGS.getJavaItems().get("minecraft:paper"), 1, data);
    }

    private void spawnPart(final ItemDisplayEntity part) {
        final PacketWrapper addEntity = PacketWrapper.create(ClientboundPackets26_4.ADD_ENTITY, this.user);
        addEntity.write(Types.VAR_INT, part.javaId()); // entity id
        addEntity.write(Types.UUID, part.javaUuid()); // uuid
        addEntity.write(Types.VAR_INT, part.javaType().getId()); // type id
        addEntity.write(Types.DOUBLE, (double) this.position.x()); // x
        addEntity.write(Types.DOUBLE, (double) this.position.y()); // y
        addEntity.write(Types.DOUBLE, (double) this.position.z()); // z
        addEntity.write(Types.LOW_PRECISION_VECTOR, Vector3d.ZERO); // velocity
        addEntity.write(Types.BYTE, MathUtil.float2Byte(this.rotation.x())); // pitch
        addEntity.write(Types.BYTE, MathUtil.float2Byte(this.rotation.y())); // yaw
        addEntity.write(Types.BYTE, MathUtil.float2Byte(this.rotation.z())); // head yaw
        addEntity.write(Types.VAR_INT, 0); // data
        addEntity.send(BedrockProtocol.class);
    }

    private void despawn() {
        this.spawned = false;
        this.removePartsFrom(0);
    }

    private void removePartsFrom(final int first) {
        if (first == this.partEntities.size()) {
            return;
        }
        final List<ItemDisplayEntity> removed = this.partEntities.subList(first, this.partEntities.size());
        final int[] entityIds = removed.stream().mapToInt(Entity::javaId).toArray();
        removed.clear();
        final PacketWrapper removeEntities = PacketWrapper.create(ClientboundPackets26_4.REMOVE_ENTITIES, this.user);
        removeEntities.write(Types.VAR_INT_ARRAY_PRIMITIVE, entityIds); // entity ids
        removeEntities.send(BedrockProtocol.class);
    }

    private boolean evaluateRenderControllerChange() {
        final float scale = this.scale();
        final boolean scaleChanged = Float.compare(this.renderedScale, scale) != 0;
        this.renderedScale = scale;
        final Scope executionScope = this.entityScope.copy();
        final MutableObjectBinding queryBinding = new MutableObjectBinding();
        MoLangEngine.bindPropertyQueries(queryBinding, this.entityProperties());
        queryBinding.set("life_time", Value.of(this.age / 20F));
        queryBinding.set("delta_time", Value.of(0.05F));
        queryBinding.set("model_scale", Value.of(scale));
        queryBinding.set("has_target", Value.of(this.nativeTargetId() != 0));
        NativeActorIntegerQueries.values(this.type(), this.nativeIntegerMetadata())
                .forEach((name, value) -> queryBinding.set(name, Value.of(value.floatValue())));
        if (this.entityData.containsKey(ActorDataIds.VARIANT)) {
            queryBinding.set("variant", Value.of(this.entityData.get(ActorDataIds.VARIANT).<Integer>value()));
        }
        if (this.entityData.containsKey(ActorDataIds.MARK_VARIANT)) {
            queryBinding.set("mark_variant", Value.of(this.entityData.get(ActorDataIds.MARK_VARIANT).<Integer>value()));
        }

        final Set<ActorFlags> entityFlags = this.entityFlags();
        for (Map.Entry<ActorFlags, String> entry : BedrockProtocol.MAPPINGS.getBedrockEntityFlagMoLangQueries().entrySet()) {
            if (entityFlags.contains(entry.getKey())) {
                queryBinding.set(entry.getValue(), Value.of(true));
            }
        }
        if (entityFlags.contains(ActorFlags.ONFIRE)) { // "on fire" flag has two names in MoLang
            queryBinding.set("is_onfire", Value.of(true));
        }

        queryBinding.block();
        executionScope.set("query", queryBinding);
        executionScope.set("q", queryBinding);

        try {
            this.expressions.runPreAnimation(executionScope, this.entityDefinition.entityData().scripts().preAnimation());
        } catch (final Throwable e) {
            ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to evaluate entity pre_animation", e);
            return replaceModels(this.models, List.of()) || scaleChanged;
        }

        final List<EvaluatedModel> newModels = new ArrayList<>();
        final ResourcePackStorage resourcePackStorage = user.get(ResourcePackStorage.class);
        for (BedrockActorData.RenderController entityRenderController : this.entityDefinition.entityData().controllers()) {
            final BedrockRenderController renderController = resourcePackStorage.getRenderControllers().get(entityRenderController.identifier());
            if (renderController == null) {
                continue;
            }
            if (!entityRenderController.condition().isBlank()) {
                try {
                    final Value conditionResult = this.expressions.eval(executionScope, entityRenderController.condition());
                    if (!conditionResult.getAsBoolean()) {
                        continue;
                    }
                } catch (final Throwable e) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to evaluate render controller condition", e);
                    continue;
                }
            }

            try {
                final Scope renderControllerGeometryScope = executionScope.copy();
                renderControllerGeometryScope.set("array", getArrayBinding(this.expressions, executionScope, renderController.geometries()));
                final Scope renderControllerTextureScope = executionScope.copy();
                renderControllerTextureScope.set("array", getArrayBinding(this.expressions, executionScope, renderController.textures()));
                final Map<String, String> materials = evaluateMaterials(this.expressions, executionScope, renderController);
                final float lightColorMultiplier = (float) this.expressions.eval(executionScope, renderController.lightColorMultiplierExpression()).getAsNumber();

                final String geometryValue = this.expressions.eval(renderControllerGeometryScope, renderController.geometryExpression()).getAsString();
                final String geometryName = this.inverseGeometryMap.get(geometryValue);
                final List<String> textures = new ArrayList<>();
                for (String textureExpression : renderController.textureExpressions()) {
                    textures.add(this.expressions.eval(renderControllerTextureScope, textureExpression).getAsString());
                }
                if (!textures.isEmpty()) {
                    final String textureName = this.inverseTextureMap.get(textures.getFirst());
                    if (geometryName != null && textureName != null) {
                        newModels.add(new EvaluatedModel(geometryName + "_" + textureName, geometryValue, textures, materials, renderController.ignoreLighting(), lightColorMultiplier, renderController.uvAnimation()));
                    }
                }
            } catch (final Throwable e) {
                ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to evaluate render controller", e);
                return replaceModels(this.models, List.of()) || scaleChanged;
            }
        }

        if (!this.models.equals(newModels)) {
            for (EvaluatedModel model : newModels) {
                final String failure = ItemModelResourceRewriter.unresolvedModelAssets(resourcePackStorage, "entities", this.entityDefinition.identifier(), model.key());
                if (failure != null) {
                    ViaBedrock.getPlatform().getLogger().warning("Selected unresolved custom entity model " + this.entityDefinition.identifier() + '/' + model.key() + ": " + failure);
                }
            }
        }
        return replaceModels(this.models, newModels) || scaleChanged;
    }

    static boolean replaceModels(final List<EvaluatedModel> current, final List<EvaluatedModel> next) {
        if (current.equals(next)) {
            return false;
        }
        current.clear();
        current.addAll(next);
        return true;
    }

    private static MutableObjectBinding getArrayBinding(final MoLangEngine.CompiledExpressions expressions, final Scope executionScope, final List<BedrockRenderController.Array> arrays) throws IOException {
        final MutableObjectBinding arrayBinding = new MutableObjectBinding();
        for (BedrockRenderController.Array array : arrays) {
            if (array.name().toLowerCase(Locale.ROOT).startsWith("array.")) {
                final String[] resolvedExpressions = new String[array.values().size()];
                for (int i = 0; i < array.values().size(); i++) {
                    resolvedExpressions[i] = expressions.eval(executionScope, array.values().get(i)).getAsString();
                }
                arrayBinding.set(array.name().substring(6), Value.of(resolvedExpressions));
            }
        }
        arrayBinding.block();
        return arrayBinding;
    }

    static Map<String, String> evaluateMaterials(final MoLangEngine.CompiledExpressions expressions, final Scope executionScope, final BedrockRenderController controller) throws IOException {
        final Scope materialScope = executionScope.copy();
        materialScope.set("array", getArrayBinding(expressions, executionScope, controller.materials()));
        final Map<String, String> materials = new LinkedHashMap<>();
        for (final var assignment : controller.materialAssignments()) {
            final String material = expressions.eval(materialScope, assignment.expression()).getAsString();
            // A repeated pattern takes its last declaration's position as well as its value.
            materials.remove(assignment.pattern());
            materials.put(assignment.pattern(), material);
        }
        return Collections.unmodifiableMap(materials);
    }

    public record EvaluatedModel(String key, String geometryValue, List<String> textureValues,
                                 Map<String, String> materials, boolean ignoreLighting, float lightColorMultiplier,
                                 BedrockRenderController.UvAnimation uvAnimation) {
        public EvaluatedModel {
            textureValues = List.copyOf(textureValues);
            if (textureValues.isEmpty() || textureValues.size() > NativeCustomEntityMessage.MAX_TEXTURES) {
                throw new IllegalArgumentException("Invalid native actor texture count");
            }
            materials = Collections.unmodifiableMap(new LinkedHashMap<>(materials));
        }

        boolean visibleOnDisplay(final ResourcePackStorage packs, final int displayedParts) {
            // A static item display would paint an animated additive reflection over the base as an opaque shell.
            return displayedParts == 0 || BedrockRenderController.UvAnimation.IDENTITY.equals(this.uvAnimation)
                    || this.materials.size() != 1 || !this.materials.containsKey("*")
                    || !packs.getRenderControllers().isAdditiveMaterial(this.materials.get("*"));
        }
    }

    record DisplayState(String key, float scale, boolean ignoreLighting) {

        List<EntityData> changes(final DisplayState previous, final ToIntFunction<String> field, final Supplier<StructuredItem> item) {
            final var types = VersionedTypes.V26_4.entityDataTypes;
            final List<EntityData> changes = new ArrayList<>();
            if (previous == null || !this.key.equals(previous.key)) {
                changes.add(new EntityData(field.applyAsInt(EntityDataFields.ITEM_STACK), types.itemType, item.get()));
            }
            if (previous == null || this.scale != previous.scale) {
                changes.add(new EntityData(field.applyAsInt(EntityDataFields.SCALE), types.vector3FType, new Vector3f(this.scale, this.scale, this.scale)));
                changes.add(new EntityData(field.applyAsInt(EntityDataFields.TRANSLATION), types.vector3FType, new Vector3f(0F, this.scale * 0.5F, 0F)));
            }
            if (this.ignoreLighting != (previous != null && previous.ignoreLighting)) {
                // -1 restores world light when an unlit controller yields to a lit one.
                changes.add(new EntityData(field.applyAsInt(EntityDataFields.BRIGHTNESS_OVERRIDE), types.varIntType, this.ignoreLighting ? 15 << 4 | 15 << 20 : -1));
            }
            return changes;
        }
    }

    private class ItemDisplayEntity extends Entity {

        private DisplayState display;

        ItemDisplayEntity(final int javaId) {
            super(CustomEntity.this.user, 0L, 0L, null, javaId, UUID.randomUUID(), EntityTypes26_4.ITEM_DISPLAY);
        }

        public void updatePositionAndRotation() {
            final PacketWrapper entityPositionSync = PacketWrapper.create(ClientboundPackets26_4.ENTITY_POSITION_SYNC, this.user);
            entityPositionSync.write(Types.VAR_INT, this.javaId()); // entity id
            entityPositionSync.write(Types.VAR_INT, 1); // Stepped
            entityPositionSync.write(Types.VAR_INT, 1); // 1 step
            entityPositionSync.write(Types.DOUBLE, (double) CustomEntity.this.position.x()); // x
            entityPositionSync.write(Types.DOUBLE, (double) CustomEntity.this.position.y()); // y
            entityPositionSync.write(Types.DOUBLE, (double) CustomEntity.this.position.z()); // z
            entityPositionSync.write(Types.VAR_INT, 3); // INTERPOLATION_STEP_TICKS
            entityPositionSync.write(Types.BOOLEAN, false); // Start immediately
            entityPositionSync.write(Types.FLOAT, CustomEntity.this.rotation.y()); // yaw
            entityPositionSync.write(Types.FLOAT, CustomEntity.this.rotation.x()); // pitch
            entityPositionSync.write(Types.FLOAT, CustomEntity.this.rotation.z()); // head yaw
            entityPositionSync.write(Types.BOOLEAN, CustomEntity.this.isOnGround()); // on ground
            entityPositionSync.send(BedrockProtocol.class);
        }

    }

}
