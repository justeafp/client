package ro.exerenrzsampmobile.launcher.utils;

public final class GraphicsPreset {

    public static final int HEMAT = 0;
    public static final int SEIMBANG = 1;
    public static final int KUALITAS = 2;

    public static final int[] FPS_LIMITS = {30, 60, 60};
    public static final boolean[] DISPLAY_FPS = {false, false, true};

    private GraphicsPreset() {
    }

    public static int fpsLimitFor(int preset) {
        if (preset < 0 || preset >= FPS_LIMITS.length) return 60;
        return FPS_LIMITS[preset];
    }

    public static boolean displayFpsFor(int preset) {
        if (preset < 0 || preset >= DISPLAY_FPS.length) return false;
        return DISPLAY_FPS[preset];
    }

    public static String label(int preset) {
        switch (preset) {
            case HEMAT: return "Hemat";
            case SEIMBANG: return "Seimbang";
            case KUALITAS: return "Kualitas";
            default: return "Seimbang";
        }
    }

    public static int fromSettings(int fpsLimit, boolean displayFps) {
        if (fpsLimit <= 30 && !displayFps) return HEMAT;
        if (displayFps) return KUALITAS;
        return SEIMBANG;
    }
}
