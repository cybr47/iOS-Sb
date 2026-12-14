package dev.cybr47.iossb.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PresentationTest {
    @Test
    public void preferencesRoundTripAndClamp() {
        BarSettings value = new BarSettings(false, BarSettings.BatteryPercent.PANEL, false, 9, java.util.List.of())
                .withScale(BarSettings.StatusIcon.SIGNAL, false, 750)
                .withScale(BarSettings.StatusIcon.BATTERY, false, 1400);
        assertEquals(value, BarSettings.decode(value.encode()));
        assertEquals(750, value.scaleTenths(BarSettings.StatusIcon.SIGNAL, false));
        assertEquals(1000, value.scaleTenths(BarSettings.StatusIcon.WIFI, false));
        assertEquals(500, BarSettings.DEFAULT.withScale(BarSettings.StatusIcon.WIFI, false, 100).scaleTenths(BarSettings.StatusIcon.WIFI, false));
        assertEquals(1500, BarSettings.DEFAULT.withScale(BarSettings.StatusIcon.PERCENT, false, 4000).scaleTenths(BarSettings.StatusIcon.PERCENT, false));
        assertEquals(0, BarSettings.DEFAULT.withClockGap(-3).clockGap());
        assertEquals(16, BarSettings.DEFAULT.withClockGap(99).clockGap());
        assertEquals(BarSettings.DEFAULT, BarSettings.decode("garbage"));
        assertEquals(BarSettings.DEFAULT, BarSettings.decode("4\n1\nNOPE\n1\n6"));
        assertEquals(BarSettings.DEFAULT, BarSettings.decode("5\n1\nEVERYWHERE\n1\n6\nbad\n1"));
        assertEquals(BarSettings.DEFAULT, BarSettings.decode(null));
        // A version 4 value from a build with fewer icons fills the rest with 100%.
        assertEquals(1000, BarSettings.decode("4\n1\nEVERYWHERE\n1\n6\n80").scaleTenths(BarSettings.StatusIcon.NETWORK, false));
    }

    @Test
    public void earlierVersionsKeepSwitchAndPercentage() {
        BarSettings v1 = BarSettings.decode(String.join("\n", "1", "0", "HIDDEN", "TWELVE", "0", "1", "1", "1", "Jio"));
        assertFalse(v1.enabled());
        assertEquals(BarSettings.BatteryPercent.HIDDEN, v1.batteryPercent());
        BarSettings v2 = BarSettings.decode(String.join("\n", "2", "1", "PANEL", "SYSTEM", "1", "1", "0", "120", "0", ""));
        assertTrue(v2.enabled());
        assertEquals(BarSettings.BatteryPercent.PANEL, v2.batteryPercent());
        BarSettings v3 = BarSettings.decode(String.join("\n", "3", "1", "EVERYWHERE", "0", "130", "8"));
        assertEquals(1300, v3.scaleTenths(BarSettings.StatusIcon.NETWORK, false));
        assertEquals(1000, v3.scaleTenths(BarSettings.StatusIcon.SIGNAL, false));
        assertEquals(8, v3.clockGap());
        assertFalse(v3.networkType());
    }

    @Test
    public void notificationShapeRoundTripsAndMigrates() {
        BarSettings value = BarSettings.DEFAULT.withNotificationRoundness(40).withContinuousCorners(false)
                .withScale(BarSettings.StatusIcon.WIFI, false, 1200);
        BarSettings decoded = BarSettings.decode(value.encode());
        assertEquals(value, decoded);
        assertEquals(40, decoded.notificationRoundness());
        assertFalse(decoded.continuousCorners());
        assertTrue(decoded.customCorners());
        assertEquals(0, BarSettings.DEFAULT.withNotificationRoundness(-5).notificationRoundness());
        assertEquals(100, BarSettings.DEFAULT.withNotificationRoundness(250).notificationRoundness());
        // Not tied to the status bar switch.
        assertTrue(BarSettings.DEFAULT.withEnabled(false).customCorners());
        assertFalse(BarSettings.DEFAULT.withContinuousCorners(false).customCorners());
        // Version 4 keeps its icon sizes and gets the default notification shape.
        BarSettings v4 = BarSettings.decode("4\n1\nEVERYWHERE\n1\n6\n80\n100\n120");
        assertEquals(800, v4.scaleTenths(BarSettings.StatusIcon.SIGNAL, false));
        assertEquals(1200, v4.scaleTenths(BarSettings.StatusIcon.WIFI, false));
        assertEquals(BarSettings.DEFAULT_ROUNDNESS, v4.notificationRoundness());
        assertTrue(v4.continuousCorners());
    }

    @Test
    public void percentageModes() {
        for (BarSettings.BatteryPercent mode : BarSettings.BatteryPercent.values()) {
            assertEquals(mode == BarSettings.BatteryPercent.EVERYWHERE, mode.shows(false));
            assertEquals(mode != BarSettings.BatteryPercent.HIDDEN, mode.shows(true));
        }
    }

    @Test
    public void smartConnectivityHidesSignalOnlyInTheHomeBar() {
        BarState.Radio wifi = radio(BarState.MobileService.IN_SERVICE, 2, true);
        assertFalse(wifi.showsCellular(false, true));
        assertTrue(wifi.showsCellular(true, true));
        // Separated, the status bar shows the mobile signal next to Wi-Fi.
        assertTrue(wifi.showsCellular(false, false));
        assertTrue(wifi.showsCellular(true, false));
        assertEquals("", wifi.mobileText(false, true));
        assertEquals("", wifi.mobileText(true, true));

        BarState.Radio cell = radio(BarState.MobileService.IN_SERVICE, -1, true);
        assertTrue(cell.showsCellular(false, true));
        assertTrue(cell.showsCellular(true, true));
        assertEquals("5G", cell.mobileText(false, true));
        assertEquals("", cell.mobileText(false, false));
        assertEquals("", radio(BarState.MobileService.IN_SERVICE, -1, false).mobileText(false, true));

        assertFalse(radio(BarState.MobileService.AIRPLANE, 2, true).showsCellular(true, true));
        assertFalse(radio(BarState.MobileService.NO_SIM, -1, false).showsCellular(true, true));
        assertEquals("No SIM", radio(BarState.MobileService.NO_SIM, -1, false).mobileText(false, true));
        assertEquals("SOS", radio(BarState.MobileService.EMERGENCY_ONLY, -1, true).mobileText(false, true));
        assertEquals(0, radio(BarState.MobileService.NO_SERVICE, -1, true).displayedCellBars());
        assertEquals(4, cell.displayedCellBars());
    }

    @Test
    public void batteryColourPrecedence() {
        assertEquals(BarState.Fill.LOW, new BarState.Battery(20, false, false).fill());
        assertEquals(BarState.Fill.NORMAL, new BarState.Battery(21, false, false).fill());
        // iOS 16's order: Low Power Mode, low level, charging.
        assertEquals(BarState.Fill.CHARGING, new BarState.Battery(21, true, false).fill());
        assertEquals(BarState.Fill.LOW, new BarState.Battery(20, true, false).fill());
        assertEquals(BarState.Fill.POWER_SAVE, new BarState.Battery(5, true, true).fill());
        assertEquals(BarState.Fill.POWER_SAVE, new BarState.Battery(5, false, true).fill());
        assertEquals(BarState.Fill.POWER_SAVE, new BarState.Battery(80, false, true).fill());
        assertEquals(100, new BarState.Battery(140, false, false).level());
        assertEquals(0, new BarState.Battery(-4, false, false).level());
    }

    @Test
    public void iconPositionsAndGapsRoundTripAndMigrate() {
        BarSettings value = BarSettings.DEFAULT
                .withOffset(BarSettings.StatusIcon.WIFI, false, 80)
                .withOffset(BarSettings.StatusIcon.BATTERY, false, -160)
                .withGap(BarSettings.StatusIcon.SIGNAL, false, 120)
                .withScale(BarSettings.StatusIcon.PERCENT, false, 900);
        assertEquals(value, BarSettings.decode(value.encode()));
        assertEquals(80, value.offsetTenths(BarSettings.StatusIcon.WIFI, false));
        assertTrue(value.overflows(false));
        // Defaults are the spacing the cluster has always drawn.
        assertEquals(40, BarSettings.DEFAULT.gapTenths(BarSettings.StatusIcon.SIGNAL, false));
        assertEquals(30, BarSettings.DEFAULT.gapTenths(BarSettings.StatusIcon.NETWORK, false));
        assertEquals(40, BarSettings.DEFAULT.gapTenths(BarSettings.StatusIcon.WIFI, false));
        assertEquals(60, BarSettings.DEFAULT.gapTenths(BarSettings.StatusIcon.PERCENT, false));
        assertEquals(30, BarSettings.DEFAULT.gapTenths(BarSettings.StatusIcon.BATTERY, false));
        assertEquals(0, BarSettings.DEFAULT.gapTenths(BarSettings.StatusIcon.AIRPLANE, false));
        assertFalse(BarSettings.DEFAULT.overflows(false));
        // Clamped to 16 dp either way and to 0 to 16 dp of gap.
        assertEquals(160, BarSettings.DEFAULT.withOffset(BarSettings.StatusIcon.SIGNAL, false, 400).offsetTenths(BarSettings.StatusIcon.SIGNAL, false));
        assertEquals(-160, BarSettings.DEFAULT.withOffset(BarSettings.StatusIcon.SIGNAL, false, -400).offsetTenths(BarSettings.StatusIcon.SIGNAL, false));
        assertEquals(0, BarSettings.DEFAULT.withGap(BarSettings.StatusIcon.WIFI, false, -20).gapTenths(BarSettings.StatusIcon.WIFI, false));
        assertEquals(160, BarSettings.DEFAULT.withGap(BarSettings.StatusIcon.WIFI, false, 300).gapTenths(BarSettings.StatusIcon.WIFI, false));
        // Resetting one icon restores its size, height and gap only.
        BarSettings reset = value.resetIcon(BarSettings.StatusIcon.WIFI, false);
        assertEquals(0, reset.offsetTenths(BarSettings.StatusIcon.WIFI, false));
        assertEquals(-160, reset.offsetTenths(BarSettings.StatusIcon.BATTERY, false));
        assertEquals(BarSettings.DEFAULT.withEnabled(value.enabled()), value.resetIcons(false));
        // Version 5 keeps everything and gets centred icons with default gaps.
        BarSettings v5 = BarSettings.decode("5\n1\nPANEL\n0\n9\n40\n0\n80\n100\n120");
        assertEquals(800, v5.scaleTenths(BarSettings.StatusIcon.SIGNAL, false));
        assertEquals(40, v5.notificationRoundness());
        assertEquals(0, v5.offsetTenths(BarSettings.StatusIcon.SIGNAL, false));
        assertEquals(40, v5.gapTenths(BarSettings.StatusIcon.WIFI, false));
        // A truncated version 6 falls back to defaults.
        assertEquals(BarSettings.DEFAULT, BarSettings.decode("6\n1\nEVERYWHERE\n1\n6\n100\n1\n6\n100"));
    }

    @Test
    public void musicWavesRoundTripAndMigrate() {
        assertEquals(BarSettings.MusicWaves.SMOOTH, BarSettings.DEFAULT.musicWaves());
        for (BarSettings.MusicWaves mode : BarSettings.MusicWaves.values()) {
            BarSettings value = BarSettings.DEFAULT.withMediaRoundness(40).withMusicWaves(mode);
            assertEquals(value, BarSettings.decode(value.encode()));
        }
        BarSettings off = BarSettings.DEFAULT.withMusicWaves(BarSettings.MusicWaves.OFF).withMediaRoundness(40);
        // Other edits keep it.
        assertEquals(BarSettings.MusicWaves.OFF, off.resetIcons(false).withEnabled(false).withNotificationRoundness(10)
                .musicWaves());
        // Version 8 had no wave mode: it gets Smooth and keeps everything else.
        String v8 = version9(off).replaceFirst("^9", "8");
        v8 = v8.substring(0, v8.lastIndexOf('\n'));
        BarSettings migrated = BarSettings.decode(v8);
        assertEquals(BarSettings.MusicWaves.SMOOTH, migrated.musicWaves());
        assertEquals(40, migrated.mediaRoundness());
        // A version 9 without its last field falls back to defaults.
        assertEquals(BarSettings.DEFAULT, BarSettings.decode(v8.replaceFirst("^8", "9")));
    }

    @Test
    public void musicCardRoundnessRoundTripsAndMigrates() {
        BarSettings value = BarSettings.DEFAULT.withMediaRoundness(30).withNotificationRoundness(70);
        BarSettings decoded = BarSettings.decode(value.encode());
        assertEquals(value, decoded);
        assertEquals(30, decoded.mediaRoundness());
        assertEquals(70, decoded.notificationRoundness());
        assertTrue(value.encode().startsWith("12\n"));
        // Independent of the notification slider, clamped to 0 to 100.
        BarSettings stock = BarSettings.DEFAULT.withContinuousCorners(false);
        assertFalse(stock.customMediaCorners());
        assertTrue(stock.withMediaRoundness(50).customMediaCorners());
        assertFalse(stock.withMediaRoundness(50).customCorners());
        assertEquals(0, BarSettings.DEFAULT.withMediaRoundness(-1).mediaRoundness());
        assertEquals(100, BarSettings.DEFAULT.withMediaRoundness(400).mediaRoundness());
        // Other edits and icon resets keep it.
        assertEquals(30, value.withGap(BarSettings.StatusIcon.WIFI, false, 90).resetIcons(false).withEnabled(false).mediaRoundness());
        // Version 6 has no music card value and gets One UI's radius.
        String v6 = version9(value).replaceFirst("^9", "6");
        v6 = v6.substring(0, v6.lastIndexOf('\n'));
        v6 = v6.substring(0, v6.lastIndexOf('\n'));
        BarSettings migrated = BarSettings.decode(v6);
        assertEquals(BarSettings.DEFAULT_ROUNDNESS, migrated.mediaRoundness());
        assertEquals(70, migrated.notificationRoundness());
        // A version 7 without its last field falls back to defaults.
        assertEquals(BarSettings.DEFAULT, BarSettings.decode(v6.replaceFirst("^6", "7")));
    }

    @Test
    public void iconValuesHaveTenthPrecision() {
        BarSettings value = BarSettings.DEFAULT
                .withOffset(BarSettings.StatusIcon.WIFI, false, 3)
                .withGap(BarSettings.StatusIcon.BATTERY, false, 27)
                .withScale(BarSettings.StatusIcon.SIGNAL, false, 1037);
        BarSettings decoded = BarSettings.decode(value.encode());
        assertEquals(value, decoded);
        assertEquals(0.3f, decoded.offset(BarSettings.StatusIcon.WIFI, false), 1e-6f);
        assertEquals(2.7f, decoded.gap(BarSettings.StatusIcon.BATTERY, false), 1e-6f);
        assertEquals(1.037f, decoded.factor(BarSettings.StatusIcon.SIGNAL, false), 1e-6f);
        assertTrue(decoded.overflows(false));
        // Version 7 stored whole dp and percent.
        String v7 = String.join("\n", "7", "1", "EVERYWHERE", "1", "6", "100", "1", "6",
                "80", "100", "100", "100", "100", "100",
                "0", "0", "5", "0", "0", "0",
                "4", "3", "9", "0", "3", "6", "40");
        BarSettings migrated = BarSettings.decode(v7);
        assertEquals(800, migrated.scaleTenths(BarSettings.StatusIcon.SIGNAL, false));
        assertEquals(5f, migrated.offset(BarSettings.StatusIcon.WIFI, false), 0f);
        assertEquals(90, migrated.gapTenths(BarSettings.StatusIcon.WIFI, false));
        assertEquals(40, migrated.mediaRoundness());
    }

    @Test
    public void clockHasSizeAndHeightButNoGap() {
        assertFalse(BarSettings.StatusIcon.CLOCK.hasGap);
        assertTrue(BarSettings.StatusIcon.WIFI.hasGap);
        BarSettings value = BarSettings.DEFAULT.withScale(BarSettings.StatusIcon.CLOCK, false, 1125)
                .withOffset(BarSettings.StatusIcon.CLOCK, false, -15);
        BarSettings decoded = BarSettings.decode(value.encode());
        assertEquals(value, decoded);
        assertEquals(1.125f, decoded.factor(BarSettings.StatusIcon.CLOCK, false), 1e-6f);
        assertEquals(-1.5f, decoded.offset(BarSettings.StatusIcon.CLOCK, false), 1e-6f);
        assertTrue(decoded.overflows(false));
        // Settings saved before the clock existed (six icons) give it stock size and height.
        String sixIcons = String.join("\n", "8", "1", "EVERYWHERE", "1", "6", "100", "1", "6",
                "1000", "1000", "1000", "1000", "1000", "1000",
                "0", "0", "0", "0", "0", "0",
                "40", "30", "40", "0", "30", "60", "100");
        BarSettings old = BarSettings.decode(sixIcons);
        assertEquals(1000, old.scaleTenths(BarSettings.StatusIcon.CLOCK, false));
        assertEquals(0, old.offsetTenths(BarSettings.StatusIcon.CLOCK, false));
        assertEquals(BarSettings.DEFAULT, old);
    }

    @Test
    public void combineSignalRoundTripsAndMigrates() {
        assertTrue(BarSettings.DEFAULT.combineSignal());
        BarSettings separate = BarSettings.DEFAULT.withMediaRoundness(40).withCombineSignal(false);
        assertFalse(separate.combineSignal());
        assertEquals(separate, BarSettings.decode(separate.encode()));
        // Other edits keep it.
        assertFalse(separate.resetIcons(false).resetIcons(true).withEnabled(false)
                .withScale(BarSettings.StatusIcon.WIFI, true, 900).combineSignal());
        // Version 10 had no option: the signal stays combined, everything else is kept.
        // Version 11 is version 12 without the two Samsung battery fields.
        String v11 = separate.encode().replaceFirst("^12", "11");
        v11 = v11.substring(0, v11.lastIndexOf('\n'));
        v11 = v11.substring(0, v11.lastIndexOf('\n'));
        assertEquals(separate, BarSettings.decode(v11));
        String v10 = v11.replaceFirst("^11", "10");
        v10 = v10.substring(0, v10.lastIndexOf('\n'));
        BarSettings migrated = BarSettings.decode(v10);
        assertTrue(migrated.combineSignal());
        assertEquals(40, migrated.mediaRoundness());
        // A version 11 without its last field falls back to defaults.
        assertEquals(BarSettings.DEFAULT, BarSettings.decode(v10.replaceFirst("^10", "11")));
    }

    /** {@code value} as version 9 wrote it: version 10 without the panel's fields. */
    static String version9(BarSettings value) {
        String[] fields = value.encode().split("\n");
        int count = Integer.parseInt(fields[7]);
        fields[0] = "9";
        return String.join("\n", java.util.Arrays.copyOf(fields, 10 + 3 * count));
    }

    private static BarState.Radio radio(BarState.MobileService service, int wifi, boolean data) {
        return new BarState.Radio(service, 4, wifi, false, data, "5G");
    }
}
