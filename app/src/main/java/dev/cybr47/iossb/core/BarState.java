package dev.cybr47.iossb.core;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public record BarState(Radio radio, Battery battery, LocalTime time, boolean system24Hour) {
    private static final DateTimeFormatter CLOCK_12 = DateTimeFormatter.ofPattern("h:mm", Locale.ROOT);
    private static final DateTimeFormatter CLOCK_24 = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    public record Battery(int level, boolean charging, boolean powerSave) {
        public Battery {
            level = Math.max(0, Math.min(100, level));
        }

        public Fill fill() {
            if (charging) return Fill.CHARGING;
            if (powerSave) return Fill.POWER_SAVE;
            return level < 20 ? Fill.LOW : Fill.NORMAL;
        }
    }

    public enum Fill { NORMAL, LOW, CHARGING, POWER_SAVE }

    public enum MobileService { UNKNOWN, IN_SERVICE, NO_SERVICE, EMERGENCY_ONLY, NO_SIM, AIRPLANE }

    public record Radio(String carrier, MobileService service, int cellBars, int wifiBars,
                        boolean wifiWarning, boolean dataEnabled, String networkType) {
        public Radio {
            carrier = carrier == null ? "" : carrier;
            networkType = networkType == null ? "" : networkType;
            cellBars = Math.max(0, Math.min(4, cellBars));
            wifiBars = Math.max(-1, Math.min(3, wifiBars));
        }

        public boolean wifi() {
            return wifiBars >= 0;
        }

        public boolean air() {
            return service == MobileService.AIRPLANE;
        }

        public boolean cellular(boolean panel, BarSettings settings) {
            return !air() && service != MobileService.NO_SIM
                    && (!wifi() || (panel && settings.panelCellularOnWifi()));
        }

        public boolean airplaneIcon() {
            return !wifi() && air();
        }

        public int displayedCellBars() {
            return service == MobileService.IN_SERVICE ? cellBars : 0;
        }

        public String mobileText() {
            if (wifi() || air()) return "";
            return switch (service) {
                case NO_SIM -> "No SIM";
                case EMERGENCY_ONLY -> "SOS";
                case IN_SERVICE -> dataEnabled ? networkType : "";
                default -> "";
            };
        }
    }

    public record Clock(String time, String suffix) {}

    public Clock clock(BarSettings settings) {
        if (settings.clockFormat().is24Hour(system24Hour)) {
            return new Clock(CLOCK_24.format(time), "");
        }
        return new Clock(CLOCK_12.format(time), settings.amPm()
                ? (time.getHour() < 12 ? "AM" : "PM") : "");
    }

    public String carrier(BarSettings settings, boolean panel) {
        if (panel && !settings.panelCarrier()) return "";
        return settings.customCarrier() == null ? radio.carrier() : settings.customCarrier();
    }
}
