package dev.cybr47.iossb.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** One UI 6's standing battery: its setting, Samsung's paths and its level and colour rules. */
public class SamsungBatteryTest {
    @Test
    public void settingRoundTripsAndMigrates() {
        assertFalse(BarSettings.DEFAULT.samsungBattery());
        assertEquals(BarSettings.SamsungPercent.LEFT, BarSettings.DEFAULT.samsungPercent());
        for (BarSettings.SamsungPercent placement : BarSettings.SamsungPercent.values()) {
            BarSettings value = BarSettings.DEFAULT.withEnabled(false).withSamsungBattery(true)
                    .withSamsungPercent(placement);
            assertTrue(value.encode().startsWith("12\n"));
            assertEquals(value, BarSettings.decode(value.encode()));
        }
        BarSettings on = BarSettings.DEFAULT.withSamsungBattery(true)
                .withSamsungPercent(BarSettings.SamsungPercent.RIGHT);
        // Other edits keep it.
        BarSettings edited = on.withEnabled(false).withCombineSignal(false).resetIcons(true)
                .withScale(BarSettings.StatusIcon.WIFI, false, 900).withMediaRoundness(20);
        assertTrue(edited.samsungBattery());
        assertEquals(BarSettings.SamsungPercent.RIGHT, edited.samsungPercent());
        // Version 11 had no such option: it is off, with the percentage on the left.
        String v11 = on.encode().replaceFirst("^12", "11");
        v11 = v11.substring(0, v11.lastIndexOf('\n'));
        v11 = v11.substring(0, v11.lastIndexOf('\n'));
        BarSettings migrated = BarSettings.decode(v11);
        assertFalse(migrated.samsungBattery());
        assertEquals(BarSettings.SamsungPercent.LEFT, migrated.samsungPercent());
        // A version 12 missing its last field, or with an unknown position, falls back to defaults.
        String cut = on.encode();
        assertEquals(BarSettings.DEFAULT, BarSettings.decode(cut.substring(0, cut.lastIndexOf('\n'))));
        assertEquals(BarSettings.DEFAULT, BarSettings.decode(cut.replaceFirst("RIGHT$", "MIDDLE")));
    }

    @Test
    public void samsungPathsParse() {
        PathData cap = new PathData(SamsungSpec.CAP);
        assertEquals(0f, cap.minX, 0f);
        assertEquals(8f, cap.maxX, 0f);
        assertEquals(.991f, cap.minY, 1e-6f);
        assertEquals(SamsungSpec.BODY_TOP, cap.maxY, 1e-6f);
        assertEquals(12, cap.commands.size());

        PathData base = new PathData(SamsungSpec.BASE);
        assertEquals(SamsungSpec.BODY_BOTTOM, base.minY, 1e-6f);
        assertEquals(13.009f, base.maxY, 1e-6f);
        assertEquals(0f, base.minX, 0f);
        assertEquals(8f, base.maxX, 0f);

        PathData bolt = new PathData(SamsungSpec.BOLT);
        assertTrue(bolt.minX > 1.5f && bolt.maxX < 6.5f);
        // Within the body, give or take a curve control point (11.114).
        assertTrue(bolt.minY > SamsungSpec.BODY_TOP && bolt.maxY < SamsungSpec.BODY_BOTTOM + .2f);
        for (PathData path : new PathData[] {cap, base, bolt}) {
            assertEquals('M', path.commands.get(0)[0]);
            assertEquals('Z', path.commands.get(path.commands.size() - 1)[0]);
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void relativeCommandsAreRefused() {
        new PathData("m1,1l2,2z");
    }

    @Test
    public void levelRulesFollowOneUi6() {
        assertEquals(0f, SamsungSpec.fillFraction(0), 0f);
        assertEquals(0f, SamsungSpec.fillFraction(15), 0f);
        assertEquals(1f / 80f, SamsungSpec.fillFraction(16), 1e-6f);
        assertEquals(.5f, SamsungSpec.fillFraction(55), 1e-6f);
        assertEquals(80f / 80f, SamsungSpec.fillFraction(95), 1e-6f);
        assertEquals(1f, SamsungSpec.fillFraction(96), 0f);
        assertEquals(1f, SamsungSpec.fillFraction(100), 0f);

        assertFalse(SamsungSpec.capFilled(95));
        assertTrue(SamsungSpec.capFilled(96));
        assertFalse(SamsungSpec.baseFilled(4));
        assertTrue(SamsungSpec.baseFilled(5));

        assertTrue(SamsungSpec.lowColour(15, false));
        assertFalse(SamsungSpec.lowColour(15, true));
        assertFalse(SamsungSpec.lowColour(16, false));
        assertTrue(SamsungSpec.warning(4, false));
        assertFalse(SamsungSpec.warning(4, true));
        assertFalse(SamsungSpec.warning(5, false));
    }

    @Test
    public void boltColoursFollowTheTint() {
        assertEquals(0f, SamsungSpec.darkness(0xFFFFFFFF), 1e-6f);
        assertEquals(1f, SamsungSpec.darkness(0xFF000000), 1e-6f);
        assertEquals(SamsungSpec.BOLT_LIGHT, SamsungSpec.blend(0f, SamsungSpec.BOLT_LIGHT, SamsungSpec.BOLT_DARK));
        assertEquals(SamsungSpec.BOLT_DARK, SamsungSpec.blend(1f, SamsungSpec.BOLT_LIGHT, SamsungSpec.BOLT_DARK));
    }
}
