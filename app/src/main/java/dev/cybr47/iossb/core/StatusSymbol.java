package dev.cybr47.iossb.core;

import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/**
 * iOS counterparts of One UI's system status icons, drawn by this project from measured
 * proportions (see {@link IosSpec}).
 *
 * <p>{@link #resources} is the exact allow-list: the SystemUI drawables an icon may stand in
 * for. Anything not listed keeps Samsung's icon. Mobile hotspot, sound, vibrate, mute, Do Not
 * Disturb, location, camera and microphone are deliberately absent and must stay so.
 */
public enum StatusSymbol {
    /** Drawn by the cluster itself, not swapped into a One UI slot. */
    AIRPLANE(15.5f, 13.7f, 1f),
    /** On without a connected device: dimmed, so it stays distinct from the connected icon. */
    BLUETOOTH_ON(7.4f, 12.3f, .5f, "sec_stat_sys_data_bluetooth"),
    BLUETOOTH_CONNECTED(7.4f, 12.3f, 1f, "sec_stat_sys_data_bluetooth_connected"),
    ALARM(11.2f, 12.3f, 1f, "stat_sys_alarm"),
    /** The "no internet" variants and Secure Wi-Fi carry extra meaning and stay native. */
    VPN(20f, 9.3333f, 1f, "stat_sys_vpn_ic", "stat_sys_branded_vpn"),
    HEADPHONES(11f, 10f, 1f, "stat_sys_headset", "stat_sys_headset_mic"),
    /** iOS has no landscape lock, so One UI's landscape icon stays native. */
    PORTRAIT_LOCK(13.3f, 12f, 1f, "stat_sys_rotate_portrait"),
    SCREEN_MIRRORING(14f, 11.2f, 1f, "stat_sys_cast"),
    /** The 3, 2, 1 countdown drawables stay native. */
    SCREEN_RECORDING(12.3f, 12.3f, 1f, "stat_sys_screen_record"),
    TTY(14f, 11.2f, 1f, "stat_sys_tty_mode");

    /** Size in points. */
    public final float width, height;
    final float opacity;
    private final String[] resources;
    private Path path;

    StatusSymbol(float width, float height, float opacity, String... resources) {
        this.width = width;
        this.height = height;
        this.opacity = opacity;
        this.resources = resources;
    }

    /** Names of the SystemUI drawables this symbol replaces. */
    public String[] resources() {
        return resources.clone();
    }

    /** Px per point: the size it has next to the cluster's icons, or less in a tight box. */
    float scale(int boxWidth, int boxHeight, float density) {
        return Math.min(IosSpec.DP_PER_POINT * density, Math.min(boxWidth / width, boxHeight / height));
    }

    /** The shape, built on first use and shared afterwards. Main thread only. */
    Path path() {
        if (path == null) {
            path = switch (this) {
                case AIRPLANE -> airplane();
                case BLUETOOTH_ON, BLUETOOTH_CONNECTED -> bluetooth();
                case ALARM -> alarm();
                case VPN -> vpn();
                case HEADPHONES -> headphones();
                case PORTRAIT_LOCK -> portraitLock();
                case SCREEN_MIRRORING -> screenMirroring();
                case SCREEN_RECORDING -> screenRecording();
                case TTY -> tty();
            };
        }
        return path;
    }

    /** Nose to the right. One half is described and mirrored on the fuselage's axis. */
    private static Path airplane() {
        Path path = wing(-1f);
        path.op(wing(1f), Path.Op.UNION);
        return path;
    }

    private static Path wing(float s) {
        // The halves overlap slightly at the axis, so no seam shows between them.
        float axis = 6.85f, overlap = axis - s * .05f;
        Path path = new Path();
        path.moveTo(15.5f, axis);
        path.cubicTo(15.5f, axis + s * .85f, 14.3f, axis + s * 1.46f, 12.9f, axis + s * 1.46f);
        path.lineTo(10.35f, axis + s * 1.46f);
        path.quadTo(9.85f, axis + s * 1.46f, 9.5f, axis + s * 1.83f);
        path.lineTo(5.15f, axis + s * 6.5f);
        path.quadTo(4.83f, axis + s * 6.85f, 4.4f, axis + s * 6.85f);
        path.lineTo(3.75f, axis + s * 6.85f);
        path.quadTo(3.25f, axis + s * 6.85f, 3.46f, axis + s * 6.4f);
        path.lineTo(5.75f, axis + s * 1.5f);
        path.lineTo(2.3f, axis + s * 1.13f);
        path.lineTo(1.2f, axis + s * 3.05f);
        path.quadTo(.98f, axis + s * 3.45f, .6f, axis + s * 3.45f);
        path.lineTo(.3f, axis + s * 3.45f);
        path.quadTo(0f, axis + s * 3.45f, 0f, axis + s * 3.15f);
        path.lineTo(0f, overlap);
        path.lineTo(15.4f, overlap);
        path.close();
        return path;
    }

    private static Path bluetooth() {
        float x = 3.55f, y = 6.15f;
        return Shapes.round(Shapes.line(false, x - 2.95f, y + 2.55f, x + 3.2f, y - 2.75f, x, y - 5.5f,
                x, y + 5.5f, x + 3.2f, y + 2.75f, x - 2.95f, y - 2.55f), 1.22f);
    }

    private static Path alarm() {
        float x = 5.6f, y = 6.65f;
        Path path = Shapes.circle(x, y, 5.6f);
        path.op(Shapes.round(Shapes.line(false, x, 3.5f, x, 7f, 3.2f, 7f), 1f), Path.Op.DIFFERENCE);
        Path clearance = Shapes.circle(x, y, 6.35f);
        for (int side = -1; side <= 1; side += 2) {
            Path bell = Shapes.circle(x + side * 3.75f, 1.85f, 1.8f);
            bell.op(clearance, Path.Op.DIFFERENCE);
            path.op(bell, Path.Op.UNION);
            path.op(Shapes.round(Shapes.line(false, x + side * 3.2f, 10.3f, x + side * 4.6f, 11.7f), 1.15f),
                    Path.Op.UNION);
        }
        return path;
    }

    /** "VPN" in a rounded outline. */
    private static Path vpn() {
        Path path = Shapes.stroke(Shapes.box(.45f, .45f, 19.55f, 8.8833f, 2.2f), .9f,
                Paint.Cap.BUTT, Paint.Join.MITER);
        float top = 2.05f, bottom = 7.28f;
        Path v = Shapes.line(true, 2.4f, top, 3.4f, top, 4.72f, 6.1f, 4.78f, 6.1f, 6.1f, top, 7.1f, top,
                5.28f, bottom, 4.22f, bottom);
        Path p = new Path();
        p.moveTo(8.73f, bottom);
        p.lineTo(8.73f, top + .45f);
        p.lineTo(10.4f, top + .45f);
        p.cubicTo(12.05f, top + .45f, 12.05f, 5.28f, 10.4f, 5.28f);
        p.lineTo(8.73f, 5.28f);
        path.op(v, Path.Op.UNION);
        path.op(Shapes.stroke(p, .92f, Paint.Cap.BUTT, Paint.Join.MITER), Path.Op.UNION);
        path.op(Shapes.line(true, 13f, top, 13.9f, top, 16.5f, 5.75f, 16.5f, top, 17.4f, top,
                17.4f, bottom, 16.5f, bottom, 13.9f, 3.58f, 13.9f, bottom, 13f, bottom), Path.Op.UNION);
        return path;
    }

    private static Path headphones() {
        Path band = new Path();
        band.moveTo(.45f, 7.9f);
        band.lineTo(.45f, 5.4f);
        band.cubicTo(.45f, 2.3f, 2.5f, .45f, 5.5f, .45f);
        band.cubicTo(8.5f, .45f, 10.55f, 2.3f, 10.55f, 5.4f);
        band.lineTo(10.55f, 7.9f);
        Path path = Shapes.stroke(band, .9f, Paint.Cap.BUTT, Paint.Join.ROUND);
        path.op(Shapes.box(1.65f, 6f, 3.65f, 10f, .6f), Path.Op.UNION);
        path.op(Shapes.box(7.35f, 6f, 9.35f, 10f, .6f), Path.Op.UNION);
        return path;
    }

    /** A padlock inside a circular arrow. */
    private static Path portraitLock() {
        float x = 5.95f, y = 6f, ring = 5.35f;
        Path arc = new Path();
        arc.addArc(new RectF(x - ring, y - ring, x + ring, y + ring), 37f, 318f);
        Path path = Shapes.round(arc, 1.2f);
        Path arrow = Shapes.line(true, x + 3.75f, y - .75f, x + 6.95f, y - .75f, x + 5.35f, y + 1.4f);
        path.op(Shapes.grow(arrow, .35f), Path.Op.UNION);
        Path shackle = new Path();
        shackle.moveTo(x - 1.22f, y);
        shackle.lineTo(x - 1.22f, y - 1.5f);
        shackle.cubicTo(x - 1.22f, y - 3.1f, x + 1.22f, y - 3.1f, x + 1.22f, y - 1.5f);
        shackle.lineTo(x + 1.22f, y);
        path.op(Shapes.stroke(shackle, .8f, Paint.Cap.BUTT, Paint.Join.ROUND), Path.Op.UNION);
        path.op(Shapes.box(x - 2.1f, y - .55f, x + 2.1f, y + 2.85f, .5f), Path.Op.UNION);
        return path;
    }

    /** A screen with a triangle in front of its lower edge. */
    private static Path screenMirroring() {
        Path path = Shapes.stroke(Shapes.box(.6f, .6f, 13.4f, 8.75f, 1.25f), 1.2f,
                Paint.Cap.BUTT, Paint.Join.MITER);
        Path triangle = Shapes.line(true, 7f, 7.05f, 10.75f, 10.95f, 3.25f, 10.95f);
        path.op(Shapes.grow(triangle, 1.15f), Path.Op.DIFFERENCE);
        path.op(Shapes.grow(triangle, .25f), Path.Op.UNION);
        return path;
    }

    private static Path screenRecording() {
        Path path = Shapes.stroke(Shapes.circle(6.15f, 6.15f, 5.55f), 1.2f, Paint.Cap.BUTT, Paint.Join.MITER);
        path.op(Shapes.circle(6.15f, 6.15f, 3.3f), Path.Op.UNION);
        return path;
    }

    /** A handset above two rows of keys. */
    private static Path tty() {
        Path path = new Path();
        path.moveTo(0f, 3.6f);
        path.cubicTo(0f, 1.2f, 3.1f, 0f, 7f, 0f);
        path.cubicTo(10.9f, 0f, 14f, 1.2f, 14f, 3.6f);
        path.cubicTo(14f, 4.5f, 13.55f, 4.8f, 12.75f, 4.7f);
        path.lineTo(10.5f, 4.45f);
        path.cubicTo(9.7f, 4.35f, 9.6f, 3.95f, 9.6f, 3.35f);
        path.cubicTo(9.6f, 2.75f, 8.6f, 2.5f, 7f, 2.5f);
        path.cubicTo(5.4f, 2.5f, 4.4f, 2.75f, 4.4f, 3.35f);
        path.cubicTo(4.4f, 3.95f, 4.3f, 4.35f, 3.5f, 4.45f);
        path.lineTo(1.25f, 4.7f);
        path.cubicTo(.45f, 4.8f, 0f, 4.5f, 0f, 3.6f);
        path.close();
        float key = 2.45f, step = 3.15f, left = 1.05f;
        for (int i = 0; i < 4; i++) {
            path.addPath(Shapes.box(left + i * step, 5.7f, left + i * step + key, 8.1f, .55f));
        }
        path.addPath(Shapes.box(left, 8.8f, left + key, 11.2f, .55f));
        path.addPath(Shapes.box(left + step, 8.8f, left + 2 * step + key, 11.2f, .55f));
        path.addPath(Shapes.box(left + 3 * step, 8.8f, left + 3 * step + key, 11.2f, .55f));
        return path;
    }
}
