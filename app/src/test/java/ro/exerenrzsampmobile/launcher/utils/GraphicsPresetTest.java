package ro.exerenrzsampmobile.launcher.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GraphicsPresetTest {

    @Test
    public void hematIs30FpsNoDisplay() {
        assertEquals(30, GraphicsPreset.fpsLimitFor(GraphicsPreset.HEMAT));
        assertFalse(GraphicsPreset.displayFpsFor(GraphicsPreset.HEMAT));
    }

    @Test
    public void seimbangIs60FpsNoDisplay() {
        assertEquals(60, GraphicsPreset.fpsLimitFor(GraphicsPreset.SEIMBANG));
        assertFalse(GraphicsPreset.displayFpsFor(GraphicsPreset.SEIMBANG));
    }

    @Test
    public void kualitasIs60FpsWithDisplay() {
        assertEquals(60, GraphicsPreset.fpsLimitFor(GraphicsPreset.KUALITAS));
        assertTrue(GraphicsPreset.displayFpsFor(GraphicsPreset.KUALITAS));
    }

    @Test
    public void fromSettingsInfersCorrectly() {
        assertEquals(GraphicsPreset.HEMAT, GraphicsPreset.fromSettings(30, false));
        assertEquals(GraphicsPreset.SEIMBANG, GraphicsPreset.fromSettings(60, false));
        assertEquals(GraphicsPreset.KUALITAS, GraphicsPreset.fromSettings(60, true));
    }

    @Test
    public void labels() {
        assertEquals("Hemat", GraphicsPreset.label(GraphicsPreset.HEMAT));
        assertEquals("Seimbang", GraphicsPreset.label(GraphicsPreset.SEIMBANG));
        assertEquals("Kualitas", GraphicsPreset.label(GraphicsPreset.KUALITAS));
    }

    @Test
    public void invalidPresetFallsBack() {
        assertEquals(60, GraphicsPreset.fpsLimitFor(-1));
        assertFalse(GraphicsPreset.displayFpsFor(99));
    }
}
