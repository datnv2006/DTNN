package com.fis.inventory.service.impl;

import com.fis.inventory.config.ExcelSecurityConfig;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChunksTest {

    @Test
    void idsAreSplitIntoBatchesOfAtMost900ForOracleInLists() {
        List<Long> ids = IntStream.range(0, 2000).mapToObj(Long::valueOf).toList();
        List<Integer> sizes = new ArrayList<>();

        List<Long> echoed = Chunks.apply(ids, chunk -> {
            sizes.add(chunk.size());
            return chunk;
        });

        assertEquals(List.of(900, 900, 200), sizes);
        assertEquals(ids, echoed);
        assertTrue(Chunks.apply(List.<Long>of(), chunk -> chunk).isEmpty());
    }

    @Test
    void poiLimitsAreAppliedByTheServiceLocalConfig() throws Exception {
        Method init = ExcelSecurityConfig.class.getDeclaredMethod("limitPoi");
        init.setAccessible(true);
        init.invoke(new ExcelSecurityConfig());

        assertEquals(50L * 1024 * 1024, ZipSecureFile.getMaxEntrySize());
        assertEquals(0.02, ZipSecureFile.getMinInflateRatio());
    }
}
