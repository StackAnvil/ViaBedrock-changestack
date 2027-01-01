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
package com.viaversion.viafabricplus.bedrock.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.properties.StructureMode;

import java.util.EnumSet;
import java.util.Set;

/**
 * The native structure editor settings that Java's screen lacks, and the modes that show them. The 1.26.70.3
 * {@code structure_editor} screen shows remove blocks and the redstone save mode in Save mode, and remove blocks, waterlog
 * blocks, keep structure void, animation mode and animation time in Load mode. The native block entity saves no waterlog value, and the
 * native editor shows that toggle off each time it opens. Java shows Bedrock's 3D Export mode as Save, which keeps remove
 * blocks visible there as native's export panel does. Native defines an include players toggle but shows it in no mode.
 */
public enum NativeStructureEditorControls {

    REMOVE_BLOCKS, REDSTONE_SAVE_MODE, WATERLOG_BLOCKS, KEEP_STRUCTURE_VOID, ANIMATION_MODE, ANIMATION_TIME;

    public static Set<NativeStructureEditorControls> shownIn(final StructureMode mode) {
        return switch (mode) {
            case SAVE -> EnumSet.of(REMOVE_BLOCKS, REDSTONE_SAVE_MODE);
            case LOAD -> EnumSet.of(REMOVE_BLOCKS, WATERLOG_BLOCKS, KEEP_STRUCTURE_VOID, ANIMATION_MODE, ANIMATION_TIME);
            case CORNER, DATA -> EnumSet.noneOf(NativeStructureEditorControls.class);
        };
    }

    public static void configureIntegrity(final EditBox field, final float integrity) {
        field.setMaxLength(64);
        // Java displays four decimal places and sends that text even when the player edits another setting.
        field.setValue(Float.toString(integrity));
    }

    public static void configureName(final EditBox field, final String name) {
        // Java identifiers add a namespace or discard the name. Keep the original text,
        // including existing server names longer than the native editor limit.
        field.setMaxLength(Math.max(30, name.length()));
        field.setValue(name);
    }

    public static void configureData(final EditBox field, final String metadata) {
        field.setMaxLength(256);
        // The Java screen already truncated its copy to 128 characters during initialization.
        field.setValue(metadata);
    }

    public static EditBox animationTimeBox(final Font font, final int x, final int y, final int height) {
        final var time = new EditBox(font, x, y, 40, height, Component.translatable("structure_block.viafabricplus.animation_time"));
        time.setMaxLength(10);
        time.setHint(Component.translatable("structure_block.viafabricplus.animation_time_tip"));
        time.setTooltip(Tooltip.create(Component.translatable("structure_block.viafabricplus.animation_time")));
        return time;
    }

    /** Parses the animation time box, which like native's number field accepts only non-negative seconds. */
    public static Float animationSeconds(final String text) {
        try {
            final float seconds = Float.parseFloat(text);
            return Float.isFinite(seconds) && seconds >= 0F ? seconds : null;
        } catch (final NumberFormatException _) {
            return null;
        }
    }

}
