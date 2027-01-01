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

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChunkMappingDiagnosticsTest {

    @Test
    void boundsConcurrentDuplicatesAndDistinctFailuresPerTracker() {
        final AtomicInteger records = new AtomicInteger();
        final Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {
            @Override
            public void publish(final LogRecord record) {
                records.incrementAndGet();
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
        final ChunkMappingDiagnostics diagnostics = new ChunkMappingDiagnostics(logger);
        IntStream.range(0, 100_000).parallel().forEach(ignored -> diagnostics.invalidSecondaryLayer(17, 18));
        assertEquals(1, records.get());
        diagnostics.missingBlock(17);
        diagnostics.missingWaterloggedBlock(17);
        assertEquals(3, records.get());
        IntStream.range(0, 100_000).parallel().forEach(diagnostics::missingBlock);
        // Sixty-four distinct failures and one notice exhaust this tracker's bounded budget.
        assertEquals(65, records.get());
        diagnostics.invalidSecondaryLayer(19, 20);
        assertEquals(65, records.get());
        new ChunkMappingDiagnostics(logger).invalidSecondaryLayer(17, 18);
        assertEquals(66, records.get());
    }

}
