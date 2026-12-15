package dev.cybr47.iossb.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import dev.cybr47.iossb.core.BarSettings.StatusIcon;

import org.junit.Test;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Size and position of the icons One UI places itself. */
public class NativeIconsTest {
    @Test
    public void everyIconIsInExactlyOneSection() {
        Set<StatusIcon> seen = EnumSet.noneOf(StatusIcon.class);
        for (StatusIcon icon : StatusIcon.HOME) assertTrue(icon.name(), seen.add(icon));
        for (StatusIcon icon : StatusIcon.PANEL) {
            assertTrue(icon.name(), seen.add(icon));
            assertTrue(icon.name(), icon.isNative());
        }
        assertEquals(EnumSet.allOf(StatusIcon.class), seen);
    }

    /** Privacy indicators and the slots the module already draws must never be listed. */
    @Test
    public void slotsAreUniqueAndNeverPrivacyIndicators() {
        Set<String> slots = new HashSet<>();
        for (StatusIcon icon : StatusIcon.values()) {
            for (String slot : icon.slots) assertTrue(slot, slots.add(slot));
        }
        assertEquals(Set.of("hotspot", "mute", "volume", "zen", "location", "managed_profile", "bluetooth",
                "bluetooth_connected", "vpn", "alarm_clock", "nfc", "headset", "rotate", "data_saver"), slots);
        for (String never : List.of("camera", "microphone", "sensors_off", "wifi", "mobile", "airplane")) {
            assertFalse(never, slots.contains(never));
        }
    }

    @Test
    public void silentAndVibrateAreIndependent() {
        BarSettings value = BarSettings.DEFAULT.withScale(StatusIcon.SILENT, false, 1203)
                .withOffset(StatusIcon.VIBRATE, false, -7).withGap(StatusIcon.SILENT, false, -35);
        BarSettings decoded = BarSettings.decode(value.encode());
        assertEquals(value, decoded);
        assertEquals(1203, decoded.scaleTenths(StatusIcon.SILENT, false));
        assertEquals(1000, decoded.scaleTenths(StatusIcon.VIBRATE, false));
        assertEquals(0, decoded.offsetTenths(StatusIcon.SILENT, false));
        assertEquals(-7, decoded.offsetTenths(StatusIcon.VIBRATE, false));
        assertEquals(-35, decoded.gapTenths(StatusIcon.SILENT, false));
        assertFalse(decoded.resetIcon(StatusIcon.SILENT, false).adjusted(StatusIcon.SILENT, false));
        assertTrue(decoded.resetIcon(StatusIcon.SILENT, false).adjusted(StatusIcon.VIBRATE, false));
        assertEquals(BarSettings.DEFAULT, decoded.resetIcons(false));
    }

    @Test
    public void gapCanShrinkForNativeIconsOnly() {
        assertEquals(-80, BarSettings.DEFAULT.withGap(StatusIcon.ALARM, false, -300).gapTenths(StatusIcon.ALARM, false));
        assertEquals(160, BarSettings.DEFAULT.withGap(StatusIcon.ALARM, false, 300).gapTenths(StatusIcon.ALARM, false));
        assertEquals(0, BarSettings.DEFAULT.withGap(StatusIcon.WIFI, false, -300).gapTenths(StatusIcon.WIFI, false));
    }

    /** Stock clipping stays unless an icon can really leave its place. */
    @Test
    public void clippingIsLiftedOnlyWhenNeeded() {
        assertFalse(BarSettings.DEFAULT.overflows(false));
        assertFalse(BarSettings.DEFAULT.withScale(StatusIcon.HOTSPOT, false, 800).withGap(StatusIcon.HOTSPOT, false, 30).overflows(false));
        assertTrue(BarSettings.DEFAULT.withScale(StatusIcon.HOTSPOT, false, 1001).overflows(false));
        assertTrue(BarSettings.DEFAULT.withOffset(StatusIcon.NFC, false, 1).overflows(false));
        assertTrue(BarSettings.DEFAULT.withGap(StatusIcon.NFC, false, -1).overflows(false));
    }

    /** Version 0.5.0 saved seven icons; its settings load unchanged and the new icons are stock. */
    @Test
    public void settingsFromVersion050KeepEverything() {
        String saved = String.join("\n", "9", "0", "PANEL", "0", "9", "40", "0", "7",
                "1100", "1000", "900", "1000", "1000", "1000", "1050",
                "5", "0", "-3", "0", "0", "0", "8",
                "45", "30", "40", "0", "30", "60", "0", "70", "OFF");
        BarSettings value = BarSettings.decode(saved);
        assertFalse(value.enabled());
        assertEquals(BarSettings.BatteryPercent.PANEL, value.batteryPercent());
        assertEquals(40, value.notificationRoundness());
        assertFalse(value.continuousCorners());
        assertEquals(70, value.mediaRoundness());
        assertEquals(BarSettings.MusicWaves.OFF, value.musicWaves());
        assertEquals(1100, value.scaleTenths(StatusIcon.SIGNAL, false));
        assertEquals(-3, value.offsetTenths(StatusIcon.WIFI, false));
        assertEquals(8, value.offsetTenths(StatusIcon.CLOCK, false));
        for (StatusIcon icon : StatusIcon.values()) if (icon.isNative()) assertFalse(value.adjusted(icon, false));
        assertEquals(value, BarSettings.decode(value.encode()));
    }

    /** The notification options do not depend on the status bar switch. */
    @Test
    public void notificationOptionsSurviveTheStatusBarSwitch() {
        BarSettings off = BarSettings.DEFAULT.withNotificationRoundness(60).withMediaRoundness(50).withEnabled(false);
        assertTrue(off.customCorners());
        assertTrue(off.customMediaCorners());
        assertTrue(off.continuousCorners());
        assertEquals(60, off.notificationRoundness());
        assertEquals(BarSettings.MusicWaves.SMOOTH, off.musicWaves());
    }
}
