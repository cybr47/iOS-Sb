package dev.cybr47.iossb.hook;

import android.os.Build;
import android.util.Log;

import io.github.libxposed.api.XposedModule;

public final class StatusBarModule extends XposedModule {
    static final String TARGET = "com.android.systemui";
    private static final String TAG = "ClassicStatusBar";
    private String process;
    private boolean initialized;

    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        process = param.getProcessName();
    }

    @Override
    public void onPackageReady(PackageReadyParam param) {
        if (initialized || !TARGET.equals(process) || !TARGET.equals(param.getPackageName())) return;
        initialized = true;
        // Only the verified device and release; anywhere else SystemUI stays untouched.
        if (Build.VERSION.SDK_INT != 37 || !"SM-S931B".equals(Build.MODEL)
                || !"samsung".equalsIgnoreCase(Build.MANUFACTURER)) {
            return;
        }
        if (getApiVersion() < API_102 || (getFrameworkProperties() & PROP_CAP_REMOTE) == 0) {
            log(Log.WARN, TAG, "Classic Status Bar requires modern API 102 with Remote Preferences");
            return;
        }
        new SystemUiRuntime(this, param.getClassLoader()).install();
    }

    @Override
    public boolean onHotReloading(HotReloadingParam param) {
        return false;
    }

    /** Reports a failure once (see {@link SystemUiRuntime#problem}); nothing is logged otherwise. */
    void diagnostic(String message, Throwable cause) {
        log(Log.WARN, TAG, message, cause);
    }
}
