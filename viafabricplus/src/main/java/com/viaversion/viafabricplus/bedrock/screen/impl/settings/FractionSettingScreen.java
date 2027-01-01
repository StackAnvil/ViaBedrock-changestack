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
package com.viaversion.viafabricplus.bedrock.screen.impl.settings;

import com.viaversion.viafabricplus.bedrock.settings.base.FractionSetting;
import com.viaversion.viafabricplus.screen.base.VFPScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.NonNull;

public final class FractionSettingScreen extends VFPScreen {

    private final FractionSetting setting;

    public FractionSettingScreen(final FractionSetting setting) {
        super(setting.name(), true);
        this.setting = setting;
    }

    @Override
    protected void init() {
        super.init();
        final int sliderWidth = Math.min(300, this.width - 40);
        this.addRenderableWidget(new FractionSlider((this.width - sliderWidth) / 2, this.height / 2 - 10,
                sliderWidth, this.setting));
        this.addFooter(Button.builder(Component.translatable("controls.reset"), _ -> {
            this.setting.set(this.setting.defaultValue());
            this.rebuildWidgets();
        }).build(), Button.builder(Component.translatable("gui.done"), _ -> this.onClose()).build());
    }

    @Override
    public void extractRenderState(final @NonNull GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        this.renderScreenTitle(graphics);
    }

    private static final class FractionSlider extends AbstractSliderButton {
        private final FractionSetting setting;

        private FractionSlider(final int x, final int y, final int width, final FractionSetting setting) {
            super(x, y, width, 20, Component.empty(), setting.value());
            this.setting = setting;
            this.updateMessage();
        }

        @Override
        protected void updateMessage() {
            this.setMessage(Component.translatable("options.generic_value", this.setting.name(), this.setting.percentage()));
        }

        @Override
        protected void applyValue() {
            this.setting.set((float) this.value);
        }
    }

}
