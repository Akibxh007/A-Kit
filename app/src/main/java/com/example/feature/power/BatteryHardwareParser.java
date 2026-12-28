package com.example.feature.power;

import android.content.Intent;
import android.os.BatteryManager;

/**
 * Low-level hardware battery and thermal telemetry parser in Java.
 *
 * Normalizes vendor-specific kernel reporting quirks (µV vs V vs mV, µA vs mA, µAh vs mAh)
 * and evaluates 1S/2S dual-cell charge-pump signatures plus safe thermal envelope bounds (22°C–35°C).
 */
public final class BatteryHardwareParser {

    public static final float THERMAL_ENVELOPE_MIN_C = 22.0f;
    public static final float THERMAL_ENVELOPE_MAX_C = 35.0f;
    public static final float THERMAL_WARN_C = 40.0f;
    public static final float THERMAL_CRITICAL_C = 44.0f;

    private BatteryHardwareParser() {
    }

    public static final class ParsedBatteryIntent {
        public final int percent;
        public final float temperatureCelsius;
        public final int voltageMv;
        public final int statusCode;
        public final int pluggedCode;
        public final int healthCode;
        public final String technology;
        public final boolean isCharging;
        public final String statusLabel;
        public final String pluggedLabel;
        public final String healthLabel;

        ParsedBatteryIntent(
                int percent,
                float temperatureCelsius,
                int voltageMv,
                int statusCode,
                int pluggedCode,
                int healthCode,
                String technology,
                boolean isCharging,
                String statusLabel,
                String pluggedLabel,
                String healthLabel
        ) {
            this.percent = percent;
            this.temperatureCelsius = temperatureCelsius;
            this.voltageMv = voltageMv;
            this.statusCode = statusCode;
            this.pluggedCode = pluggedCode;
            this.healthCode = healthCode;
            this.technology = technology;
            this.isCharging = isCharging;
            this.statusLabel = statusLabel;
            this.pluggedLabel = pluggedLabel;
            this.healthLabel = healthLabel;
        }
    }

    public static ParsedBatteryIntent parseBatteryIntent(Intent intent) {
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = Math.max(1, intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
        int percent = level >= 0 ? clampInt((level * 100) / scale, 0, 100) : 0;

        int tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
        float tempC = clampFloat(safeFinite(tempTenths / 10.0f, 25.0f), -40.0f, 120.0f);

        int rawVoltage = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
        int normalizedVoltageMv = normalizeVoltageMv(rawVoltage);

        int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN);
        int plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        int health = intent.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN);

        String rawTech = intent.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY);
        String tech = (rawTech != null && !rawTech.trim().isEmpty()) ? rawTech.trim() : "Li-ion";

        boolean isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL
                || plugged != 0;

        return new ParsedBatteryIntent(
                percent,
                tempC,
                normalizedVoltageMv,
                status,
                plugged,
                health,
                tech,
                isCharging,
                resolveStatusLabel(status),
                resolvePluggedLabel(plugged),
                resolveHealthLabel(health)
        );
    }

    public static int normalizeVoltageMv(int rawVoltageExtra) {
        if (rawVoltageExtra >= 1 && rawVoltageExtra <= 20) {
            return rawVoltageExtra * 1000;
        }
        if (rawVoltageExtra > 100_000) {
            return rawVoltageExtra / 1000;
        }
        return rawVoltageExtra;
    }

    public static float normalizeCurrentAbsMa(int rawCurrent) {
        int absRaw = Math.abs(rawCurrent);
        if (absRaw >= 10_000) {
            return absRaw / 1000.0f;
        }
        return (float) absRaw;
    }

    public static Integer computeChargeCounterFullHintMah(Integer chargeCounterUah, int levelPercent) {
        if (chargeCounterUah == null || chargeCounterUah <= 0 || levelPercent < 5) {
            return null;
        }
        double currentChargeMah = chargeCounterUah >= 50_000
                ? chargeCounterUah / 1000.0
                : chargeCounterUah.doubleValue();
        int hint = (int) Math.round(currentChargeMah / (levelPercent / 100.0));
        return (hint >= 800 && hint <= 16_000) ? hint : null;
    }

    public static boolean detectDualCellSignature(
            int normalizedVoltageMv,
            float absMaFloat,
            boolean isCharging,
            int pluggedCode,
            int designMah,
            Integer counterFullHintMah
    ) {
        boolean singleCellVoltage = normalizedVoltageMv >= 3000 && normalizedVoltageMv <= 5400;
        if (!singleCellVoltage) {
            return false;
        }
        float rawWatts = (normalizedVoltageMv / 1000.0f) * (absMaFloat / 1000.0f);
        boolean halfCapacity = counterFullHintMah != null
                && counterFullHintMah < Math.round(designMah * 0.62f);
        boolean fastChargePump = isCharging
                && pluggedCode == BatteryManager.BATTERY_PLUGGED_AC
                && rawWatts > 22.0f;
        return halfCapacity || fastChargePump;
    }

    public static float computeWattage(int voltageMv, float calibratedAbsMa) {
        float watts = (voltageMv / 1000.0f) * (calibratedAbsMa / 1000.0f);
        return clampFloat(safeFinite(watts, 0.0f), 0.0f, 300.0f);
    }

    public static boolean isWithinIdealThermalEnvelope(float tempC) {
        return Float.isFinite(tempC)
                && tempC >= THERMAL_ENVELOPE_MIN_C
                && tempC <= THERMAL_ENVELOPE_MAX_C;
    }

    public static String resolveStatusLabel(int status) {
        switch (status) {
            case BatteryManager.BATTERY_STATUS_CHARGING:
                return "Charging";
            case BatteryManager.BATTERY_STATUS_FULL:
                return "Full";
            case BatteryManager.BATTERY_STATUS_DISCHARGING:
                return "Discharging";
            case BatteryManager.BATTERY_STATUS_NOT_CHARGING:
                return "Idle";
            default:
                return "Standby";
        }
    }

    public static String resolvePluggedLabel(int plugged) {
        switch (plugged) {
            case BatteryManager.BATTERY_PLUGGED_AC:
                return "AC Fast";
            case BatteryManager.BATTERY_PLUGGED_USB:
                return "USB";
            case BatteryManager.BATTERY_PLUGGED_WIRELESS:
                return "Wireless";
            default:
                return "Battery";
        }
    }

    public static String resolveHealthLabel(int health) {
        switch (health) {
            case BatteryManager.BATTERY_HEALTH_GOOD:
                return "Good";
            case BatteryManager.BATTERY_HEALTH_OVERHEAT:
                return "Overheat";
            case BatteryManager.BATTERY_HEALTH_DEAD:
                return "Degraded";
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE:
                return "Over Volt";
            case BatteryManager.BATTERY_HEALTH_COLD:
                return "Cold";
            default:
                return "Normal";
        }
    }

    public static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public static float clampFloat(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    public static float safeFinite(float value, float fallback) {
        return Float.isFinite(value) ? value : fallback;
    }
}
