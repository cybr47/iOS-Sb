package dev.cybr47.iossb.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

public class IosIconsTest {
    @Test
    public void batteryIsOutlinedWithACentredTerminal() {
        // The terminal, body and fill share one horizontal axis.
        float axis = IosSpec.BATTERY_H / 2f;
        assertEquals(axis, IosSpec.TERMINAL_TOP + IosSpec.TERMINAL_H / 2f, 1e-4f);
        assertEquals(axis, IosSpec.BODY_TOP + IosSpec.BODY_H / 2f, 1e-4f);
        assertEquals(axis, IosSpec.FILL_TOP + IosSpec.FILL_H / 2f, 1e-4f);
        assertEquals(axis, IosSpec.BOLT_CY, 1e-4f);
        // A full battery still has a gap of 1 pt between the rim and the fill on every side.
        float rim = IosSpec.BODY_STROKE / 2f;
        assertEquals(1f, IosSpec.FILL_LEFT - (IosSpec.BODY_LEFT + rim), 1e-4f);
        assertEquals(1f, IosSpec.FILL_TOP - (IosSpec.BODY_TOP + rim), 1e-4f);
        assertEquals(1f, IosSpec.BODY_LEFT + IosSpec.BODY_W - rim
                - (IosSpec.FILL_LEFT + IosSpec.fillWidth(100)), 1e-4f);
        // The terminal sits outside the rim and inside the icon.
        assertTrue(IosSpec.TERMINAL_LEFT > IosSpec.BODY_LEFT + IosSpec.BODY_W + rim);
        assertEquals(IosSpec.BATTERY_W, IosSpec.TERMINAL_LEFT + IosSpec.TERMINAL_W, 1e-3f);
        assertEquals(.4f, IosSpec.BODY_OPACITY, 0f);
    }

    @Test
    public void batteryFillFollowsTheLevel() {
        float width = 0;
        for (int level = 0; level <= 100; level++) {
            float next = IosSpec.fillWidth(level);
            assertTrue(next >= width && next >= 1f && next <= IosSpec.FILL_W);
            width = next;
            // The corners never need more than the fill has.
            assertTrue(IosSpec.fillRadius(level) * 2f <= next + 1e-4f);
            assertTrue(IosSpec.fillHeight(level) <= IosSpec.FILL_H);
        }
        assertEquals(10.5f, IosSpec.fillWidth(50), 1e-4f);
        assertEquals(21f, IosSpec.fillWidth(100), 1e-4f);
        assertEquals(1f, IosSpec.fillWidth(0), 0f);
    }

    @Test
    public void signalBarsRiseToTheFullHeight() {
        for (int i = 1; i < 4; i++) assertTrue(IosSpec.barHeight(i) > IosSpec.barHeight(i - 1));
        assertEquals(IosSpec.SIGNAL_H, IosSpec.barHeight(3), 0f);
        assertEquals(IosSpec.SIGNAL_W, 3 * IosSpec.BAR_STEP + IosSpec.BAR_W, 1e-3f);
        assertEquals(.2f, IosSpec.INACTIVE, 0f);
        assertEquals(IosSpec.WIFI_H, IosSpec.WIFI_CY + IosSpec.WIFI_STROKE / 2f, 1e-3f);
    }

    @Test
    public void everyNetworkTypeHasAShapeOrStaysText() {
        for (String label : new String[] {"5G", "5G+", "5G UW", "5G UC", "5G E", "LTE", "LTE+", "LTE-A",
                "4G", "4G+", "3G", "2G", "H", "H+", "1x", "E", "G", "SOS"}) {
            assertTrue(label, NetworkLabel.supports(label));
        }
        for (String label : new String[] {"", "No SIM", "6G", "5G XY", "UW", "W+"}) {
            assertFalse(label, NetworkLabel.supports(label));
        }
    }

    /** The icons the owner wants to keep, privacy indicators and icons with another meaning. */
    @Test
    public void nativeIconsAreNeverReplaced() {
        Set<String> replaced = new HashSet<>();
        for (StatusSymbol symbol : StatusSymbol.values()) {
            for (String name : symbol.resources()) assertTrue("listed twice: " + name, replaced.add(name));
        }
        assertEquals(Set.of("sec_stat_sys_data_bluetooth", "sec_stat_sys_data_bluetooth_connected",
                "stat_sys_alarm", "stat_sys_vpn_ic", "stat_sys_branded_vpn", "stat_sys_headset",
                "stat_sys_headset_mic", "stat_sys_rotate_portrait", "stat_sys_cast",
                "stat_sys_screen_record", "stat_sys_tty_mode"), replaced);
        for (String name : replaced) {
            for (String kept : new String[] {"hotspot", "tether", "ringer", "vibrate", "silent", "mute", "zen",
                    "disturb", "dormant", "location", "camera", "mic_", "privacy", "sensors", "satellite",
                    "emergency", "no_internet", "securewifi", "landscape", "data_saver"}) {
                assertFalse(name, name.contains(kept));
            }
        }
        assertEquals(0, StatusSymbol.AIRPLANE.resources().length);
    }

    @Test
    public void symbolsFitSamsungsBoxes() {
        float density = 3f;
        // Widest and narrowest boxes in this SystemUI, in dp.
        int[][] boxes = {{13, 14}, {14, 14}, {17, 17}, {21, 21}, {22, 17}, {21, 18}};
        for (StatusSymbol symbol : StatusSymbol.values()) {
            for (int[] box : boxes) {
                int width = Math.round(box[0] * density), height = Math.round(box[1] * density);
                float scale = symbol.scale(width, height, density);
                assertTrue(symbol.width * scale <= width + 1e-3f);
                assertTrue(symbol.height * scale <= height + 1e-3f);
                assertTrue(scale <= IosSpec.DP_PER_POINT * density);
            }
        }
        assertTrue(StatusSymbol.BLUETOOTH_ON.opacity < StatusSymbol.BLUETOOTH_CONNECTED.opacity);
    }
}
