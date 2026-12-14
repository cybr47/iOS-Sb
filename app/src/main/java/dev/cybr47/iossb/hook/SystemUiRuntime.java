package dev.cybr47.iossb.hook;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.UserManager;
import android.view.ViewGroup;

import dev.cybr47.iossb.core.BarSettings;
import dev.cybr47.iossb.core.BarState;
import dev.cybr47.iossb.core.IosCluster;

import io.github.libxposed.api.XposedInterface;

import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;

/**
 * Installs the hooks and owns shared state. Hooks are limited to:
 * <ul>
 * <li>{@code PhoneStatusBarViewController.onViewAttached}: bind the home bar;</li>
 * <li>{@code ShadeHeaderController.onViewAttached}: bind the Quick Settings header;</li>
 * <li>{@code TintedIconManager.setTint}: follow the header's icon colour;</li>
 * <li>{@code BatteryControllerImpl.onReceive / updatePowerSave}: battery state;</li>
 * <li>constructors of {@code JavaAdapter} and {@code WifiRepositoryImpl}: Wi-Fi level;</li>
 * <li>{@code HomeStatusBarViewModelImpl$shouldHomeStatusBarBeVisible$1.invoke}: keep the bar
 * visible during One UI's charging animation, see {@link #installChargingAnimation()};</li>
 * <li>the drawing of Samsung's own battery while the iOS bar is off, see {@link StockBattery};</li>
 * <li>notification corner hooks, see {@link NotificationCorners};</li>
 * <li>music card wave callbacks and shade motion events, see {@link MusicWaves};</li>
 * <li>the music card's artwork binder, see {@link MediaArtwork}.</li>
 * </ul>
 */
final class SystemUiRuntime {
    private static final String MAIN = SamsungSymbols.PHONE + "PhoneStatusBarViewController";
    private static final String CORE = SamsungSymbols.SYS + "util.ViewController";
    private static final String WIFI_BINDER = SamsungSymbols.SYS + "util.kotlin.JavaAdapter";
    private static final String HOME_VISIBLE = SamsungSymbols.SYS
            + "statusbar.pipeline.shared.ui.viewmodel.HomeStatusBarViewModelImpl$shouldHomeStatusBarBeVisible$1";

    final SamsungSymbols symbols;
    private final StatusBarModule module;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final IdentityHashMap<ViewGroup, Binding> bindings = new IdentityHashMap<>();
    private final Set<String> warnings = new HashSet<>();

    private DeviceSignals signals;
    private StockBattery stockBattery;
    private NotificationCorners corners;
    private MusicWaves waves;
    private Context context;
    private SharedPreferences preferences;
    private BarSettings settings = BarSettings.DEFAULT;
    private BarState current;
    private Typeface typeface = IosCluster.SYSTEM_FONT;
    private Method collectFlow, cancelJob, networkFlow;
    private Field wifiLevel, wifiWarning;
    private Object javaAdapter, wifiRepository, wifiJob;
    private int preferenceAttempts;
    private boolean wifiStarting, unlockReceiverRegistered;

    SystemUiRuntime(StatusBarModule module, ClassLoader loader) {
        this.module = module;
        symbols = new SamsungSymbols(loader);
    }

    void install() {
        resolve("home status bar", () -> {
            Class<?> viewType = symbols.type(SamsungSymbols.PHONE + "PhoneStatusBarView");
            Field view = symbols.field(CORE, "mView");
            Field dispatcher = symbols.field(MAIN, "darkIconDispatcher");
            after(symbols.method(MAIN, "onViewAttached"), (receiver, args) -> {
                if (!(view.get(receiver) instanceof ViewGroup group) || !viewType.isInstance(group)) return;
                Object darkDispatcher = dispatcher.get(receiver);
                if (!tryHome(group, darkDispatcher)) main.post(() -> tryHome(group, darkDispatcher));
            });
        });

        resolve("Quick Settings header", () -> {
            Field header = symbols.field(SamsungSymbols.HEADER, "header");
            after(symbols.method(SamsungSymbols.HEADER, "onViewAttached"), (receiver, args) -> {
                if (!(header.get(receiver) instanceof ViewGroup group) || bindings.containsKey(group)) return;
                start(group);
                resolve("Quick Settings header views", () -> bind(new PanelBinding(this, group, receiver)));
            });
            after(symbols.method(SamsungSymbols.TINTED, "setTint", int.class, int.class), (receiver, args) -> {
                for (Binding binding : bindings.values()) {
                    if (binding instanceof PanelBinding panel && panel.hasManager(receiver)) panel.refreshTint();
                }
            });
        });

        resolve("battery state", () -> {
            Field level = symbols.field(SamsungSymbols.BATTERY, "mLevel");
            Field charging = symbols.field(SamsungSymbols.BATTERY, "mCharging");
            Field plugged = symbols.field(SamsungSymbols.BATTERY, "mPluggedIn");
            Field saver = symbols.field(SamsungSymbols.BATTERY, "mPowerSave");
            Field ready = symbols.field(SamsungSymbols.BATTERY, "mHasReceivedBattery");
            After callback = (receiver, args) -> {
                if (!ready.getBoolean(receiver)) return;
                int percent = level.getInt(receiver);
                boolean isCharging = charging.getBoolean(receiver) && plugged.getBoolean(receiver);
                boolean saving = saver.getBoolean(receiver);
                onMain(() -> {
                    if (signals != null && replacesBattery()) signals.nativeBattery(percent, isCharging, saving);
                });
            };
            after(symbols.method(SamsungSymbols.BATTERY, "onReceive", Context.class, Intent.class), callback);
            after(symbols.method(SamsungSymbols.BATTERY, "updatePowerSave"), callback);
        });

        resolve("Wi-Fi state", this::installWifi);
        resolve("charging animation", this::installChargingAnimation);
        resolve("Samsung battery shape", () -> {
            StockBattery hooks = new StockBattery(this);
            hooks.install();
            stockBattery = hooks;
        });
        resolve("notification corners", () -> {
            NotificationCorners hooks = new NotificationCorners(this);
            hooks.install();
            corners = hooks;
        });
        resolve("music card waves", () -> {
            MusicWaves hooks = new MusicWaves(this);
            hooks.install();
            waves = hooks;
        });
        resolve("music card artwork", () -> new MediaArtwork(this).install());
    }

    /**
     * When a charger is plugged in, One UI plays its charging animation on its own battery icon
     * and hides the whole home status bar meanwhile ({@code shouldHideStatusBarForChargingVI}).
     * With the iOS battery in place that animation has nothing to draw on, so all that was left
     * was the bar disappearing for a second or two. The visibility combiner gets the flag as its
     * fifth argument ({@code isHomeStatusBarAllowed, secureCamera, systemEvent, animationState,
     * hideForChargingVI}); while the module draws the battery (the iOS bar or One UI 6's battery)
     * it is passed as false. This runs only when
     * one of those inputs changes, not per frame.
     */
    private void installChargingAnimation() throws ReflectiveOperationException {
        Method combine = symbols.method(HOME_VISIBLE, "invoke", Object.class, Object.class, Object.class,
                Object.class, Object.class, Object.class);
        intercept(combine, chain -> {
            if (!replacesBattery() || !Boolean.TRUE.equals(chain.getArg(4))) return chain.proceed();
            return chain.proceed(new Object[] {chain.getArg(0), chain.getArg(1), chain.getArg(2),
                    chain.getArg(3), Boolean.FALSE, chain.getArg(5)});
        });
    }

    private boolean tryHome(ViewGroup group, Object dispatcher) {
        if (bindings.containsKey(group)) return true;
        if (!group.isAttachedToWindow() || SamsungSymbols.find(group, "system_icons") == null
                || SamsungSymbols.find(group, "statusIcons") == null) return false;
        start(group);
        resolve("home status bar views", () -> bind(new HomeBinding(this, group, dispatcher)));
        return true;
    }

    private void installWifi() throws ReflectiveOperationException {
        collectFlow = symbols.method(WIFI_BINDER, "alwaysCollectFlow",
                symbols.type("kotlinx.coroutines.flow.Flow"), Consumer.class);
        cancelJob = symbols.method("kotlinx.coroutines.Job", "cancel", CancellationException.class);
        networkFlow = symbols.method(SamsungSymbols.WIFI, "getWifiNetwork");
        wifiLevel = symbols.field(SamsungSymbols.WIFI_ACTIVE, "level");
        wifiWarning = symbols.field(SamsungSymbols.WIFI_ACTIVE, "showExclamation");
        for (var constructor : symbols.type(WIFI_BINDER).getDeclaredConstructors()) {
            if (!constructor.isSynthetic()) after(constructor, (receiver, args) -> onMain(() -> {
                javaAdapter = receiver;
                updateWifiSubscription();
            }));
        }
        for (var constructor : symbols.type(SamsungSymbols.WIFI).getDeclaredConstructors()) {
            if (!constructor.isSynthetic()) after(constructor, (receiver, args) -> onMain(() -> {
                if (wifiRepository != null && wifiRepository != receiver) return;
                wifiRepository = receiver;
                updateWifiSubscription();
            }));
        }
    }

    private void updateWifiSubscription() {
        boolean requested = enabled() && !bindings.isEmpty();
        if (requested && !wifiStarting && wifiJob == null && wifiRepository != null && javaAdapter != null) {
            wifiStarting = true;
            try {
                resolve("Wi-Fi model subscription", () -> {
                    Consumer<Object> incoming = model -> onMain(() -> readWifi(model));
                    wifiJob = collectFlow.invoke(javaAdapter, networkFlow.invoke(wifiRepository), incoming);
                });
            } finally {
                wifiStarting = false;
            }
        } else if (!requested && wifiJob != null) {
            Object job = wifiJob;
            wifiJob = null;
            resolve("Wi-Fi subscription cleanup", () -> cancelJob.invoke(job, new Object[] {null}));
        }
    }

    private void readWifi(Object model) {
        if (signals == null || !enabled()) return;
        resolve("Wi-Fi model values", () -> {
            if (!wifiLevel.getDeclaringClass().isInstance(model)) signals.nativeWifi(-1, false);
            else signals.nativeWifi(wifiLevel.getInt(model), wifiWarning.getBoolean(model));
        });
    }

    /**
     * Connects to the settings as soon as either bar exists. This comes before the bar is bound,
     * so the notification and music card options work even if the status bar part cannot run.
     */
    private void start(ViewGroup view) {
        if (context != null) return;
        context = view.getContext().getApplicationContext();
        if (context == null) context = view.getContext();
        connectPreferences();
    }

    private void bind(Binding binding) throws ReflectiveOperationException {
        try {
            binding.attach();
            bindings.put(binding.root, binding);
            if (signals == null) {
                signals = new DeviceSignals(context, main, this::refresh,
                        error -> problem("Android radio or battery callback unavailable", error));
            }
            refresh();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            bindings.remove(binding.root);
            binding.close();
            throw error;
        }
    }

    void detach(Binding binding) {
        if (bindings.get(binding.root) != binding) return;
        bindings.remove(binding.root);
        resolve("view cleanup", binding::close);
        refresh();
    }

    private void refresh() {
        if (signals == null) return;
        if (replacesBattery() && !bindings.isEmpty()) signals.start();
        else signals.stop();
        updateWifiSubscription();
        current = signals.snapshot();
        for (Binding binding : new ArrayList<>(bindings.values())) binding.update();
    }

    private void connectPreferences() {
        if (preferences != null) return;
        SharedPreferences candidate = null;
        try {
            candidate = module.getRemotePreferences(BarSettings.GROUP);
            BarSettings restored = BarSettings.read(candidate);
            candidate.registerOnSharedPreferenceChangeListener(preferenceChanges);
            preferences = candidate;
            applySettings(restored, true);
        } catch (RuntimeException | LinkageError error) {
            if (candidate != null) candidate.unregisterOnSharedPreferenceChangeListener(preferenceChanges);
            preferences = null;
            UserManager user = context.getSystemService(UserManager.class);
            if (user != null && !user.isUserUnlocked()) {
                if (!unlockReceiverRegistered) {
                    context.registerReceiver(unlock, new IntentFilter(Intent.ACTION_USER_UNLOCKED),
                            Context.RECEIVER_NOT_EXPORTED);
                    unlockReceiverRegistered = true;
                }
            } else if (preferenceAttempts++ < 3) {
                main.postDelayed(this::connectPreferences, 1500L * preferenceAttempts);
            } else {
                problem("Remote Preferences unavailable. Samsung's icons remain active", error);
            }
        }
    }

    private final SharedPreferences.OnSharedPreferenceChangeListener preferenceChanges =
            (shared, key) -> onMain(() -> {
                if (shared != preferences || (key != null && !BarSettings.KEY.equals(key))) return;
                try {
                    applySettings(BarSettings.read(shared), false);
                } catch (RuntimeException error) {
                    problem("Unable to refresh Remote Preferences", error);
                }
            });

    /** {@code connected}: Remote Preferences were just connected, so every corner changes from stock. */
    private void applySettings(BarSettings next, boolean connected) {
        BarSettings before = connected ? null : settings;
        settings = next;
        // Each part on its own: a problem in the status bar must not reach the notification and
        // music card options, which have their own settings and ignore the status bar switch.
        resolve("status bar settings", this::refresh);
        // Posted: the settings can arrive while Compose is building the bar.
        if (stockBattery != null) main.post(stockBattery::settingsChanged);
        resolve("notification corner settings", () -> {
            if (corners != null) corners.settingsChanged(before, next);
        });
        resolve("music wave settings", () -> {
            if (waves != null) waves.settingsChanged(next);
        });
    }

    private final BroadcastReceiver unlock = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            context.unregisterReceiver(this);
            unlockReceiverRegistered = false;
            connectPreferences();
        }
    };

    BarSettings settings() { return settings; }
    BarState state() { return current; }
    Typeface typeface() { return typeface; }

    void setTypeface(Typeface value) {
        if (value != null) typeface = value;
    }

    /** Remote Preferences are connected, so settings() reflects the user's choices. */
    boolean configured() {
        return preferences != null;
    }

    boolean enabled() {
        return preferences != null && settings.enabled();
    }

    /** With the iOS bar off: One UI 6's standing battery replaces Samsung's. */
    boolean samsungBattery() {
        return preferences != null && !settings.enabled() && settings.samsungBattery();
    }

    /** The module draws the battery itself, so it needs the battery state. */
    boolean replacesBattery() {
        return enabled() || samsungBattery();
    }

    void problem(String message, Throwable cause) {
        String key = message + " " + cause.getClass().getName();
        synchronized (warnings) {
            if (!warnings.add(key)) return;
        }
        module.diagnostic(message, cause);
    }

    private void onMain(Runnable operation) {
        if (Looper.myLooper() == main.getLooper()) operation.run();
        else main.post(operation);
    }

    private void resolve(String area, ReflectiveAction operation) {
        try {
            operation.run();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            problem("Unable to initialize or update " + area, error);
        }
    }

    /**
     * Makes ART stop running compiled code for every method of {@code className} named
     * {@code name}. Needed where Samsung's small final methods were inlined into these callers
     * during compilation, which otherwise bypasses hooks on the inlined method.
     */
    void deoptimize(String className, String name) throws ClassNotFoundException {
        for (var method : symbols.type(className).getDeclaredMethods()) {
            if (method.getName().equals(name)) module.deoptimize(method);
        }
    }

    /** Replaces or wraps a method. Errors restore the original call (PROTECTIVE mode). */
    void intercept(Executable method, XposedInterface.Hooker hooker) {
        module.hook(method).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(hooker);
    }

    private void after(Executable method, After callback) {
        module.hook(method).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain -> {
            Object result = chain.proceed();
            try {
                callback.run(chain.getThisObject(), chain.getArgs());
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                problem("Native callback " + method.getDeclaringClass().getSimpleName() + "."
                        + method.getName() + " failed", error);
            }
            return result;
        });
    }

    @FunctionalInterface
    private interface ReflectiveAction {
        void run() throws ReflectiveOperationException;
    }

    @FunctionalInterface
    private interface After {
        void run(Object receiver, List<Object> args) throws ReflectiveOperationException;
    }
}
