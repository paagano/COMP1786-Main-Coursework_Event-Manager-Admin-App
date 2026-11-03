package com.example.eventmanageradminapp;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.core.content.ContextCompat;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Captures a fresh foreground location fix and resolves it to a readable address.
 *
 * Surgical GPS improvement:
 * - Does not immediately accept last-known coordinates.
 * - Waits for a fresh provider update.
 * - Prefers accurate fixes and logs location quality.
 * - Keeps the existing Callback interface.
 */
public class GpsLocationHelper {

    private static final String TAG = "GPS_DEBUG";
    private static final long LOCATION_TIMEOUT_MS = 30_000L;
    private static final long MAX_LOCATION_AGE_MS = 15_000L;
    private static final float PREFERRED_ACCURACY_METERS = 50f;

    public interface Callback {
        void onLocationDetected(double latitude, double longitude, String address);
        void onError(String message);
    }

    private final Activity activity;
    private final LocationManager locationManager;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService geocoderExecutor = Executors.newSingleThreadExecutor();

    private LocationListener activeListener;
    private Runnable timeoutRunnable;
    private Callback activeCallback;
    private Location bestLocation;
    private boolean completed = false;

    public GpsLocationHelper(Activity activity) {
        this.activity = activity;
        this.locationManager = (LocationManager)
                activity.getSystemService(Context.LOCATION_SERVICE);
    }

    public void fetchLocation(Callback callback) {
        stopUpdates();
        completed = false;
        bestLocation = null;
        activeCallback = callback;

        boolean fine = ContextCompat.checkSelfPermission(activity,
                Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean coarse = ContextCompat.checkSelfPermission(activity,
                Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;

        if (!fine && !coarse) {
            Log.w(TAG, "Location permission not granted.");
            callback.onError("permission");
            return;
        }

        if (locationManager == null) {
            Log.e(TAG, "LocationManager unavailable.");
            callback.onError("unavailable");
            return;
        }

        try {
            List<String> providers = locationManager.getProviders(true);
            if (providers == null || providers.isEmpty()) {
                Log.w(TAG, "No enabled location providers.");
                callback.onError("unavailable");
                return;
            }

            Log.d(TAG, "Starting fresh location request. Fine permission: " + fine
                    + ", enabled providers: " + providers);

            activeListener = new LocationListener() {
                @Override
                public void onLocationChanged(Location location) {
                    if (location == null || completed) return;

                    long ageMs = Math.max(0L,
                            System.currentTimeMillis() - location.getTime());
                    float accuracy = location.hasAccuracy()
                            ? location.getAccuracy() : Float.MAX_VALUE;

                    Log.d(TAG, "Location update:"
                            + " provider=" + location.getProvider()
                            + ", latitude=" + location.getLatitude()
                            + ", longitude=" + location.getLongitude()
                            + ", accuracyMeters=" + accuracy
                            + ", ageMs=" + ageMs
                            + ", isMock=" + location.isMock());

                    // Do not accept stale provider updates.
                    if (ageMs > MAX_LOCATION_AGE_MS) {
                        Log.w(TAG, "Ignoring stale location update (" + ageMs + " ms).");
                        return;
                    }

                    // Coarse-only permission may not provide accuracy. Accept its
                    // fresh result, but log that accuracy is unavailable.
                    boolean accuracyAcceptable = !location.hasAccuracy()
                            || accuracy <= PREFERRED_ACCURACY_METERS;

                    if (bestLocation == null
                            || (location.hasAccuracy()
                            && (!bestLocation.hasAccuracy()
                            || accuracy < bestLocation.getAccuracy()))) {
                        bestLocation = new Location(location);
                    }

                    if (accuracyAcceptable) {
                        completed = true;
                        stopUpdates();
                        Log.i(TAG, "Accepted fresh location fix.");
                        resolveAddress(location, callback);
                    } else {
                        Log.d(TAG, "Fix is not yet accurate enough; waiting for a better fix.");
                    }
                }

                @Override
                public void onProviderEnabled(String provider) {
                    Log.d(TAG, "Provider enabled: " + provider);
                }

                @Override
                public void onProviderDisabled(String provider) {
                    Log.w(TAG, "Provider disabled: " + provider);
                }

                @Override
                public void onStatusChanged(String provider, int status, Bundle extras) {
                    Log.d(TAG, "Provider status changed: " + provider + ", status=" + status);
                }
            };

            // Request updates from enabled providers; GPS is preferred when
            // enabled, while network providers can assist with a fresh fix.
            for (String provider : providers) {
                try {
                    locationManager.requestLocationUpdates(
                            provider,
                            1000L,
                            0f,
                            activeListener,
                            Looper.getMainLooper());
                    Log.d(TAG, "Requested updates from provider: " + provider);
                } catch (SecurityException | IllegalArgumentException exception) {
                    Log.w(TAG, "Could not request provider " + provider, exception);
                }
            }

            timeoutRunnable = () -> {
                if (completed) return;

                completed = true;
                stopUpdates();

                if (bestLocation != null) {
                    long ageMs = Math.max(0L,
                            System.currentTimeMillis() - bestLocation.getTime());
                    Log.w(TAG, "Timeout. Best fix: lat=" + bestLocation.getLatitude()
                            + ", lon=" + bestLocation.getLongitude()
                            + ", accuracy=" + (bestLocation.hasAccuracy()
                            ? bestLocation.getAccuracy() : "unknown")
                            + "m, ageMs=" + ageMs);

                    // Do not silently claim this is a precise fresh fix.
                    callback.onError("unavailable");
                } else {
                    Log.w(TAG, "Timeout: no fresh location fix received.");
                    callback.onError("unavailable");
                }
            };

            mainHandler.postDelayed(timeoutRunnable, LOCATION_TIMEOUT_MS);

        } catch (SecurityException | IllegalArgumentException exception) {
            Log.e(TAG, "Location request failed.", exception);
            callback.onError("unavailable");
        }
    }

    private void resolveAddress(Location location, Callback callback) {
        if (timeoutRunnable != null) {
            mainHandler.removeCallbacks(timeoutRunnable);
            timeoutRunnable = null;
        }

        geocoderExecutor.execute(() -> {
            String addressText = String.format(Locale.getDefault(),
                    "Lat: %.6f, Lon: %.6f",
                    location.getLatitude(), location.getLongitude());

            try {
                if (Geocoder.isPresent()) {
                    Geocoder geocoder = new Geocoder(activity, Locale.getDefault());
                    List<Address> addresses = geocoder.getFromLocation(
                            location.getLatitude(), location.getLongitude(), 1);

                    if (addresses != null && !addresses.isEmpty()) {
                        Address address = addresses.get(0);
                        String line = address.getAddressLine(0);
                        if (line != null && !line.trim().isEmpty()) {
                            addressText = line;
                        }
                    }
                }
            } catch (IOException | IllegalArgumentException exception) {
                Log.w(TAG, "Reverse geocoding failed; returning coordinates.", exception);
            }

            final String resultAddress = addressText;
            Log.i(TAG, "GPS_DEBUG final fix: Latitude=" + location.getLatitude()
                    + ", Longitude=" + location.getLongitude()
                    + ", Accuracy=" + (location.hasAccuracy()
                    ? location.getAccuracy() + "m" : "unknown")
                    + ", Provider=" + location.getProvider()
                    + ", Address=" + resultAddress);

            mainHandler.post(() ->
                    callback.onLocationDetected(
                            location.getLatitude(),
                            location.getLongitude(),
                            resultAddress));
        });
    }

    public void stopUpdates() {
        if (timeoutRunnable != null) {
            mainHandler.removeCallbacks(timeoutRunnable);
            timeoutRunnable = null;
        }

        if (activeListener != null && locationManager != null) {
            try {
                locationManager.removeUpdates(activeListener);
            } catch (SecurityException ignored) {
            }
            activeListener = null;
        }
    }

    public void close() {
        stopUpdates();
        geocoderExecutor.shutdownNow();
    }
}
