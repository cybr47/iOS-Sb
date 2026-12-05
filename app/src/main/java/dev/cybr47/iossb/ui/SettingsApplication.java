package dev.cybr47.iossb.ui;

import android.app.Application;

public final class SettingsApplication extends Application {
    private SettingsConnection settings;

    @Override
    public void onCreate() {
        super.onCreate();
        settings = new SettingsConnection(this);
    }

    SettingsConnection settings() {
        return settings;
    }
}
