package dev.cybr47.iossb.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PresentationTest {
    @Test
    public void preferencesRoundTripAndClamp() {
        BarSettings value = new BarSettings(false, BarSettings.BatteryPercent.PANEL, false, 9, java.util.List.of())
                .withScale(BarSettings.StatusIcon.SIGNAL, 750)
                .withScale(BarSettings.StatusIcon.BATTERY, 1400);
        assertEquals(value, BarSettings.decode(value.encode()));
        assertEquals(750, value.scaleTenths(BarSettings.StatusIcon.SIGNAL));
        assertEquals(1000, value.scaleTenths(BarSettings.StatusIcon.WIFI));
        assertEquals(500, BarSettings.DEFAULT.withScale(BarSettings.StatusIcon.WIFI, 100).scaleTenths(BarSettings.StatusIcon.WIFI));
        assertEquals(1500, BarSettings.DEFAULT.withScale(BarSettings.StatusIcon.PERCENT, 4000).scaleTenths(BarSettings.StatusIcon.PERCENT));
        assertEquals(0, BarSettings.DEFAULT.withClockGap(-3).clockGap());
        assertEquals(16, BarSettings.DEFAULT.withClockGap(99).clockGap());
        assertEquals(BarSettings.DEFAULT, BarSettings.decode("garbage"));
        assertEquals(BarSettings.DEFAULT, BarSettings.decode("4\n1\nNOPE\n1\n6"));
        assertEquals(BarSettings.DEFAULT, BarSettings.decode("5\n1\nEVERYWHERE\n1\n6\nbad\n1"));
        assertEquals(BarSettings.DEFAULT, BarSettings.decode(null));
        // A version 4 value from a build with fewer icons fills the rest with 100%.
        assertEquals(1000, BarSettings.decode("4\n1\nEVERYWHERE\n1\n6\n80").scaleTenths(BarSettings.StatusIcon.NETWORK));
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
        assertEquals(1300, v3.scaleTenths(BarSettings.StatusIcon.NETWORK));
        assertEquals(1000, v3.scaleTenths(BarSettings.StatusIcon.SIGNAL));
        assertEquals(8, v3.clockGap());
        assertFalse(v3.networkType());
    }

    @Test
    public void notificationShapeRoundTripsAndMigrates() {
        BarSettings value = BarSettings.DEFAULT.withNotificationRoundness(40).withContinuousCorners(false)
                .withScale(BarSettings.StatusIcon.WIFI, 1200);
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
        assertEquals(800, v4.scaleTenths(BarSettings.StatusIcon.SIGNAL));
        assertEquals(1200, v4.scaleTenths(BarSettings.StatusIcon.WIFI));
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
        assertFalse(wifi.showsCellular(false));
        assertTrue(wifi.showsCellular(true));
        assertEquals("", wifi.mobileText(false, true));
        assertEquals("", wifi.mobileText(true, true));

        BarState.Radio cell = radio(BarState.MobileService.IN_SERVICE, -1, true);
        assertTrue(cell.showsCellular(false));
        assertTrue(cell.showsCellular(true));
        assertEquals("5G", cell.mobileText(false, true));
        assertEquals("", cell.mobileText(false, false));
        assertEquals("", radio(BarState.MobileService.IN_SERVICE, -1, false).mobileText(false, true));

        assertFalse(radio(BarState.MobileService.AIRPLANE, 2, true).showsCellular(true));
        assertFalse(radio(BarState.MobileService.NO_SIM, -1, false).showsCellular(true));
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
                .withOffset(BarSettings.StatusIcon.WIFI, 80)
                .withOffset(BarSettings.StatusIcon.BATTERY, -160)
                .withGap(BarSettings.StatusIcon.SIGNAL, 120)
                .withScale(BarSettings.StatusIcon.PERCENT, 900);
        assertEquals(value, BarSettings.decode(value.encode()));
        assertEquals(80, value.offsetTenths(BarSettings.StatusIcon.WIFI));
        assertEquals(16f, value.maxOffset(), 0f);
        // Defaults are the spacing the cluster has always drawn.
        assertEquals(40, BarSettings.DEFAULT.gapTenths(BarSettings.StatusIcon.SIGNAL));
        assertEquals(30, BarSettings.DEFAULT.gapTenths(BarSettings.StatusIcon.NETWORK));
        assertEquals(40, BarSettings.DEFAULT.gapTenths(BarSettings.StatusIcon.WIFI));
        assertEquals(60, BarSettings.DEFAULT.gapTenths(BarSettings.StatusIcon.PERCENT));
        assertEquals(30, BarSettings.DEFAULT.gapTenths(BarSettings.StatusIcon.BATTERY));
        assertEquals(0, BarSettings.DEFAULT.gapTenths(BarSettings.StatusIcon.AIRPLANE));
        assertEquals(0f, BarSettings.DEFAULT.maxOffset(), 0f);
        // Clamped to 16 dp either way and to 0 to 16 dp of gap.
        assertEquals(160, BarSettings.DEFAULT.withOffset(BarSettings.StatusIcon.SIGNAL, 400).offsetTenths(BarSettings.StatusIcon.SIGNAL));
        assertEquals(-160, BarSettings.DEFAULT.withOffset(BarSettings.StatusIcon.SIGNAL, -400).offsetTenths(BarSettings.StatusIcon.SIGNAL));
        assertEquals(0, BarSettings.DEFAULT.withGap(BarSettings.StatusIcon.WIFI, -20).gapTenths(BarSettings.StatusIcon.WIFI));
        assertEquals(160, BarSettings.DEFAULT.withGap(BarSettings.StatusIcon.WIFI, 300).gapTenths(BarSettings.StatusIcon.WIFI));
        // Resetting one icon restores its size, height and gap only.
        BarSettings reset = value.resetIcon(BarSettings.StatusIcon.WIFI);
        assertEquals(0, reset.offsetTenths(BarSettings.StatusIcon.WIFI));
        assertEquals(-160, reset.offsetTenths(BarSettings.StatusIcon.BATTERY));
        assertEquals(BarSettings.DEFAULT.withEnabled(value.enabled()), value.resetIcons());
        // Version 5 keeps everything and gets centred icons with default gaps.
        BarSettings v5 = BarSettings.decode("5\n1\nPANEL\n0\n9\n40\n0\n80\n100\n120");
        assertEquals(800, v5.scaleTenths(BarSettings.StatusIcon.SIGNAL));
        assertEquals(40, v5.notificationRoundness());
        assertEquals(0, v5.offsetTenths(BarSettings.StatusIcon.SIGNAL));
        assertEquals(40, v5.gapTenths(BarSettings.StatusIcon.WIFI));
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
        assertEquals(BarSettings.MusicWaves.OFF, off.resetIcons().withEnabled(false).withNotificationRoundness(10)
                .musicWaves());
        // Version 8 had no wave mode: it gets Smooth and keeps everything else.
        String v8 = off.encode().replaceFirst("^9", "8");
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
        assertTrue(value.encode().startsWith("9\n"));
        // Independent of the notification slider, clamped to 0 to 100.
        BarSettings stock = BarSettings.DEFAULT.withContinuousCorners(false);
        assertFalse(stock.customMediaCorners());
        assertTrue(stock.withMediaRoundness(50).customMediaCorners());
        assertFalse(stock.withMediaRoundness(50).customCorners());
        assertEquals(0, BarSettings.DEFAULT.withMediaRoundness(-1).mediaRoundness());
        assertEquals(100, BarSettings.DEFAULT.withMediaRoundness(400).mediaRoundness());
        // Other edits and icon resets keep it.
        assertEquals(30, value.withGap(BarSettings.StatusIcon.WIFI, 90).resetIcons().withEnabled(false).mediaRoundness());
        // Version 6 has no music card value and gets One UI's radius.
        String v6 = value.encode().replaceFirst("^9", "6");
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
                .withOffset(BarSettings.StatusIcon.WIFI, 3)
                .withGap(BarSettings.StatusIcon.BATTERY, 27)
                .withScale(BarSettings.StatusIcon.SIGNAL, 1037);
        BarSettings decoded = BarSettings.decode(value.encode());
        assertEquals(value, decoded);
        assertEquals(0.3f, decoded.offset(BarSettings.StatusIcon.WIFI), 1e-6f);
        assertEquals(2.7f, decoded.gap(BarSettings.StatusIcon.BATTERY), 1e-6f);
        assertEquals(1.037f, decoded.factor(BarSettings.StatusIcon.SIGNAL), 1e-6f);
        assertEquals(0.3f, decoded.maxOffset(), 1e-6f);
        // Version 7 stored whole dp and percent.
        String v7 = String.join("\n", "7", "1", "EVERYWHERE", "1", "6", "100", "1", "6",
                "80", "100", "100", "100", "100", "100",
                "0", "0", "5", "0", "0", "0",
                "4", "3", "9", "0", "3", "6", "40");
        BarSettings migrated = BarSettings.decode(v7);
        assertEquals(800, migrated.scaleTenths(BarSettings.StatusIcon.SIGNAL));
        assertEquals(5f, migrated.offset(BarSettings.StatusIcon.WIFI), 0f);
        assertEquals(90, migrated.gapTenths(BarSettings.StatusIcon.WIFI));
        assertEquals(40, migrated.mediaRoundness());
    }

    @Test
    public void clockHasSizeAndHeightButNoGap() {
        assertFalse(BarSettings.StatusIcon.CLOCK.hasGap);
        assertTrue(BarSettings.StatusIcon.WIFI.hasGap);
        BarSettings value = BarSettings.DEFAULT.withScale(BarSettings.StatusIcon.CLOCK, 1125)
                .withOffset(BarSettings.StatusIcon.CLOCK, -15);
        BarSettings decoded = BarSettings.decode(value.encode());
        assertEquals(value, decoded);
        assertEquals(1.125f, decoded.factor(BarSettings.StatusIcon.CLOCK), 1e-6f);
        assertEquals(-1.5f, decoded.offset(BarSettings.StatusIcon.CLOCK), 1e-6f);
        assertEquals(1.5f, decoded.maxOffset(), 1e-6f);
        // Settings saved before the clock existed (six icons) give it stock size and height.
        String sixIcons = String.join("\n", "8", "1", "EVERYWHERE", "1", "6", "100", "1", "6",
                "1000", "1000", "1000", "1000", "1000", "1000",
                "0", "0", "0", "0", "0", "0",
                "40", "30", "40", "0", "30", "60", "100");
        BarSettings old = BarSettings.decode(sixIcons);
        assertEquals(1000, old.scaleTenths(BarSettings.StatusIcon.CLOCK));
        assertEquals(0, old.offsetTenths(BarSettings.StatusIcon.CLOCK));
        assertEquals(BarSettings.DEFAULT, old);
    }

    private static BarState.Radio radio(BarState.MobileService service, int wifi, boolean data) {
        return new BarState.Radio(service, 4, wifi, false, data, "5G");
    }
}
