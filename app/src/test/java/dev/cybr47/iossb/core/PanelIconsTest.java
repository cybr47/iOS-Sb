package dev.cybr47.iossb.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import dev.cybr47.iossb.core.BarSettings.StatusIcon;

import org.junit.Test;

/** The status bar and the panel header have separate icon sizes, heights and gaps. */
public class PanelIconsTest {
    @Test
    public void surfacesAreIndependent() {
        BarSettings value = BarSettings.DEFAULT.withScale(StatusIcon.WIFI, true, 1250)
                .withOffset(StatusIcon.BATTERY, true, -12).withGap(StatusIcon.ALARM, true, 55);
        assertEquals(1250, value.scaleTenths(StatusIcon.WIFI, true));
        assertEquals(1000, value.scaleTenths(StatusIcon.WIFI, false));
        assertEquals(-12, value.offsetTenths(StatusIcon.BATTERY, true));
        assertEquals(0, value.offsetTenths(StatusIcon.BATTERY, false));
        assertEquals(55, value.gapTenths(StatusIcon.ALARM, true));
        assertTrue(value.overflows(true));
        assertFalse(value.overflows(false));
        assertTrue(value.adjusted(StatusIcon.ALARM, true));
        assertFalse(value.adjusted(StatusIcon.ALARM, false));

        BarSettings home = value.withScale(StatusIcon.WIFI, false, 800);
        assertEquals(800, home.scaleTenths(StatusIcon.WIFI, false));
        assertEquals(1250, home.scaleTenths(StatusIcon.WIFI, true));
        // Resetting one surface leaves the other.
        assertEquals(1250, home.resetIcons(false).scaleTenths(StatusIcon.WIFI, true));
        assertEquals(1000, home.resetIcons(false).scaleTenths(StatusIcon.WIFI, false));
        assertEquals(800, home.resetIcons(true).scaleTenths(StatusIcon.WIFI, false));
        assertEquals(1000, home.resetIcon(StatusIcon.WIFI, true).scaleTenths(StatusIcon.WIFI, true));
        assertEquals(BarSettings.DEFAULT, home.resetIcons(false).resetIcons(true));
    }

    @Test
    public void panelValuesRoundTrip() {
        BarSettings value = BarSettings.DEFAULT.withScale(StatusIcon.SIGNAL, false, 1100)
                .withScale(StatusIcon.SIGNAL, true, 900).withOffset(StatusIcon.NFC, true, 7)
                .withGap(StatusIcon.HEADSET, true, -20);
        assertTrue(value.encode().startsWith("13\n"));
        BarSettings decoded = BarSettings.decode(value.encode());
        assertEquals(value, decoded);
        assertEquals(900, decoded.scaleTenths(StatusIcon.SIGNAL, true));
        assertEquals(1100, decoded.scaleTenths(StatusIcon.SIGNAL, false));
        assertEquals(7, decoded.offsetTenths(StatusIcon.NFC, true));
        assertEquals(-20, decoded.gapTenths(StatusIcon.HEADSET, true));
    }

    @Test
    public void version9PanelTakesStatusBarValues() {
        BarSettings home = BarSettings.DEFAULT.withScale(StatusIcon.WIFI, false, 1300)
                .withOffset(StatusIcon.ALARM, false, 9).withGap(StatusIcon.BATTERY, false, 50);
        BarSettings migrated = BarSettings.decode(PresentationTest.version9(home));
        assertEquals(1300, migrated.scaleTenths(StatusIcon.WIFI, false));
        assertEquals(1300, migrated.scaleTenths(StatusIcon.WIFI, true));
        assertEquals(9, migrated.offsetTenths(StatusIcon.ALARM, true));
        assertEquals(50, migrated.gapTenths(StatusIcon.BATTERY, true));
        assertEquals(migrated, BarSettings.decode(migrated.encode()));
    }

    @Test
    public void truncatedPanelFieldsFallBack() {
        String v10 = BarSettings.DEFAULT.withScale(StatusIcon.WIFI, true, 1300).encode();
        assertEquals(BarSettings.DEFAULT, BarSettings.decode(v10.substring(0, v10.lastIndexOf('\n'))));
    }
}
