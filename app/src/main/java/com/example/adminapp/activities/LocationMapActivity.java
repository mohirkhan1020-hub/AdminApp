package com.example.adminapp.activities;

import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.text.format.DateUtils;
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

import org.osmdroid.api.IGeoPoint;
import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.XYTileSource;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.util.MapTileIndex;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polygon;
import org.osmdroid.views.overlay.Polyline;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class LocationMapActivity extends AppCompatActivity {

    private MapView mapView;
    private TextView tvLocationInfo;
    private FirebaseHelper firebaseHelper;

    private String deviceId = "";
    private String deviceName = "Child Device";

    private Marker childMarker;
    private Polygon safeZoneCircle;
    private Polyline routePolyline;
    private GeoPoint lastChildPoint = null;
    private boolean showingRoute = false;

    private ValueEventListener locationListener;
    private ValueEventListener safeZoneListener;

    // 403 ব্লক ছাড়া ফ্রি হাই-স্পিড CARTO টাইল সার্ভার (Google Maps-এর মতো ক্লিয়ার রাস্তাঘাট)
    private static final XYTileSource CARTO_VOYAGER = new XYTileSource(
            "CartoVoyager",
            0, 19, 256, ".png",
            new String[]{
                    "https://a.basemaps.cartocdn.com/rastertiles/voyager/",
                    "https://b.basemaps.cartocdn.com/rastertiles/voyager/",
                    "https://c.basemaps.cartocdn.com/rastertiles/voyager/",
                    "https://d.basemaps.cartocdn.com/rastertiles/voyager/"
            }
    ) {
        @Override
        public String getTileURLString(long pMapTileIndex) {
            return getBaseUrl() + MapTileIndex.getZoom(pMapTileIndex) + "/"
                    + MapTileIndex.getX(pMapTileIndex) + "/"
                    + MapTileIndex.getY(pMapTileIndex) + mImageFilenameEnding;
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // ১. কনফিগারেশন সেট করা
        Configuration.getInstance().load(this, getSharedPreferences("osmdroid", MODE_PRIVATE));
        Configuration.getInstance().setUserAgentValue("ParentGuardAdmin/2.5 (" + System.currentTimeMillis() + ")");

        // ২. আগের ৪MD 403 ব্লকের দূষিত ক্যাশ ক্লিন করা
        try {
            File tileCache = Configuration.getInstance().getOsmdroidTileCache();
            if (tileCache != null && tileCache.exists()) {
                deleteDir(tileCache);
            }
        } catch (Exception ignored) {}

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

        mapView = findViewById(R.id.mapView);
        // ব্লক হওয়া MAPNIK এর বদলে CARTO_VOYAGER ব্যবহার করা হলো
        mapView.setTileSource(CARTO_VOYAGER);
        mapView.setMultiTouchControls(true);
        mapView.getController().setZoom(16.5);

        // লোকেশন টেক্সটে চাপলে সরাসরি Google Maps অ্যাপেও চলে যাবে
        tvLocationInfo.setOnClickListener(v -> {
            if (lastChildPoint != null) {
                Uri uri = Uri.parse(String.format(Locale.US, "geo:%f,%f?q=%f,%f(%s)",
                        lastChildPoint.getLatitude(), lastChildPoint.getLongitude(),
                        lastChildPoint.getLatitude(), lastChildPoint.getLongitude(), deviceName));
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

                double lat = ((Number) latObj).doubleValue();
                double lng = ((Number) lngObj).doubleValue();
                long time = timeObj instanceof Number ? ((Number) timeObj).longValue() : System.currentTimeMillis();

                GeoPoint pt = new GeoPoint(lat, lng);
                boolean firstFix = (lastChildPoint == null);
                lastChildPoint = pt;

                if (childMarker == null) {
                    childMarker = new Marker(mapView);
                    childMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
                    mapView.getOverlays().add(childMarker);
                }
                childMarker.setPosition(pt);
                childMarker.setTitle(deviceName);

                if (firstFix) {
                    mapView.getController().animateTo(pt);
                }
                mapView.invalidate();

                CharSequence rel = DateUtils.getRelativeTimeSpanString(
                        time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS);
                tvLocationInfo.setText(String.format(Locale.US,
                        "📍 %.5f, %.5f  •  %s (Tap for Google Maps)", lat, lng, rel));
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        firebaseHelper.listenToLocation(deviceId, locationListener);
    }

    private void listenToSafeZone() {
        safeZoneListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot s) {
                if (safeZoneCircle != null) {
                    mapView.getOverlays().remove(safeZoneCircle);
                    safeZoneCircle = null;
                }
                boolean enabled = Boolean.TRUE.equals(s.child("enabled").getValue(Boolean.class));
                Object latObj = s.child("lat").getValue();
                Object lngObj = s.child("lng").getValue();
                Object radObj = s.child("radiusMeters").getValue();
                if (!enabled || !(latObj instanceof Number) || !(lngObj instanceof Number)) {
                    mapView.invalidate();
                    return;
                }

                double lat = ((Number) latObj).doubleValue();
                double lng = ((Number) lngObj).doubleValue();
                double radius = radObj instanceof Number ? ((Number) radObj).doubleValue() : 200.0;

                safeZoneCircle = new Polygon(mapView);
                safeZoneCircle.setPoints(Polygon.pointsAsCircle(new GeoPoint(lat, lng), radius));
                safeZoneCircle.getFillPaint().setColor(0x264CAF50);
                safeZoneCircle.getOutlinePaint().setColor(Color.parseColor("#4CAF50"));
                safeZoneCircle.getOutlinePaint().setStrokeWidth(4f);
                mapView.getOverlays().add(0, safeZoneCircle);
                mapView.invalidate();
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        firebaseHelper.listenToSafeZone(deviceId, safeZoneListener);
    }

    private void showSafeZoneDialog() {
        IGeoPoint target = lastChildPoint != null ? lastChildPoint : mapView.getMapCenter();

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

                    firebaseHelper.saveSafeZone(deviceId, name, target.getLatitude(), target.getLongitude(),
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
            if (routePolyline != null) {
                mapView.getOverlays().remove(routePolyline);
                routePolyline = null;
                mapView.invalidate();
            }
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

            List<GeoPoint> geoPoints = new ArrayList<>();
            for (LocationPoint p : points) {
                geoPoints.add(new GeoPoint(p.getLat(), p.getLng()));
            }
            if (routePolyline != null) mapView.getOverlays().remove(routePolyline);
            routePolyline = new Polyline(mapView);
            routePolyline.setPoints(geoPoints);
            routePolyline.getOutlinePaint().setColor(Color.parseColor("#3F51B5"));
            routePolyline.getOutlinePaint().setStrokeWidth(8f);
            mapView.getOverlays().add(routePolyline);
            mapView.invalidate();
        });
    }

    private boolean deleteDir(File dir) {
        if (dir != null && dir.isDirectory()) {
            String[] children = dir.list();
            if (children != null) {
                for (String child : children) {
                    boolean success = deleteDir(new File(dir, child));
                    if (!success) return false;
                }
            }
            return dir.delete();
        } else if (dir != null && dir.isFile()) {
            return dir.delete();
        }
        return false;
    }

    @Override
    protected void onResume() {
        super.onResume();
        mapView.onResume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        mapView.onPause();
    }

    @Override
    protected void onDestroy() {
        if (locationListener != null) firebaseHelper.removeLocationListener(deviceId, locationListener);
        if (safeZoneListener != null) firebaseHelper.removeSafeZoneListener(deviceId, safeZoneListener);
        super.onDestroy();
    }
}