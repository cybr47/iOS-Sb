package dev.cybr47.iossb.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalTime;

public class PresentationTest {
    @Test
    public void preferencesRoundTripAutomaticHiddenAndUnicodeCarrier() {
        for (String text : new String[] {null, "", "J", "ਰਾਮਨ • Rogers", "Long\ncarrier"}) {
            BarSettings value = new BarSettings(false, text, BarSettings.BatteryPercent.PANEL,
                    BarSettings.ClockFormat.TWENTY_FOUR, false, false, true);
            assertEquals(value, BarSettings.decode(value.encode()));
        }
        assertNull(BarSettings.decode("invalid version").customCarrier());
    }

    @Test
    public void networkScaleRoundTripsClampsAndReadsVersionOnePreferences() {
        for (int scale : new int[] {50, 75, 100, 135, 150}) {
            BarSettings value = BarSettings.DEFAULT.withNetworkScale(scale);
            assertEquals(scale, BarSettings.decode(value.encode()).networkScale());
        }
        assertEquals(50, BarSettings.DEFAULT.withNetworkScale(10).networkScale());
        assertEquals(150, BarSettings.DEFAULT.withNetworkScale(400).networkScale());
        String legacy = String.join("\n", "1", "1", "PANEL", "TWELVE", "0", "1", "1", "1", "Jio");
        BarSettings migrated = BarSettings.decode(legacy);
        assertEquals("Jio", migrated.customCarrier());
        assertEquals(BarSettings.BatteryPercent.PANEL, migrated.batteryPercent());
        assertEquals(BarSettings.DEFAULT_NETWORK_SCALE, migrated.networkScale());
        assertEquals(BarSettings.DEFAULT, BarSettings.decode("2\n1\nPANEL\nTWELVE\n0\n1\n1\nbad\n0\n"));
    }

    @Test
    public void sharedPercentageAndPanelCarrierSettingsStayIndependent() {
        for (BarSettings.BatteryPercent mode : BarSettings.BatteryPercent.values()) {
            assertEquals(mode == BarSettings.BatteryPercent.EVERYWHERE, mode.shows(false));
            assertEquals(mode != BarSettings.BatteryPercent.HIDDEN, mode.shows(true));
        }
        BarState state = state(12, 59, false);
        BarSettings hidden = new BarSettings(true, "Airtel", BarSettings.BatteryPercent.PANEL,
                BarSettings.ClockFormat.SYSTEM, false, false, false);
        assertEquals("Airtel", state.carrier(hidden, false));
        assertEquals("", state.carrier(hidden, true));
        assertEquals("Jio", state.carrier(BarSettings.DEFAULT, true));
    }

    @Test
    public void wifiHidesMobileRatAndOnlyPanelCanRetainReception() {
        BarSettings retain = new BarSettings(true, null, BarSettings.BatteryPercent.EVERYWHERE,
                BarSettings.ClockFormat.SYSTEM, true, true, true);
        BarState.Radio wifi = radio(BarState.MobileService.IN_SERVICE, 3, true);
        assertFalse(wifi.cellular(false, retain));
        assertFalse(wifi.cellular(true, BarSettings.DEFAULT));
        assertTrue(wifi.cellular(true, retain));
        assertEquals("", wifi.mobileText());
        BarState.Radio cell = radio(BarState.MobileService.IN_SERVICE, -1, true);
        assertEquals("5G", cell.mobileText());
        assertEquals(4, cell.displayedCellBars());
        assertEquals("", radio(BarState.MobileService.IN_SERVICE, -1, false).mobileText());
        assertEquals("SOS", radio(BarState.MobileService.EMERGENCY_ONLY, -1, true).mobileText());
        assertEquals(0, radio(BarState.MobileService.NO_SERVICE, -1, true).displayedCellBars());
        assertEquals("No SIM", radio(BarState.MobileService.NO_SIM, -1, false).mobileText());
        assertFalse(radio(BarState.MobileService.AIRPLANE, 2, true).cellular(true, retain));
        assertTrue(radio(BarState.MobileService.AIRPLANE, -1, false).airplaneIcon());
    }

    @Test
    public void batteryColorPrecedenceMatchesTheSpecAtBoundaries() {
        for (int level : new int[] {0, 1, 5, 9, 10, 19, 20, 25, 50, 75, 99, 100}) {
            BarState.Battery plain = new BarState.Battery(level, false, false);
            assertEquals(level, plain.level());
            assertEquals(level < 20 ? BarState.Fill.LOW : BarState.Fill.NORMAL, plain.fill());
            assertEquals(BarState.Fill.POWER_SAVE, new BarState.Battery(level, false, true).fill());
            assertEquals(BarState.Fill.CHARGING, new BarState.Battery(level, true, true).fill());
        }
        assertEquals(0, new BarState.Battery(-4, false, false).level());
        assertEquals(100, new BarState.Battery(101, true, false).level());
    }

    @Test
    public void midnightNoonAndForcedHourFormatsUseTheRequestedSuffix() {
        assertEquals(new BarState.Clock("12:00", "AM"), state(0, 0, false).clock(BarSettings.DEFAULT));
        assertEquals(new BarState.Clock("12:59", "PM"), state(12, 59, false).clock(BarSettings.DEFAULT));
        assertEquals(new BarState.Clock("00:00", ""), state(0, 0, true).clock(BarSettings.DEFAULT));
        assertEquals(new BarState.Clock("09:41", ""), state(9, 41, true).clock(BarSettings.DEFAULT));
        BarSettings forced24 = new BarSettings(true, null, BarSettings.BatteryPercent.EVERYWHERE,
                BarSettings.ClockFormat.TWENTY_FOUR, true, true, false);
        BarSettings forced12 = new BarSettings(true, null, BarSettings.BatteryPercent.EVERYWHERE,
                BarSettings.ClockFormat.TWELVE, false, true, false);
        assertEquals(new BarState.Clock("21:05", ""), state(21, 5, false).clock(forced24));
        assertEquals(new BarState.Clock("9:05", ""), state(21, 5, true).clock(forced12));
    }

    @Test
    public void notificationOverflowNeverConsumesTheThirdSlotWhenThereIsRoom() {
        for (int eligible = 0; eligible <= 12; eligible++) {
            var result = BarGeometry.notifications(50, eligible, 16, 14, 6);
            assertEquals(Math.min(3, eligible), result.count());
            assertEquals(eligible > 3, result.overflow());
            assertTrue(result.width() <= 50);
        }
        assertEquals(new BarGeometry.Notifications(2, 14, true, 34),
                BarGeometry.notifications(34, 4, 16, 14, 6));
        assertEquals(new BarGeometry.Notifications(0, 16, true, 6),
                BarGeometry.notifications(6, 4, 16, 14, 6));
    }

    @Test
    public void panelBalancesIconsAroundCutoutAndFitsEitherSide() {
        assertEquals(new BarGeometry.SystemIcons(2, 2, false, false),
                BarGeometry.systemIcons(50, 50, 4, 16, 6));
        assertEquals(new BarGeometry.SystemIcons(1, 3, false, false),
                BarGeometry.systemIcons(20, 60, 4, 16, 6));
        assertEquals(new BarGeometry.SystemIcons(2, 2, false, true),
                BarGeometry.systemIcons(32, 38, 12, 16, 6));
        assertEquals(new BarGeometry.SystemIcons(0, 0, false, false),
                BarGeometry.systemIcons(0, 0, 4, 16, 6));
    }

    private static BarState.Radio radio(BarState.MobileService service, int wifi, boolean data) {
        return new BarState.Radio("Jio", service, 4, wifi, false, data, "5G");
    }

    private static BarState state(int hour, int minute, boolean system24) {
        return new BarState(radio(BarState.MobileService.IN_SERVICE, 3, true),
                new BarState.Battery(100, false, false), LocalTime.of(hour, minute), system24);
    }
}
