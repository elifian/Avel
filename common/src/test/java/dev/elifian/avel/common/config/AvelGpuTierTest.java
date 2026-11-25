package dev.elifian.avel.common.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AvelGpuTierTest {
    @ParameterizedTest
    @CsvSource({
            "Mesa Intel(R) Arc(tm) A770 Graphics (DG2) Intel, HIGH",
            "Intel(R) Arc(TM) B580 Graphics Intel, HIGH",
            "Intel(R) Arc(TM) A370M Graphics Intel, HIGH",
            "Intel(R) Arc(TM) Graphics Intel, INTEGRATED",
            "Intel(R) Arc(TM) 140V GPU (16GB) Intel, INTEGRATED",
            "Mesa Intel(R) Iris(R) Xe Graphics (TGL GT2) Intel, INTEGRATED"
    })
    void onlyDiscreteArcCardsLeaveTheIntegratedTier(String rendererAndVendor, AvelGpuTier tier) {
        assertEquals(tier, AvelGpuTier.classify(rendererAndVendor));
    }
}
