package dev.cybr47.iossb.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PresentationTest {
    @Test
    public void preferencesRoundTripAndClamp() {
        BarSettings value = new BarSettings(false, BarSettings.BatteryPercent.PANEL, false, 9, java.util.List.of())
                .withScale(BarSettings.StatusIcon.SIGNAL, 75)
                .withScale(BarSettings.StatusIcon.BATTERY, 140);
        assertEquals(value, BarSettings.decode(value.encode()));
        assertEquals(75, value.scale(BarSettings.StatusIcon.SIGNAL));
        assertEquals(100, value.scale(BarSettings.StatusIcon.WIFI));
        assertEquals(50, BarSettings.DEFAULT.withScale(BarSettings.StatusIcon.WIFI, 10).scale(BarSettings.StatusIcon.WIFI));
        assertEquals(150, BarSettings.DEFAULT.withScale(BarSettings.StatusIcon.PERCENT, 400).scale(BarSettings.StatusIcon.PERCENT));
        assertEquals(0, BarSettings.DEFAULT.withClockGap(-3).clockGap());
        assertEquals(16, BarSettings.DEFAULT.withClockGap(99).clockGap());
        assertEquals(BarSettings.DEFAULT, BarSettings.decode("garbage"));
        assertEquals(BarSettings.DEFAULT, BarSettings.decode("4\n1\nNOPE\n1\n6"));
        assertEquals(BarSettings.DEFAULT, BarSettings.decode("5\n1\nEVERYWHERE\n1\n6\nbad\n1"));
        assertEquals(BarSettings.DEFAULT, BarSettings.decode(null));
        // A version 4 value from a build with fewer icons fills the rest with 100%.
        assertEquals(100, BarSettings.decode("4\n1\nEVERYWHERE\n1\n6\n80").scale(BarSettings.StatusIcon.NETWORK));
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
        assertEquals(130, v3.scale(BarSettings.StatusIcon.NETWORK));
        assertEquals(100, v3.scale(BarSettings.StatusIcon.SIGNAL));
        assertEquals(8, v3.clockGap());
        assertFalse(v3.networkType());
    }

    @Test
    public void notificationShapeRoundTripsAndMigrates() {
        BarSettings value = BarSettings.DEFAULT.withNotificationRoundness(40).withContinuousCorners(false)
                .withScale(BarSettings.StatusIcon.WIFI, 120);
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
        assertEquals(80, v4.scale(BarSettings.StatusIcon.SIGNAL));
        assertEquals(120, v4.scale(BarSettings.StatusIcon.WIFI));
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
        assertEquals(BarState.Fill.CHARGING, new BarState.Battery(5, true, true).fill());
        assertEquals(BarState.Fill.POWER_SAVE, new BarState.Battery(5, false, true).fill());
        assertEquals(100, new BarState.Battery(140, false, false).level());
        assertEquals(0, new BarState.Battery(-4, false, false).level());
    }

    @Test
    public void iconPositionsAndGapsRoundTripAndMigrate() {
        BarSettings value = BarSettings.DEFAULT
                .withOffset(BarSettings.StatusIcon.WIFI, 8)
                .withOffset(BarSettings.StatusIcon.BATTERY, -16)
                .withGap(BarSettings.StatusIcon.SIGNAL, 12)
                .withScale(BarSettings.StatusIcon.PERCENT, 90);
        assertEquals(value, BarSettings.decode(value.encode()));
        assertEquals(8, value.offset(BarSettings.StatusIcon.WIFI));
        assertEquals(16, value.maxOffset());
        // Defaults are the spacing the cluster has always drawn.
        assertEquals(4, BarSettings.DEFAULT.gap(BarSettings.StatusIcon.SIGNAL));
        assertEquals(3, BarSettings.DEFAULT.gap(BarSettings.StatusIcon.NETWORK));
        assertEquals(4, BarSettings.DEFAULT.gap(BarSettings.StatusIcon.WIFI));
        assertEquals(6, BarSettings.DEFAULT.gap(BarSettings.StatusIcon.PERCENT));
        assertEquals(3, BarSettings.DEFAULT.gap(BarSettings.StatusIcon.BATTERY));
        assertEquals(0, BarSettings.DEFAULT.gap(BarSettings.StatusIcon.AIRPLANE));
        assertEquals(0, BarSettings.DEFAULT.maxOffset());
        // Clamped to 16 dp either way and to 0 to 16 dp of gap.
        assertEquals(16, BarSettings.DEFAULT.withOffset(BarSettings.StatusIcon.SIGNAL, 40).offset(BarSettings.StatusIcon.SIGNAL));
        assertEquals(-16, BarSettings.DEFAULT.withOffset(BarSettings.StatusIcon.SIGNAL, -40).offset(BarSettings.StatusIcon.SIGNAL));
        assertEquals(0, BarSettings.DEFAULT.withGap(BarSettings.StatusIcon.WIFI, -2).gap(BarSettings.StatusIcon.WIFI));
        assertEquals(16, BarSettings.DEFAULT.withGap(BarSettings.StatusIcon.WIFI, 30).gap(BarSettings.StatusIcon.WIFI));
        // Resetting one icon restores its size, height and gap only.
        BarSettings reset = value.resetIcon(BarSettings.StatusIcon.WIFI);
        assertEquals(0, reset.offset(BarSettings.StatusIcon.WIFI));
        assertEquals(-16, reset.offset(BarSettings.StatusIcon.BATTERY));
        assertEquals(BarSettings.DEFAULT.withEnabled(value.enabled()), value.resetIcons());
        // Version 5 keeps everything and gets centred icons with default gaps.
        BarSettings v5 = BarSettings.decode("5\n1\nPANEL\n0\n9\n40\n0\n80\n100\n120");
        assertEquals(80, v5.scale(BarSettings.StatusIcon.SIGNAL));
        assertEquals(40, v5.notificationRoundness());
        assertEquals(0, v5.offset(BarSettings.StatusIcon.SIGNAL));
        assertEquals(4, v5.gap(BarSettings.StatusIcon.WIFI));
        // A truncated version 6 falls back to defaults.
        assertEquals(BarSettings.DEFAULT, BarSettings.decode("6\n1\nEVERYWHERE\n1\n6\n100\n1\n6\n100"));
    }

    @Test
    public void musicCardRoundnessRoundTripsAndMigrates() {
        BarSettings value = BarSettings.DEFAULT.withMediaRoundness(30).withNotificationRoundness(70);
        BarSettings decoded = BarSettings.decode(value.encode());
        assertEquals(value, decoded);
        assertEquals(30, decoded.mediaRoundness());
        assertEquals(70, decoded.notificationRoundness());
        assertTrue(value.encode().startsWith("7\n"));
        // Independent of the notification slider, clamped to 0 to 100.
        BarSettings stock = BarSettings.DEFAULT.withContinuousCorners(false);
        assertFalse(stock.customMediaCorners());
        assertTrue(stock.withMediaRoundness(50).customMediaCorners());
        assertFalse(stock.withMediaRoundness(50).customCorners());
        assertEquals(0, BarSettings.DEFAULT.withMediaRoundness(-1).mediaRoundness());
        assertEquals(100, BarSettings.DEFAULT.withMediaRoundness(400).mediaRoundness());
        // Other edits and icon resets keep it.
        assertEquals(30, value.withGap(BarSettings.StatusIcon.WIFI, 9).resetIcons().withEnabled(false).mediaRoundness());
        // Version 6 has no music card value and gets One UI's radius.
        String v6 = value.encode().replaceFirst("^7", "6");
        v6 = v6.substring(0, v6.lastIndexOf('\n'));
        BarSettings migrated = BarSettings.decode(v6);
        assertEquals(BarSettings.DEFAULT_ROUNDNESS, migrated.mediaRoundness());
        assertEquals(70, migrated.notificationRoundness());
        // A version 7 without its last field falls back to defaults.
        assertEquals(BarSettings.DEFAULT, BarSettings.decode(v6.replaceFirst("^6", "7")));
    }

    private static BarState.Radio radio(BarState.MobileService service, int wifi, boolean data) {
        return new BarState.Radio(service, 4, wifi, false, data, "5G");
    }
}
