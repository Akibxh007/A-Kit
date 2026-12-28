package com.example.feature.power;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Pure Java hardware fuel-gauge sysfs reader and battery State-of-Health (SoH) math helpers.
 * Called by {@link BatteryHealthEstimator} to keep kernel register probing, unit normalization,
 * and exponential moving-average smoothing strictly deterministic and allocation-light.
 */
public final class BatteryHealthMath {

    public static final double MIN_VALID_RATIO = 0.50;
    public static final double MAX_VALID_RATIO = 1.05;

    public static final String[] SYSFS_CHARGE_FULL_PATHS = new String[]{
            "/sys/class/power_supply/battery/charge_full",
            "/sys/class/power_supply/bms/charge_full",
            "/sys/class/power_supply/maxfg/charge_full",
            "/sys/class/power_supply/battery/batt_full_capacity"
    };

    public static final String[] SYSFS_CHARGE_FULL_DESIGN_PATHS = new String[]{
            "/sys/class/power_supply/battery/charge_full_design",
            "/sys/class/power_supply/bms/charge_full_design",
            "/sys/class/power_supply/maxfg/charge_full_design"
    };

    private BatteryHealthMath() {
    }

    public static Double readFirstValidSysfsMah(String[] paths) {
        if (paths == null) {
            return null;
        }
        for (String path : paths) {
            File file = new File(path);
            if (!file.exists() || !file.canRead()) {
                continue;
            }
            Long parsed = readLongFromFile(file);
            if (parsed == null || parsed <= 0L) {
                continue;
            }
            if (parsed >= 50_000L) {
                return parsed / 1000.0;
            }
            if (parsed >= 500L && parsed <= 25_000L) {
                return parsed.doubleValue();
            }
        }
        return null;
    }

    public static Integer readHardwareDesignCapacityMah() {
        Double mah = readFirstValidSysfsMah(SYSFS_CHARGE_FULL_DESIGN_PATHS);
        if (mah == null) {
            return null;
        }
        int rounded = (int) Math.round(mah);
        return (rounded >= 1500 && rounded <= 15_000) ? rounded : null;
    }

    public static Double normalizeSysfsFullCapacity(
            Double rawFull,
            Double rawDesign,
            int safeDesignMah,
            boolean effectiveDualCell,
            double minValidMah,
            double maxValidMah
    ) {
        if (rawFull == null || !Double.isFinite(rawFull)) {
            return null;
        }
        if (rawDesign != null && Double.isFinite(rawDesign) && rawDesign >= 500.0) {
            double ratio = rawFull / rawDesign;
            if (ratio >= MIN_VALID_RATIO && ratio <= MAX_VALID_RATIO) {
                return safeDesignMah * ratio;
            }
        }
        double adjusted = (effectiveDualCell && rawFull < safeDesignMah * 0.62)
                ? rawFull * 2.0
                : rawFull;
        return (adjusted >= minValidMah && adjusted <= maxValidMah) ? adjusted : null;
    }

    public static double stabilizeHardwareCounterEma(
            double previousMah,
            double freshMah,
            double minValidMah,
            double maxValidMah
    ) {
        double safeFresh = Double.isFinite(freshMah) ? freshMah : minValidMah;
        if (!Double.isFinite(previousMah) || previousMah <= 0.0
                || previousMah < minValidMah || previousMah > maxValidMah) {
            return safeFresh;
        }
        double deltaRatio = Math.abs(safeFresh - previousMah) / previousMah;
        if (!Double.isFinite(deltaRatio)) {
            deltaRatio = 0.0;
        }
        double alpha = deltaRatio > 0.06 ? 0.05 : 0.12;
        double smoothed = (previousMah * (1.0 - alpha)) + (safeFresh * alpha);
        return Double.isFinite(smoothed) ? smoothed : safeFresh;
    }

    public static int computeHealthPercent(int estimatedFullMah, int designMah) {
        int safeDesign = Math.max(1000, designMah);
        int clampedEst = Math.max(500, estimatedFullMah);
        double pct = (clampedEst / (double) safeDesign) * 100.0;
        if (!Double.isFinite(pct)) {
            return 100;
        }
        int rounded = (int) Math.round(pct);
        return Math.max(40, Math.min(100, rounded));
    }

    public static double integrateStepMah(float absCurrentMa, long deltaMs) {
        if (absCurrentMa <= 0f || deltaMs <= 0L) {
            return 0.0;
        }
        return absCurrentMa * (deltaMs / 3_600_000.0);
    }

    private static Long readLongFromFile(File file) {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.US_ASCII))) {
            String line = reader.readLine();
            if (line == null) {
                return null;
            }
            return Long.parseLong(line.trim());
        } catch (Exception ignored) {
            return null;
        }
    }
}
