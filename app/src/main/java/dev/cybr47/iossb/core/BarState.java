package dev.cybr47.iossb.core;

/** Device state shown by the module's icons. */
public record BarState(Radio radio, Battery battery) {
    /** iOS turns the fill red at 20% and below (Iconify's iOS 15 battery uses the same threshold). */
    public static final int LOW_LEVEL = 20;

    public record Battery(int level, boolean charging, boolean powerSave) {
        public Battery {
            level = Math.max(0, Math.min(100, level));
        }

        /** Charging wins over Low Power Mode, which wins over the low-level red. */
        public Fill fill() {
            if (charging) return Fill.CHARGING;
            if (powerSave) return Fill.POWER_SAVE;
            return level <= LOW_LEVEL ? Fill.LOW : Fill.NORMAL;
        }
    }

    public enum Fill { NORMAL, LOW, CHARGING, POWER_SAVE }

    public enum MobileService { UNKNOWN, IN_SERVICE, NO_SERVICE, EMERGENCY_ONLY, NO_SIM, AIRPLANE }

    public record Radio(MobileService service, int cellBars, int wifiBars, boolean wifiWarning,
                        boolean dataEnabled, String networkType) {
        public Radio {
            networkType = networkType == null ? "" : networkType;
            cellBars = Math.max(0, Math.min(4, cellBars));
            wifiBars = Math.max(-1, Math.min(3, wifiBars));
        }

        public boolean wifi() {
            return wifiBars >= 0;
        }

        public boolean airplane() {
            return service == MobileService.AIRPLANE;
        }

        /**
         * Smart connectivity: the home bar hides the mobile signal while Wi-Fi is connected.
         * The Quick Settings header always shows it.
         */
        public boolean showsCellular(boolean panel) {
            if (airplane() || service == MobileService.NO_SIM) return false;
            return panel || !wifi();
        }

        public int displayedCellBars() {
            return service == MobileService.IN_SERVICE ? cellBars : 0;
        }

        /** Text after the signal bars. Never shown while Wi-Fi carries the traffic. */
        public String mobileText(boolean panel, boolean networkTypeEnabled) {
            if (wifi() || airplane()) return "";
            return switch (service) {
                case NO_SIM -> "No SIM";
                case EMERGENCY_ONLY -> "SOS";
                case IN_SERVICE -> networkTypeEnabled && dataEnabled ? networkType : "";
                default -> "";
            };
        }
    }
}
