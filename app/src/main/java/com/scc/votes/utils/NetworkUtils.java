package com.scc.votes.utils;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

public final class NetworkUtils {
    public interface NetworkListener {
        void onNetworkChanged(boolean isOnline);
    }

    private NetworkUtils() {}

    public static boolean isOnline(Context context) {
        if (context == null) return false;
        ConnectivityManager cm = (ConnectivityManager) context.getApplicationContext()
                .getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        Network activeNetwork = cm.getActiveNetwork();
        if (activeNetwork == null) return false;
        NetworkCapabilities caps = cm.getNetworkCapabilities(activeNetwork);
        return caps != null && (
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                        || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                        || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        );
    }

    @Nullable
    public static ConnectivityManager.NetworkCallback registerNetworkListener(
            @NonNull Context context,
            @NonNull NetworkListener listener) {
        ConnectivityManager cm = (ConnectivityManager) context.getApplicationContext()
                .getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return null;

        Handler mainHandler = new Handler(Looper.getMainLooper());
        ConnectivityManager.NetworkCallback callback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(@NonNull Network network) {
                mainHandler.post(() -> listener.onNetworkChanged(true));
            }

            @Override
            public void onLost(@NonNull Network network) {
                mainHandler.post(() -> listener.onNetworkChanged(isOnline(context)));
            }
        };

        try {
            NetworkRequest request = new NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build();
            cm.registerNetworkCallback(request, callback);
            return callback;
        } catch (Exception e) {
            return null;
        }
    }

    public static void unregisterNetworkListener(
            @NonNull Context context,
            @Nullable ConnectivityManager.NetworkCallback callback) {
        if (callback == null) return;
        ConnectivityManager cm = (ConnectivityManager) context.getApplicationContext()
                .getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return;
        try {
            cm.unregisterNetworkCallback(callback);
        } catch (Exception ignored) {
        }
    }
}
