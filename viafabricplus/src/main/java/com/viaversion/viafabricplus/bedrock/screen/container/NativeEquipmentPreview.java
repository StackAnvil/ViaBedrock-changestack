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
package com.viaversion.viafabricplus.bedrock.screen.container;

import com.mojang.blaze3d.platform.Lighting;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorMaterialDefinitions;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorRenderTypes;
import com.viaversion.viafabricplus.bedrock.render.BedrockActorUvTransform;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.ArmorStandRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SmithingTemplateItem;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Draws the smithing screen's {@code equipment_preview_renderer}: a bare armor stand that wears the result. A native
 * capture shows a static stand at the control's {@code rotation_x} and {@code rotation_y}, drawn beyond its 25 px box.
 */
public final class NativeEquipmentPreview {

    static final String RENDERER = "equipment_preview_renderer";
    /**
     * A paired 1.26.60.5 capture draws the stand about 51 units tall over its 25-unit box, with its middle 6 units
     * above the box center, so the region extends past the box.
     */
    private static final float HEIGHT = 51F;
    private static final float RAISE = 6F;
    /** Room around the stand so the tilted helmet and arms are not clipped. */
    private static final int MARGIN = 6;
    private static final float ARMOR_STAND_HEIGHT = 1.975F;
    private static final Map<Identifier, RenderType> BODY_TYPES = new HashMap<>();

    private final ArmorStandRenderState state = new PreviewState();
    private ItemStack shown = ItemStack.EMPTY;

    NativeEquipmentPreview() {
        this.state.entityType = EntityTypes.ARMOR_STAND;
        this.state.showBasePlate = false;
        this.state.showArms = true;
    }

    /**
     * Native lights the stand evenly while it is tilted toward the viewer. Java's inventory entity lighting darkens
     * the front faces at that tilt, so worn items use the flat GUI item lighting, the closest fixed Java entry.
     */
    public static Lighting.Entry lighting(final EntityRenderState state, final Lighting.Entry fallback) {
        return state instanceof PreviewState ? Lighting.Entry.ITEMS_FLAT : fallback;
    }

    /**
     * The stand body uses the native actor face shading of the add-on's GUI actor pipeline, as native draws the stand
     * as an actor. Java's lighting entries are fixed and leave the wood about 20% darker. Returns null for any other
     * stand.
     */
    public static RenderType bodyRenderType(final EntityRenderState state, final Identifier texture) {
        if (!(state instanceof PreviewState)) {
            return null;
        }
        return BODY_TYPES.computeIfAbsent(texture, id -> BedrockActorRenderTypes.createGui(List.of(id),
                BedrockActorMaterialDefinitions.Material.CUTOUT, false, 1F, BedrockActorUvTransform.IDENTITY));
    }

    EntityRenderState renderState() {
        return this.state;
    }

    /** The native template type (0x14cc62be0): 1 for the netherite upgrade, 2 for an armor trim, otherwise 0. */
    static int templateType(final ItemStack template) {
        return templateType(template.getItem());
    }

    static int templateType(final Item template) {
        if (template == Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE) {
            return 1;
        }
        return template instanceof SmithingTemplateItem ? 2 : 0;
    }

    void draw(final GuiGraphicsExtractor graphics, final NativeUiLayout.Box box, final ItemStack result) {
        if (!ItemStack.matches(result, this.shown)) {
            this.equip(result);
        }
        final var node = box.node();
        final float rotationX = node.number("rotation_x", 0F);
        final float rotationY = node.number("rotation_y", 0F);
        this.state.bodyRot = 180F - rotationY;
        final var bounds = box.bounds();
        final float centerX = bounds.x() + bounds.width() / 2F;
        final float centerY = bounds.y() + bounds.height() / 2F - RAISE;
        final int x0 = Math.round(centerX - HEIGHT / 2F) - MARGIN;
        final int y0 = Math.round(centerY - HEIGHT / 2F) - MARGIN;
        final int size = Math.round(HEIGHT) + 2 * MARGIN;
        graphics.entity(this.state, HEIGHT / ARMOR_STAND_HEIGHT, new Vector3f(0F, 1F, 0F),
                new Quaternionf().rotationXYZ((float) Math.toRadians(rotationX), 0F, (float) Math.PI), null,
                x0, y0, x0 + size, y0 + size);
    }

    /** Equip the result the way Java's smithing screen does, so trims, dyes and held tools render the same way. */
    private void equip(final ItemStack result) {
        this.shown = result.copy();
        this.state.leftHandItemStack = ItemStack.EMPTY;
        this.state.leftHandItemState.clear();
        this.state.rightHandItemStack = ItemStack.EMPTY;
        this.state.rightHandItemState.clear();
        this.state.headEquipment = ItemStack.EMPTY;
        this.state.headItem.clear();
        this.state.chestEquipment = ItemStack.EMPTY;
        this.state.legsEquipment = ItemStack.EMPTY;
        this.state.feetEquipment = ItemStack.EMPTY;
        if (result.isEmpty()) {
            return;
        }
        final var equippable = result.get(DataComponents.EQUIPPABLE);
        final EquipmentSlot slot = equippable == null ? EquipmentSlot.MAINHAND : equippable.slot();
        final var minecraft = Minecraft.getInstance();
        final var resolver = minecraft.getItemModelResolver();
        switch (slot) {
            case HEAD -> {
                if (HumanoidArmorLayer.shouldRender(result, EquipmentSlot.HEAD)) {
                    this.state.headEquipment = result.copy();
                } else {
                    resolver.updateForTopItem(this.state.headItem, result, ItemDisplayContext.HEAD, minecraft.level, null, 0);
                }
            }
            case CHEST -> this.state.chestEquipment = result.copy();
            case LEGS -> this.state.legsEquipment = result.copy();
            case FEET -> this.state.feetEquipment = result.copy();
            case OFFHAND -> {
                this.state.leftHandItemStack = result.copy();
                resolver.updateForTopItem(this.state.leftHandItemState, result, ItemDisplayContext.THIRD_PERSON_LEFT_HAND, minecraft.level, null, 0);
            }
            default -> {
                this.state.rightHandItemStack = result.copy();
                resolver.updateForTopItem(this.state.rightHandItemState, result, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, minecraft.level, null, 0);
            }
        }
    }

    /** Marks the preview's own stand so only it gets the native lighting. */
    private static final class PreviewState extends ArmorStandRenderState {
    }

}
