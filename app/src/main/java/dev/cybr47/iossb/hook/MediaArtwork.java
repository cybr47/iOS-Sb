package dev.cybr47.iossb.hook;

import android.graphics.Bitmap;
import android.graphics.drawable.Icon;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.WeakHashMap;

/**
 * Keeps oversized album art from stalling the shade as it opens.
 *
 * <p>Verified in One UI 9 SystemUI: {@code SecMediaControlPanel$$ExternalSyntheticLambda21.run}
 * binds the music card's artwork on a background executor. It loads {@code MediaData.artwork}
 * and, when the art is no larger than the card's art width ({@code f$3}, the panel's {@code
 * mWidth}), crops it to a square and scales it to that size. The size check is the wrong way
 * round: art larger than the card (Apple Music sends 2000 x 2000, 16 MB) is used at full size.
 * HWUI drops the texture while the shade is hidden, so every pull-down uploads it again: a
 * device trace showed 13 to 19 ms of {@code Texture upload 2000x2000} on the RenderThread in the
 * first frame of each pull with a music session, against an 8.3 ms frame at 120 Hz.
 *
 * <p>For the duration of that call only, large bitmap art is swapped for a copy whose longer
 * side equals the art width, so Samsung's own crop-and-scale path handles it exactly as it does
 * small art. The original is put back afterwards, so other users of {@code MediaData} (lock
 * screen, cover screen) keep the full-size image. Scaled copies are cached per source bitmap.
 * Runs off the main thread, always calls through, and does not touch anything ShadeSwitch hooks.
 */
final class MediaArtwork {
    private static final String PANEL = SamsungSymbols.SYS + "media.SecMediaControlPanel";
    private static final String BINDER = PANEL + "$$ExternalSyntheticLambda21";
    private static final String DATA = SamsungSymbols.SYS + "media.controls.shared.model.MediaData";

    private final SystemUiRuntime runtime;
    /** Source bitmap to its scaled icon. Guarded by itself (Samsung's executor may use several threads). */
    private final WeakHashMap<Bitmap, Icon> scaled = new WeakHashMap<>();
    /** {@code Icon.getBitmap()}: hidden from the SDK, open to SystemUI (a platform app). */
    private Method bitmapOf;

    MediaArtwork(SystemUiRuntime runtime) {
        this.runtime = runtime;
    }

    void install() throws ReflectiveOperationException {
        Class<?> binder = runtime.symbols.type(BINDER);
        Class<?> data = runtime.symbols.type(DATA);
        Field media = SamsungSymbols.field(binder, "f$1");
        Field width = SamsungSymbols.field(binder, "f$3");
        Field artwork = SamsungSymbols.field(data, "artwork");
        bitmapOf = Icon.class.getDeclaredMethod("getBitmap");
        bitmapOf.setAccessible(true);
        if (media.getType() != data || width.getType() != int.class || artwork.getType() != Icon.class
                || !Runnable.class.isAssignableFrom(binder)) {
            throw new IllegalStateException("Unexpected music card artwork binder");
        }
        runtime.intercept(binder.getDeclaredMethod("run"), chain -> {
            Object item = media.get(chain.getThisObject());
            Icon original = item == null ? null : (Icon) artwork.get(item);
            Icon replacement = original == null ? null : smaller(original, width.getInt(chain.getThisObject()));
            if (replacement == null) return chain.proceed();
            artwork.set(item, replacement);
            try {
                return chain.proceed();
            } finally {
                artwork.set(item, original);
            }
        });
    }

    /** A copy of bitmap art whose longer side is {@code size}, or null when none is needed. */
    private Icon smaller(Icon icon, int size) throws ReflectiveOperationException {
        int type = icon.getType();
        if (size <= 0 || (type != Icon.TYPE_BITMAP && type != Icon.TYPE_ADAPTIVE_BITMAP)) return null;
        Bitmap source = (Bitmap) bitmapOf.invoke(icon);
        if (source == null || source.isRecycled()) return null;
        int width = source.getWidth(), height = source.getHeight();
        if (width <= size && height <= size) return null;
        synchronized (scaled) {
            Icon cached = scaled.get(source);
            if (cached != null) return cached;
        }
        int[] target = fit(width, height, size);
        Bitmap copy = Bitmap.createScaledBitmap(source, target[0], target[1], true);
        Icon result = type == Icon.TYPE_ADAPTIVE_BITMAP ? Icon.createWithAdaptiveBitmap(copy)
                : Icon.createWithBitmap(copy);
        synchronized (scaled) {
            scaled.put(source, result);
        }
        return result;
    }

    /** Width and height scaled so the longer side is {@code size}, keeping the aspect ratio. */
    static int[] fit(int width, int height, int size) {
        if (width >= height) return new int[] {size, Math.max(1, Math.round((float) height * size / width))};
        return new int[] {Math.max(1, Math.round((float) width * size / height)), size};
    }
}
