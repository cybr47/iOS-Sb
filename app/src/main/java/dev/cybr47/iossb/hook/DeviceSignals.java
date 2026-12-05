package dev.cybr47.iossb.hook;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.SupplicantState;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.PowerManager;
import android.provider.Settings;
import android.telephony.ServiceState;
import android.telephony.SignalStrength;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyDisplayInfo;
import android.telephony.TelephonyManager;
import android.text.format.DateFormat;

import dev.cybr47.iossb.core.BarState;

import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

final class DeviceSignals {
    private static final int NO_SUB = SubscriptionManager.INVALID_SUBSCRIPTION_ID;
    private final Context context;
    private final Handler main;
    private final Executor executor;
    private final Runnable onChanged;
    private final Consumer<Throwable> unavailable;
    private final ConnectivityManager connectivity;
    private final WifiManager wifiManager;
    private final TelephonyManager telephony;
    private final SubscriptionManager subscriptions;
    private final PowerManager power;
    private final Map<Network, NetworkCapabilities> wifiNetworks = new LinkedHashMap<>();

    private TelephonyManager line;
    private MobileCallback mobileCallback;
    private int selected = NO_SUB, activeData = NO_SUB;
    private BarState.MobileService service = BarState.MobileService.UNKNOWN;
    private TelephonyDisplayInfo display;
    private int cellLevel, dataRat, wifiLevel = -1, nativeWifi = -1;
    private boolean nativeWifiWarning, wifiWarning, dataEnabled, dataConnected, airplane;
    private String carrier = "";
    private BarState.Battery battery = new BarState.Battery(0, false, false);
    private BarState previous;
    private boolean running, receiverRegistered, observerRegistered, wifiRegistered;
    private boolean subscriptionsRegistered, activeRegistered;

    DeviceSignals(Context context, Handler main, Runnable onChanged, Consumer<Throwable> unavailable) {
        Context app = context.getApplicationContext();
        this.context = app == null ? context : app;
        this.main = main;
        this.executor = main::post;
        this.onChanged = onChanged;
        this.unavailable = unavailable;
        connectivity = this.context.getSystemService(ConnectivityManager.class);
        wifiManager = this.context.getSystemService(WifiManager.class);
        telephony = this.context.getSystemService(TelephonyManager.class);
        subscriptions = this.context.getSystemService(SubscriptionManager.class);
        power = this.context.getSystemService(PowerManager.class);
    }

    void start() {
        if (running) return;
        running = true;
        activeData = SubscriptionManager.getActiveDataSubscriptionId();
        airplane = Settings.Global.getInt(context.getContentResolver(),
                Settings.Global.AIRPLANE_MODE_ON, 0) == 1;
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_BATTERY_CHANGED);
        filter.addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED);
        filter.addAction(Intent.ACTION_TIME_TICK);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        filter.addAction(Intent.ACTION_LOCALE_CHANGED);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_CONFIGURATION_CHANGED);
        filter.addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
        filter.addAction(WifiManager.RSSI_CHANGED_ACTION);
        filter.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        safely(() -> {
            Intent sticky = context.registerReceiver(events, filter, null, main, Context.RECEIVER_EXPORTED);
            receiverRegistered = true;
            if (sticky != null) readBattery(sticky);
        });
        safely(() -> {
            context.getContentResolver().registerContentObserver(Settings.System.getUriFor(
                    Settings.System.TIME_12_24), false, timeFormat);
            observerRegistered = true;
        });
        if (connectivity != null) safely(() -> {
            connectivity.registerNetworkCallback(new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), wifiCallback, main);
            wifiRegistered = true;
        });
        if (subscriptions != null) safely(() -> {
            subscriptions.addOnSubscriptionsChangedListener(executor, onSubscriptions);
            subscriptionsRegistered = true;
        });
        if (telephony != null) safely(() -> {
            telephony.registerTelephonyCallback(executor, onActiveData);
            activeRegistered = true;
        });
        safely(this::updateWifi);
        safely(this::selectLine);
        publish();
    }

    void stop() {
        if (!running) return;
        running = false;
        if (receiverRegistered) safely(() -> context.unregisterReceiver(events));
        if (observerRegistered) safely(() -> context.getContentResolver().unregisterContentObserver(timeFormat));
        if (wifiRegistered) safely(() -> connectivity.unregisterNetworkCallback(wifiCallback));
        if (subscriptionsRegistered) safely(() -> subscriptions.removeOnSubscriptionsChangedListener(onSubscriptions));
        if (activeRegistered) safely(() -> telephony.unregisterTelephonyCallback(onActiveData));
        receiverRegistered = observerRegistered = wifiRegistered = subscriptionsRegistered = activeRegistered = false;
        disconnectLine();
        wifiNetworks.clear();
    }

    BarState snapshot() {
        BarState.MobileService current = airplane ? BarState.MobileService.AIRPLANE : service;
        int bars = nativeWifi >= 0 ? nativeWifi : wifiLevel;
        boolean warning = nativeWifi >= 0 ? nativeWifiWarning || wifiWarning : wifiWarning;
        String rat = radioType();
        return new BarState(new BarState.Radio(carrier, current, cellLevel, bars, warning,
                dataEnabled, rat), battery, LocalTime.now().truncatedTo(ChronoUnit.MINUTES),
                DateFormat.is24HourFormat(context));
    }

    void nativeBattery(int level, boolean charging, boolean powerSave) {
        battery = new BarState.Battery(level, charging, powerSave);
        publish();
    }

    void nativeWifi(int level, boolean warning) {
        nativeWifi = level < 0 ? -1 : scaleWifi(level, maxWifiLevel());
        nativeWifiWarning = warning;
        publish();
    }

    void publish() {
        if (!running) return;
        BarState next = snapshot();
        if (next.equals(previous)) return;
        previous = next;
        onChanged.run();
    }

    private final BroadcastReceiver events = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (!running || intent.getAction() == null) return;
            switch (intent.getAction()) {
                case Intent.ACTION_BATTERY_CHANGED -> readBattery(intent);
                case PowerManager.ACTION_POWER_SAVE_MODE_CHANGED ->
                        battery = new BarState.Battery(battery.level(), battery.charging(), powerSave());
                case Intent.ACTION_AIRPLANE_MODE_CHANGED -> {
                    airplane = Settings.Global.getInt(context.getContentResolver(),
                            Settings.Global.AIRPLANE_MODE_ON, 0) == 1;
                    safely(DeviceSignals.this::selectLine);
                }
                case WifiManager.RSSI_CHANGED_ACTION, WifiManager.NETWORK_STATE_CHANGED_ACTION ->
                        safely(DeviceSignals.this::updateWifi);
                default -> { }
            }
            publish();
        }
    };

    private final ContentObserver timeFormat = new ContentObserver(null) {
        @Override
        public void onChange(boolean selfChange) {
            main.post(DeviceSignals.this::publish);
        }
    };

    private void readBattery(Intent intent) {
        int raw = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        if (raw < 0 || scale <= 0) return;
        int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN);
        boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || (status == BatteryManager.BATTERY_STATUS_FULL
                && intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0);
        battery = new BarState.Battery(Math.round(raw * 100f / scale), charging, powerSave());
    }

    private boolean powerSave() {
        return power != null && power.isPowerSaveMode();
    }

    private final ConnectivityManager.NetworkCallback wifiCallback =
            new ConnectivityManager.NetworkCallback() {
        @Override
        public void onCapabilitiesChanged(Network network, NetworkCapabilities capabilities) {
            if (!running) return;
            wifiNetworks.put(network, capabilities);
            safely(DeviceSignals.this::updateWifi);
            publish();
        }

        @Override
        public void onLost(Network network) {
            if (!running) return;
            wifiNetworks.remove(network);
            safely(DeviceSignals.this::updateWifi);
            publish();
        }
    };

    @SuppressWarnings("deprecation")
    private void updateWifi() {
        if (wifiManager == null || !wifiManager.isWifiEnabled()) {
            wifiLevel = nativeWifi = -1;
            wifiWarning = false;
            return;
        }
        Network preferred = connectivity == null ? null : connectivity.getActiveNetwork();
        NetworkCapabilities selectedCapabilities = wifiNetworks.get(preferred);
        if (selectedCapabilities == null) {
            for (NetworkCapabilities candidate : wifiNetworks.values()) {
                if (candidate.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                    selectedCapabilities = candidate;
                    break;
                }
            }
        }
        WifiInfo info = wifiManager.getConnectionInfo();
        boolean associated = info != null && info.getNetworkId() >= 0
                && info.getSupplicantState() == SupplicantState.COMPLETED;
        if (selectedCapabilities == null && !associated) {
            wifiLevel = -1;
            wifiWarning = false;
            return;
        }
        if (!associated && selectedCapabilities != null
                && selectedCapabilities.getTransportInfo() instanceof WifiInfo fromNetwork) {
            info = fromNetwork;
        }
        wifiLevel = info == null ? 0 : scaleWifi(wifiManager.calculateSignalLevel(info.getRssi()),
                maxWifiLevel());
        wifiWarning = selectedCapabilities != null
                && !selectedCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    private int maxWifiLevel() {
        return wifiManager == null ? 4 : Math.max(1, wifiManager.getMaxSignalLevel());
    }

    static int scaleWifi(int level, int max) {
        if (level <= 0) return 1;
        return Math.min(3, 1 + (int) Math.round(2.0 * level / Math.max(1, max)));
    }

    private final SubscriptionManager.OnSubscriptionsChangedListener onSubscriptions =
            new SubscriptionManager.OnSubscriptionsChangedListener() {
        @Override
        public void onSubscriptionsChanged() {
            if (running) safely(DeviceSignals.this::selectLine);
        }
    };

    private final class ActiveDataCallback extends TelephonyCallback
            implements TelephonyCallback.ActiveDataSubscriptionIdListener {
        @Override
        public void onActiveDataSubscriptionIdChanged(int id) {
            if (!running) return;
            activeData = id;
            safely(DeviceSignals.this::selectLine);
        }
    }

    private final ActiveDataCallback onActiveData = new ActiveDataCallback();

    private void selectLine() {
        if (subscriptions == null || telephony == null) return;
        List<SubscriptionInfo> lines = subscriptions.getActiveSubscriptionInfoList();
        if (lines == null || lines.isEmpty()) {
            disconnectLine();
            carrier = "";
            service = BarState.MobileService.NO_SIM;
            publish();
            return;
        }
        SubscriptionInfo preferred = null;
        for (int id : new int[] {activeData, SubscriptionManager.getDefaultDataSubscriptionId(),
                SubscriptionManager.getDefaultVoiceSubscriptionId()}) {
            for (SubscriptionInfo candidate : lines) {
                if (candidate.getSubscriptionId() == id) {
                    preferred = candidate;
                    break;
                }
            }
            if (preferred != null) break;
        }
        if (preferred == null) preferred = lines.get(0);
        int id = preferred.getSubscriptionId();
        if (id != selected || line == null) {
            disconnectLine();
            selected = id;
            TelephonyManager manager = telephony.createForSubscriptionId(id);
            line = manager;
            safely(() -> dataEnabled = manager.isDataEnabled());
            safely(() -> {
                SignalStrength signal = manager.getSignalStrength();
                if (signal != null) cellLevel = signal.getLevel();
                ServiceState initial = manager.getServiceState();
                if (initial != null) setService(initial);
                dataRat = manager.getDataNetworkType();
                dataConnected = manager.getDataState() == TelephonyManager.DATA_CONNECTED;
            });
            MobileCallback listener = new MobileCallback(manager);
            safely(() -> {
                manager.registerTelephonyCallback(executor, listener);
                mobileCallback = listener;
            });
        }
        CharSequence simCarrier = preferred.getCarrierName();
        carrier = simCarrier == null ? "" : simCarrier.toString();
        updateCarrier();
        publish();
    }

    private void disconnectLine() {
        if (line != null && mobileCallback != null) {
            TelephonyManager previousLine = line;
            TelephonyCallback previousCallback = mobileCallback;
            safely(() -> previousLine.unregisterTelephonyCallback(previousCallback));
        }
        line = null;
        mobileCallback = null;
        selected = NO_SUB;
        display = null;
        service = BarState.MobileService.UNKNOWN;
        dataEnabled = dataConnected = false;
        cellLevel = dataRat = 0;
    }

    private void updateCarrier() {
        if (line == null) return;
        String operator = line.getNetworkOperatorName();
        if (operator != null && !operator.isBlank()) carrier = operator;
    }

    private void setService(ServiceState value) {
        service = switch (value.getState()) {
            case ServiceState.STATE_IN_SERVICE -> BarState.MobileService.IN_SERVICE;
            case ServiceState.STATE_EMERGENCY_ONLY -> BarState.MobileService.EMERGENCY_ONLY;
            default -> BarState.MobileService.NO_SERVICE;
        };
    }

    private String radioType() {
        int rat = display == null ? dataRat : display.getNetworkType();
        if (rat == TelephonyManager.NETWORK_TYPE_UNKNOWN) rat = dataRat;
        if (display != null && rat == TelephonyManager.NETWORK_TYPE_LTE
                && (dataRat == TelephonyManager.NETWORK_TYPE_UNKNOWN || dataRat == TelephonyManager.NETWORK_TYPE_LTE)
                && (display.getOverrideNetworkType() == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA
                || display.getOverrideNetworkType() == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED)) {
            return "5G";
        }
        return switch (rat) {
            case TelephonyManager.NETWORK_TYPE_NR -> "5G";
            case TelephonyManager.NETWORK_TYPE_LTE -> "4G";
            case TelephonyManager.NETWORK_TYPE_HSPAP -> "H+";
            case TelephonyManager.NETWORK_TYPE_HSDPA, TelephonyManager.NETWORK_TYPE_HSUPA,
                    TelephonyManager.NETWORK_TYPE_HSPA -> "H";
            case TelephonyManager.NETWORK_TYPE_UMTS, TelephonyManager.NETWORK_TYPE_EVDO_0,
                    TelephonyManager.NETWORK_TYPE_EVDO_A, TelephonyManager.NETWORK_TYPE_EVDO_B,
                    TelephonyManager.NETWORK_TYPE_EHRPD, TelephonyManager.NETWORK_TYPE_TD_SCDMA -> "3G";
            case TelephonyManager.NETWORK_TYPE_EDGE -> "E";
            case TelephonyManager.NETWORK_TYPE_GPRS -> "G";
            case TelephonyManager.NETWORK_TYPE_1xRTT -> "1x";
            case TelephonyManager.NETWORK_TYPE_CDMA, TelephonyManager.NETWORK_TYPE_GSM,
                    TelephonyManager.NETWORK_TYPE_IDEN -> "2G";
            default -> "";
        };
    }

    private final class MobileCallback extends TelephonyCallback implements
            TelephonyCallback.ServiceStateListener, TelephonyCallback.SignalStrengthsListener,
            TelephonyCallback.DisplayInfoListener, TelephonyCallback.DataConnectionStateListener,
            TelephonyCallback.UserMobileDataStateListener {
        private final TelephonyManager manager;

        MobileCallback(TelephonyManager manager) {
            this.manager = manager;
        }

        private boolean current() {
            return running && manager == line;
        }

        @Override
        public void onServiceStateChanged(ServiceState value) {
            if (!current()) return;
            setService(value);
            safely(DeviceSignals.this::updateCarrier);
            publish();
        }

        @Override
        public void onSignalStrengthsChanged(SignalStrength value) {
            if (!current()) return;
            cellLevel = value.getLevel();
            publish();
        }

        @Override
        public void onDisplayInfoChanged(TelephonyDisplayInfo value) {
            if (!current()) return;
            display = value;
            publish();
        }

        @Override
        public void onDataConnectionStateChanged(int state, int networkType) {
            if (!current()) return;
            if (networkType != TelephonyManager.NETWORK_TYPE_UNKNOWN) dataRat = networkType;
            dataConnected = state == TelephonyManager.DATA_CONNECTED;
            if (dataConnected && service == BarState.MobileService.UNKNOWN) {
                service = BarState.MobileService.IN_SERVICE;
            }
            publish();
        }

        @Override
        public void onUserMobileDataStateChanged(boolean enabled) {
            if (!current()) return;
            dataEnabled = enabled;
            publish();
        }
    }

    private void safely(Runnable change) {
        try {
            change.run();
        } catch (RuntimeException error) {
            unavailable.accept(error);
        }
    }
}
