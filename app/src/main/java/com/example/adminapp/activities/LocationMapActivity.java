package com.example.adminapp.activities;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.adminapp.R;
import com.example.adminapp.models.LocationPoint;
import com.example.adminapp.utils.FirebaseHelper;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class LocationMapActivity extends AppCompatActivity {

    private WebView mapWebView;
    private TextView tvLocationInfo;
    private FirebaseHelper firebaseHelper;

    private String deviceId = "";
    private String deviceName = "Child Device";

    private double currentLat = 0;
    private double currentLng = 0;
    private boolean isMapLoaded = false;
    private boolean showingRoute = false;

    private ValueEventListener locationListener;
    private ValueEventListener safeZoneListener;

    // কোনো API Key ছাড়া ১০০% ক্লিয়ার Google Maps রোডম্যাপ রেন্ডারার HTML
    private static final String LEAFLET_HTML = "<!DOCTYPE html>\n" +
            "<html>\n" +
            "<head>\n" +
            "  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no\" />\n" +
            "  <link rel=\"stylesheet\" href=\"https://unpkg.com/leaflet@1.9.4/dist/leaflet.css\" />\n" +
            "  <script src=\"https://unpkg.com/leaflet@1.9.4/dist/leaflet.js\"></script>\n" +
            "  <style>\n" +
            "    body, html, #map { margin: 0; padding: 0; height: 100%; width: 100%; background: #f0f0f0; }\n" +
            "    .leaflet-control-attribution { font-size: 9px; }\n" +
            "  </style>\n" +
            "</head>\n" +
            "<body>\n" +
            "  <div id=\"map\"></div>\n" +
            "  <script>\n" +
            "    var map = L.map('map', { zoomControl: false }).setView([29.2759, 47.9584], 16);\n" +
            "    L.control.zoom({ position: 'bottomright' }).addTo(map);\n" +
            "\n" +
            "    // Google Maps Roadmap Hybrid tiles (NO API KEY REQUIRED, 100% UNBLOCKED)\n" +
            "    L.tileLayer('https://mt1.google.com/vt/lyrs=m&x={x}&y={y}&z={z}', {\n" +
            "      maxZoom: 20,\n" +
            "      subdomains: ['mt0', 'mt1', 'mt2', 'mt3']\n" +
            "    }).addTo(map);\n" +
            "\n" +
            "    var childMarker = null;\n" +
            "    var safeZoneCircle = null;\n" +
            "    var routePolyline = null;\n" +
            "\n" +
            "    function updateChildLocation(lat, lng, name) {\n" +
            "      if (!childMarker) {\n" +
            "        childMarker = L.marker([lat, lng]).addTo(map).bindPopup('<b>' + name + '</b>').openPopup();\n" +
            "        map.setView([lat, lng], 16);\n" +
            "      } else {\n" +
            "        childMarker.setLatLng([lat, lng]);\n" +
            "        childMarker.getPopup().setContent('<b>' + name + '</b>');\n" +
            "      }\n" +
            "    }\n" +
            "\n" +
            "    function updateSafeZone(lat, lng, radiusMeters, enabled) {\n" +
            "      if (safeZoneCircle) { map.removeLayer(safeZoneCircle); safeZoneCircle = null; }\n" +
            "      if (enabled && lat && lng) {\n" +
            "        safeZoneCircle = L.circle([lat, lng], {\n" +
            "          color: '#4CAF50',\n" +
            "          fillColor: '#4CAF50',\n" +
            "          fillOpacity: 0.2,\n" +
            "          radius: radiusMeters\n" +
            "        }).addTo(map);\n" +
            "      }\n" +
            "    }\n" +
            "\n" +
            "    function setRoute(pointsJson) {\n" +
            "      if (routePolyline) { map.removeLayer(routePolyline); routePolyline = null; }\n" +
            "      if (pointsJson && pointsJson.length > 0) {\n" +
            "        routePolyline = L.polyline(pointsJson, { color: '#3F51B5', weight: 5 }).addTo(map);\n" +
            "        map.fitBounds(routePolyline.getBounds(), { padding: [40, 40] });\n" +
            "      }\n" +
            "    }\n" +
            "\n" +
            "    map.on('click', function(e) {\n" +
            "      AndroidBridge.onMapClicked(e.latlng.lat, e.latlng.lng);\n" +
            "    });\n" +
            "  </script>\n" +
            "</body>\n" +
            "</html>";

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_location_map);

        deviceId = getIntent().getStringExtra(DashboardActivity.EXTRA_DEVICE_ID);
        String name = getIntent().getStringExtra(DashboardActivity.EXTRA_DEVICE_NAME);
        if (!TextUtils.isEmpty(name)) deviceName = name;
        if (TextUtils.isEmpty(deviceId)) {
            finish();
            return;
        }

        firebaseHelper = new FirebaseHelper(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbarMap);
        toolbar.setNavigationOnClickListener(v -> finish());

        tvLocationInfo = findViewById(R.id.tvLocationInfo);
        MaterialButton btnSetSafeZone = findViewById(R.id.btnSetSafeZone);
        MaterialButton btnToggleRoute = findViewById(R.id.btnToggleRoute);
        mapWebView = findViewById(R.id.mapWebView);

        // WebView ইঞ্জিন সেটআপ
        WebSettings ws = mapWebView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setCacheMode(WebSettings.LOAD_DEFAULT);
        mapWebView.setWebChromeClient(new WebChromeClient());
        mapWebView.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void onMapClicked(double lat, double lng) {
                // ম্যাপে ক্লিক করলে টার্গেট পয়েন্ট আপডেট করা
                currentLat = lat;
                currentLng = lng;
            }
        }, "AndroidBridge");

        mapWebView.loadDataWithBaseURL("https://maps.google.com", LEAFLET_HTML, "text/html", "UTF-8", null);
        mapWebView.postDelayed(() -> isMapLoaded = true, 1200L);

        tvLocationInfo.setOnClickListener(v -> {
            if (currentLat != 0 && currentLng != 0) {
                Uri uri = Uri.parse(String.format(Locale.US, "geo:%f,%f?q=%f,%f(%s)",
                        currentLat, currentLng, currentLat, currentLng, deviceName));
                startActivity(new Intent(Intent.ACTION_VIEW, uri));
            }
        });

        btnSetSafeZone.setOnClickListener(v -> showSafeZoneDialog());
        btnToggleRoute.setOnClickListener(v -> toggleHistoryRoute(btnToggleRoute));

        listenToChildLocation();
        listenToSafeZone();
    }

    private void listenToChildLocation() {
        locationListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists()) return;
                Object latObj = snapshot.child("lat").getValue();
                Object lngObj = snapshot.child("lng").getValue();
                Object timeObj = snapshot.child("time").getValue();
                if (!(latObj instanceof Number) || !(lngObj instanceof Number)) return;

                currentLat = ((Number) latObj).doubleValue();
                currentLng = ((Number) lngObj).doubleValue();
                long time = timeObj instanceof Number ? ((Number) timeObj).longValue() : System.currentTimeMillis();

                String js = String.format(Locale.US, "updateChildLocation(%f, %f, '%s');", currentLat, currentLng, deviceName);
                mapWebView.evaluateJavascript(js, null);

                CharSequence rel = DateUtils.getRelativeTimeSpanString(
                        time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS);
                tvLocationInfo.setText(String.format(Locale.US,
                        "📍 %.5f, %.5f  •  %s (Tap for Google Maps App)", currentLat, currentLng, rel));
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        firebaseHelper.listenToLocation(deviceId, locationListener);
    }

    private void listenToSafeZone() {
        safeZoneListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot s) {
                boolean enabled = Boolean.TRUE.equals(s.child("enabled").getValue(Boolean.class));
                Object latObj = s.child("lat").getValue();
                Object lngObj = s.child("lng").getValue();
                Object radObj = s.child("radiusMeters").getValue();

                double lat = latObj instanceof Number ? ((Number) latObj).doubleValue() : 0;
                double lng = lngObj instanceof Number ? ((Number) lngObj).doubleValue() : 0;
                double rad = radObj instanceof Number ? ((Number) radObj).doubleValue() : 200;

                String js = String.format(Locale.US, "updateSafeZone(%f, %f, %f, %b);", lat, lng, rad, enabled);
                mapWebView.evaluateJavascript(js, null);
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        firebaseHelper.listenToSafeZone(deviceId, safeZoneListener);
    }

    private void showSafeZoneDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad / 2, pad, 0);

        EditText etName = new EditText(this);
        etName.setHint(R.string.hint_zone_name);
        etName.setText("Home");
        layout.addView(etName);

        EditText etRadius = new EditText(this);
        etRadius.setHint(R.string.hint_zone_radius);
        etRadius.setInputType(InputType.TYPE_CLASS_NUMBER);
        etRadius.setText("200");
        layout.addView(etRadius);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_safe_zone_title)
                .setView(layout)
                .setPositiveButton(R.string.btn_save, (d, w) -> {
                    String name = etName.getText().toString().trim();
                    if (name.isEmpty()) name = "Safe Zone";
                    float radius = 200f;
                    try {
                        radius = Math.max(50f, Float.parseFloat(etRadius.getText().toString().trim()));
                    } catch (Exception ignored) {}

                    firebaseHelper.saveSafeZone(deviceId, name, currentLat, currentLng,
                            radius, true, (ok, msg) -> Toast.makeText(this,
                                    ok ? getString(R.string.msg_safe_zone_saved) : msg,
                                    Toast.LENGTH_SHORT).show());
                })
                .setNeutralButton("Disable Zone", (d, w) ->
                        firebaseHelper.saveSafeZone(deviceId, "", 0, 0, 0, false, (ok, msg) -> {}))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void toggleHistoryRoute(MaterialButton btn) {
        if (showingRoute) {
            showingRoute = false;
            mapWebView.evaluateJavascript("setRoute([]);", null);
            btn.setText(R.string.btn_toggle_route);
            return;
        }

        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        firebaseHelper.fetchLocationHistory(deviceId, today, points -> {
            if (points.isEmpty()) {
                Toast.makeText(this, "No route history for today yet", Toast.LENGTH_SHORT).show();
                return;
            }
            showingRoute = true;
            btn.setText("Hide Route");

            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < points.size(); i++) {
                LocationPoint p = points.get(i);
                if (i > 0) sb.append(",");
                sb.append(String.format(Locale.US, "[%f,%f]", p.getLat(), p.getLng()));
            }
            sb.append("]");

            mapWebView.evaluateJavascript("setRoute(" + sb + ");", null);
        });
    }

    @Override
    protected void onDestroy() {
        if (locationListener != null) firebaseHelper.removeLocationListener(deviceId, locationListener);
        if (safeZoneListener != null) firebaseHelper.removeSafeZoneListener(deviceId, safeZoneListener);
        super.onDestroy();
    }
}