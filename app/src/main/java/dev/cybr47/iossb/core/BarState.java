package dev.cybr47.iossb.core;

/** Device state shown by the module's icons. */
public record BarState(Radio radio, Battery battery) {
    /** iOS turns the fill red at 20% and below. */
    public static final int LOW_LEVEL = 20;

    public record Battery(int level, boolean charging, boolean powerSave) {
        public Battery {
            level = Math.max(0, Math.min(100, level));
        }

        /**
         * iOS 16's order: Low Power Mode, then a low level, then charging. A charging battery
         * turns green above 20%; the bolt shows that it is charging at every level.
         */
        public Fill fill() {
            if (powerSave) return Fill.POWER_SAVE;
            if (level <= LOW_LEVEL) return Fill.LOW;
            return charging ? Fill.CHARGING : Fill.NORMAL;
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
         * With Wi-Fi and mobile signal combined, the home bar hides the mobile signal while Wi-Fi
         * is connected; separated, it shows both. The Quick Settings header always shows it.
         */
        public boolean showsCellular(boolean panel, boolean combine) {
            if (airplane() || service == MobileService.NO_SIM) return false;
            return panel || !combine || !wifi();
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
