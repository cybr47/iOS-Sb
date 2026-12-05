package dev.cybr47.iossb.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import dev.cybr47.iossb.core.BarSettings;

import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class SettingsConnection implements XposedServiceHelper.OnServiceListener {
    private static final String TAG = "ClassicStatusBar";
    private static final String PENDING = "pending";
    private static final String TARGET = "com.android.systemui";
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final SharedPreferences local;
    private final Set<Runnable> listeners = new LinkedHashSet<>();
    private BarSettings settings;
    private String status = "Waiting for LSPosed. Enable the module for System UI in LSPosed Manager.";
    private int editGeneration, retry;
    private XposedService service;
    private SharedPreferences remote;

    SettingsConnection(Context context) {
        local = context.createDeviceProtectedStorageContext()
                .getSharedPreferences(BarSettings.GROUP, Context.MODE_PRIVATE);
        settings = BarSettings.read(local);
        XposedServiceHelper.registerListener(this);
    }

    BarSettings settings() { return settings; }
    String status() { return status; }

    void addListener(Runnable listener) { listeners.add(listener); }
    void removeListener(Runnable listener) { listeners.remove(listener); }

    void save(BarSettings next) {
        if (next.equals(settings)) return;
        settings = next;
        editGeneration++;
        local.edit().putString(BarSettings.KEY, next.encode()).putBoolean(PENDING, true).apply();
        main.removeCallbacks(send);
        main.postDelayed(send, 120);
        notifyListeners();
    }

    private final Runnable send = () -> {
        int generation = editGeneration;
        io.execute(() -> reconcile(generation));
    };

    @Override
    public void onServiceBind(XposedService connected) {
        main.post(() -> {
            int generation = editGeneration;
            io.execute(() -> {
                service = connected;
                remote = null;
                retry = 0;
                reconcile(generation);
            });
        });
    }

    @Override
    public void onServiceDied(XposedService disconnected) {
        main.post(() -> io.execute(() -> {
            if (service != disconnected) return;
            service = null;
            remote = null;
            updateStatus("LSPosed disconnected. Settings are kept on this device.");
        }));
    }

    private void reconcile(int generation) {
        if (service == null) return;
        try {
            int api = service.getApiVersion();
            String framework = service.getFrameworkName() + " " + service.getFrameworkVersion()
                    + " (" + service.getFrameworkVersionCode() + ")";
            if (api < XposedService.API_102) {
                updateStatus(framework + " advertises API " + api + ". This module requires API 102.");
                return;
            }
            if ((service.getFrameworkProperties() & XposedService.PROP_CAP_REMOTE) == 0) {
                updateStatus(framework + " does not provide Remote Preferences.");
                return;
            }
            if (remote == null) remote = service.getRemotePreferences(BarSettings.GROUP);
            String pendingValue = local.getString(BarSettings.KEY, "");
            if (local.getBoolean(PENDING, false)) {
                if (!remote.edit().putString(BarSettings.KEY, pendingValue).commit()) {
                    throw new IllegalStateException("Remote commit failed");
                }
                main.post(() -> {
                    if (generation == editGeneration
                            && Objects.equals(pendingValue, local.getString(BarSettings.KEY, ""))) {
                        local.edit().putBoolean(PENDING, false).apply();
                    }
                });
            } else if (remote.contains(BarSettings.KEY)) {
                String value = remote.getString(BarSettings.KEY, "");
                BarSettings restored = BarSettings.decode(value);
                main.post(() -> {
                    if (generation != editGeneration || local.getBoolean(PENDING, false)) return;
                    settings = restored;
                    local.edit().putString(BarSettings.KEY, value).apply();
                    notifyListeners();
                });
            }
            retry = 0;
            boolean scoped = service.getScope().contains(TARGET);
            updateStatus(scoped ? framework + " · API " + api + " · System UI scoped"
                    : framework + " · API " + api + ". Enable System UI in LSPosed Manager.");
        } catch (RuntimeException error) {
            Log.w(TAG, "Settings remain queued for LSPosed", error);
            remote = null;
            updateStatus("Settings are saved on this device. Waiting for LSPosed to sync.");
            if (retry++ < 3) main.postDelayed(send, 1000L * retry);
        }
    }

    private void updateStatus(String next) {
        main.post(() -> {
            if (next.equals(status)) return;
            status = next;
            notifyListeners();
        });
    }

    private void notifyListeners() {
        for (Runnable listener : listeners) listener.run();
    }
}
