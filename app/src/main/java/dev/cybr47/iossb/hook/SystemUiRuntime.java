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
import android.view.View;
import android.view.ViewGroup;

import dev.cybr47.iossb.core.BarSettings;
import dev.cybr47.iossb.core.BarState;
import dev.cybr47.iossb.core.ClassicRow;

import io.github.libxposed.api.XposedInterface;

import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;

final class SystemUiRuntime {
    private static final String MAIN = SamsungSymbols.PHONE + "PhoneStatusBarViewController";
    private static final String CORE = SamsungSymbols.SYS + "util.ViewController";
    private static final String WIFI_BINDER = SamsungSymbols.SYS + "util.kotlin.JavaAdapter";

    final SamsungSymbols symbols;
    private final StatusBarModule module;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final IdentityHashMap<ViewGroup, RowBinding> bindings = new IdentityHashMap<>();
    private final IdentityHashMap<ViewGroup, MainBinding> notifications = new IdentityHashMap<>();
    private final IdentityHashMap<ViewGroup, RowBinding> nativeIcons = new IdentityHashMap<>();
    private final WeakHashMap<ViewGroup, Object> pendingMain = new WeakHashMap<>();
    private final Set<String> warnings = new HashSet<>();

    private DeviceSignals signals;
    private Context context;
    private SharedPreferences preferences;
    private BarSettings settings = BarSettings.DEFAULT;
    private Typeface typeface = ClassicRow.SYSTEM_FONT;
    private BarState current;
    private Object stateController;
    private Method getState, isDozing, collectFlow, cancelJob, networkFlow;
    private Field wifiLevel, wifiWarning;
    private Object javaAdapter, wifiRepository, wifiJob;
    private int preferenceAttempts;
    private boolean wifiStarting;

    SystemUiRuntime(StatusBarModule module, ClassLoader loader) {
        this.module = module;
        symbols = new SamsungSymbols(loader);
    }

    void install() {
        resolve("main status bar", () -> {
            Class<?> viewType = symbols.type(SamsungSymbols.PHONE + "PhoneStatusBarView");
            Class<?> stripType = symbols.type(SamsungSymbols.NOTIFICATIONS);
            Field view = symbols.field(CORE, "mView");
            Field dispatcher = symbols.field(MAIN, "darkIconDispatcher");
            Method attach = symbols.method(MAIN, "onViewAttached");
            Method iconTranslations = symbols.method(SamsungSymbols.NOTIFICATIONS, "calculateIconXTranslations");
            String binder = SamsungSymbols.SYS
                    + "statusbar.notification.icon.ui.viewbinder.NotificationIconContainerStatusBarViewBinder";
            Method bindStrip = symbols.method(binder, "bindWhileAttached", stripType, int.class);
            after(iconTranslations, (receiver, args) -> {
                MainBinding binding = notifications.get(receiver);
                if (binding == null) return;
                try {
                    binding.notifications.constrain();
                } catch (ReflectiveOperationException | RuntimeException error) {
                    binding.fail(error);
                }
            });
            after(bindStrip, (receiver, args) -> {
                if (!(args.get(0) instanceof View root)) return;
                while (!viewType.isInstance(root)) {
                    if (!(root.getParent() instanceof View parent)) return;
                    root = parent;
                }
                if (!(root instanceof ViewGroup group)) return;
                Object controller = pendingMain.get(group);
                if (controller != null) {
                    ViewGroup parent = group;
                    main.post(() -> tryMain(parent, controller, dispatcher));
                }
            });
            after(attach, (receiver, args) -> {
                if (!(view.get(receiver) instanceof ViewGroup group) || !viewType.isInstance(group)) return;
                tryMain(group, receiver, dispatcher);
                if (!bindings.containsKey(group)) {
                    main.post(() -> tryMain(group, receiver, dispatcher));
                }
            });
        });

        resolve("shared panel status bar", () -> {
            Field view = symbols.field(SamsungSymbols.HEADER, "header");
            after(symbols.method(SamsungSymbols.HEADER, "onViewAttached"), (receiver, args) -> {
                if (!(view.get(receiver) instanceof ViewGroup group) || bindings.containsKey(group)) return;
                bind(new PanelBinding(this, group, receiver));
            });
            after(symbols.method(SamsungSymbols.TINTED, "setTint", int.class, int.class), (receiver, args) -> {
                for (RowBinding binding : bindings.values()) {
                    if (binding instanceof PanelBinding panel && panel.hasManager(receiver)) panel.refreshTint();
                }
            });
        });

        resolve("native system status icon state", () -> {
            Method layout = symbols.method(SamsungSymbols.STATUS_ICONS, "onLayout",
                    boolean.class, int.class, int.class, int.class, int.class);
            Method set = symbols.method(SamsungSymbols.ICON_VIEW, "set",
                    symbols.type("com.android.internal.statusbar.StatusBarIcon"));
            after(layout, (receiver, args) -> refreshIcons(nativeIcons.get(receiver)));
            after(set, (receiver, args) -> {
                if (receiver instanceof View view) refreshIcons(nativeIcons.get(view.getParent()));
            });
        });

        resolve("keyguard visibility", () -> {
            getState = symbols.method(SamsungSymbols.STATE, "getState");
            isDozing = symbols.method(SamsungSymbols.STATE, "isDozing");
            for (var constructor : symbols.type(SamsungSymbols.STATE).getDeclaredConstructors()) {
                after(constructor, (receiver, args) -> stateController = receiver);
            }
            after(symbols.method(SamsungSymbols.STATE, "setState", int.class, boolean.class),
                    (receiver, args) -> {
                        stateController = receiver;
                        updateRows();
                    });
        });

        resolve("native battery state", () -> {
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
                    if (signals != null && enabled()) signals.nativeBattery(percent, isCharging, saving);
                });
            };
            after(symbols.method(SamsungSymbols.BATTERY, "onReceive", Context.class, Intent.class), callback);
            after(symbols.method(SamsungSymbols.BATTERY, "updatePowerSave"), callback);
        });

        resolve("native clock updates", () -> after(symbols.method(SamsungSymbols.CLOCK, "notifyTimeChanged",
                symbols.type(SamsungSymbols.SYS + "statusbar.policy.QSClockBellSound")), (receiver, args) -> {
            if (signals != null && enabled()) onMain(signals::publish);
        }));

        resolve("native Wi-Fi state", this::installWifi);
        module.diagnostic("Loaded module for " + StatusBarModule.TARGET + " with API "
                + module.getApiVersion() + " on " + module.getFrameworkName() + " "
                + module.getFrameworkVersion() + " (" + module.getFrameworkVersionCode() + ")", null);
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

    private void tryMain(ViewGroup group, Object controller, Field dispatcher) {
        if (bindings.containsKey(group) || !group.isAttachedToWindow()) return;
        View area = SamsungSymbols.find(group, "notification_icon_area");
        if (area == null || SamsungSymbols.find(area, "notificationIcons") == null) {
            pendingMain.put(group, controller);
            group.removeOnAttachStateChangeListener(pendingDetach);
            group.addOnAttachStateChangeListener(pendingDetach);
            return;
        }
        pendingMain.remove(group);
        group.removeOnAttachStateChangeListener(pendingDetach);
        resolve("main bar views", () -> bind(new MainBinding(this, group, dispatcher.get(controller))));
    }

    private final View.OnAttachStateChangeListener pendingDetach = new View.OnAttachStateChangeListener() {
        @Override public void onViewAttachedToWindow(View view) {}
        @Override public void onViewDetachedFromWindow(View view) {
            pendingMain.remove(view);
            view.removeOnAttachStateChangeListener(this);
        }
    };

    private void bind(RowBinding binding) throws ReflectiveOperationException {
        try {
            binding.attach();
            bindings.put(binding.root, binding);
            nativeIcons.put(binding.icons.source(), binding);
            if (binding instanceof MainBinding home) notifications.put(home.notifications.source(), home);
            if (context == null) {
                context = binding.root.getContext().getApplicationContext();
                if (context == null) context = binding.root.getContext();
                signals = new DeviceSignals(context, main, this::updateRows,
                        error -> problem("Android radio or battery callback unavailable", error));
                connectPreferences();
            }
            updateRows();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            if (bindings.containsKey(binding.root)) detach(binding.root);
            else binding.close();
            throw error;
        }
    }

    void detach(ViewGroup root) {
        RowBinding binding = bindings.remove(root);
        if (binding == null) return;
        nativeIcons.remove(binding.icons.source());
        if (binding instanceof MainBinding home) notifications.remove(home.notifications.source());
        resolve("view cleanup", binding::close);
        updateRows();
    }

    private void connectPreferences() {
        if (preferences != null) return;
        SharedPreferences candidate = null;
        try {
            candidate = module.getRemotePreferences(BarSettings.GROUP);
            BarSettings restored = BarSettings.read(candidate);
            candidate.registerOnSharedPreferenceChangeListener(preferenceChanges);
            preferences = candidate;
            settings = restored;
            updateRows();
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
                problem("Remote Preferences unavailable. Samsung's bar remains active", error);
            }
        }
    }

    private final SharedPreferences.OnSharedPreferenceChangeListener preferenceChanges =
            (shared, key) -> onMain(() -> {
                if (shared != preferences || (key != null && !BarSettings.KEY.equals(key))) return;
                try {
                    settings = BarSettings.read(shared);
                    updateRows();
                } catch (RuntimeException error) {
                    problem("Unable to refresh Remote Preferences", error);
                }
            });

    private boolean unlockReceiverRegistered;
    private final BroadcastReceiver unlock = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            context.unregisterReceiver(this);
            unlockReceiverRegistered = false;
            connectPreferences();
        }
    };

    BarSettings settings() { return settings; }

    Typeface typeface() { return typeface; }

    void setTypeface(Typeface value) {
        if (value != null) typeface = value;
    }
    BarState state() { return current; }

    boolean enabled() {
        return preferences != null && settings.enabled();
    }

    boolean onUnlockedShade() throws ReflectiveOperationException {
        return stateController != null && (int) getState.invoke(stateController) == 0
                && !Boolean.TRUE.equals(isDozing.invoke(stateController));
    }

    private void updateRows() {
        if (signals == null) return;
        if (enabled() && !bindings.isEmpty()) signals.start();
        else signals.stop();
        updateWifiSubscription();
        current = signals.snapshot();
        for (RowBinding binding : bindings.values()) {
            refreshIcons(binding);
            binding.render();
        }
    }

    private void refreshIcons(RowBinding binding) {
        if (binding == null) return;
        try {
            binding.iconsChanged();
        } catch (ReflectiveOperationException | RuntimeException error) {
            binding.fail(error);
        }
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
