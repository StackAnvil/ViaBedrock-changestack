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
package net.raphimc.viabedrock.api.resourcepack.ui;

import java.util.List;

/** A sidebar is a separate HUD root, with the same boss bars and raw scoreboard rows as the rest of the HUD. */
public final class ScoreboardUi extends HudRootUi {

    public ScoreboardUi(final String title, final List<Row> rows) {
        this(title, rows, List.of(), List.of());
    }

    public ScoreboardUi(final String title, final List<Row> rows, final List<String> bossNames, final List<Float> progress) {
        super(bossNames, progress, "", "", null, new Sidebar(title, rows));
    }

    @Override
    JsonUiProgram.Resolution resolveRoot(final JsonUiProgram program) {
        final String host = program.hudSidebarTemplate();
        if (host == null || host.equals("scoreboard.scoreboard_sidebar") && !program.customizes("ui/scoreboards.json")) {
            return null;
        }
        return program.resolve(host, this);
    }

    public record Row(String name, int score) { }

}
