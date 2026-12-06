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

    private static BarState.Radio radio(BarState.MobileService service, int wifi, boolean data) {
        return new BarState.Radio(service, 4, wifi, false, data, "5G");
    }
}
