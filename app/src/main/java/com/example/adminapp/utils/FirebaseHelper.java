package com.example.adminapp.utils;

import android.content.Context;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.adminapp.models.AppInfo;
import com.example.adminapp.models.ChildDevice;
import com.example.adminapp.models.UsageReport;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ServerValue;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

// Central Firebase Auth & Realtime Database helper
public class FirebaseHelper {

    private final FirebaseAuth auth;
    private final DatabaseReference rootRef;

    public interface SimpleCallback {
        void onComplete(boolean success, @Nullable String message);
    }

    public interface LinkCodeCallback {
        void onCodeGenerated(String code, String deviceId);
        void onError(String message);
    }

    public interface ChildrenCallback {
        void onLoaded(List<ChildDevice> devices);
        void onError(String message);
    }

    public interface AppsCallback {
        void onLoaded(List<AppInfo> apps);
        void onError(String message);
    }

    public interface SettingsCallback {
        void onLoaded(int dailyLimitMin, String sleepStart, String sleepEnd, String pin);
    }

    public interface UsageCallback {
        void onLoaded(List<UsageReport> reports);
    }

    public interface WeeklyUsageCallback {
        void onLoaded(Map<String, Long> dateTotals);
    }

    public FirebaseHelper(@NonNull Context context) {
        auth = FirebaseAuth.getInstance();
        rootRef = FirebaseDatabase.getInstance().getReference();
    }

    @Nullable
    public FirebaseUser getCurrentUser() {
        return auth.getCurrentUser();
    }

    @Nullable
    public String getCurrentUid() {
        return auth.getCurrentUser() != null ? auth.getCurrentUser().getUid() : null;
    }

    // ==================== AUTH ====================

    public void login(String email, String password, SimpleCallback callback) {
        auth.signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(r -> callback.onComplete(true, null))
                .addOnFailureListener(e -> callback.onComplete(false, e.getMessage()));
    }

    public void signup(String name, String email, String password, SimpleCallback callback) {
        auth.createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener(result -> {
                    if (result.getUser() != null) {
                        Map<String, Object> profile = new HashMap<>();
                        profile.put("name", name);
                        profile.put("email", email);
                        rootRef.child("users").child(result.getUser().getUid()).updateChildren(profile);
                    }
                    callback.onComplete(true, null);
                })
                .addOnFailureListener(e -> callback.onComplete(false, e.getMessage()));
    }

    public void sendPasswordReset(String email, SimpleCallback callback) {
        auth.sendPasswordResetEmail(email)
                .addOnSuccessListener(u -> callback.onComplete(true, null))
                .addOnFailureListener(e -> callback.onComplete(false, e.getMessage()));
    }

    public void logout() {
        auth.signOut();
    }

    public void saveFcmToken(String token) {
        String uid = getCurrentUid();
        if (!TextUtils.isEmpty(uid) && !TextUtils.isEmpty(token)) {
            rootRef.child("users").child(uid).child("fcmToken").setValue(token);
        }
    }

    // ==================== PAIRING (ChildApp + AdminApp compatible) ====================

    public void generateLinkCode(LinkCodeCallback callback) {
        String uid = getCurrentUid();
        if (TextUtils.isEmpty(uid)) {
            callback.onError("Not logged in");
            return;
        }

        String code = String.valueOf(100000 + new Random().nextInt(900000));
        String deviceId = rootRef.child("devices").push().getKey();
        if (deviceId == null) deviceId = "dev_" + code;
        long expiresAt = System.currentTimeMillis() + 30_000L;

        Map<String, Object> codeData = new HashMap<>();
        codeData.put("deviceId", deviceId);
        codeData.put("expiresAt", expiresAt);
        codeData.put("parentId", uid);

        // ChildApp reads 'linkCodes', spec also mentions 'link_codes' -> write both
        rootRef.child("linkCodes").child(code).setValue(codeData);
        rootRef.child("link_codes").child(code).setValue(codeData);

        Map<String, Object> initDevice = new HashMap<>();
        initDevice.put("parentId", uid);
        initDevice.put("linked", false);

        final String finalDeviceId = deviceId;
        rootRef.child("devices").child(deviceId).updateChildren(initDevice)
                .addOnSuccessListener(u -> {
                    rootRef.child("users").child(uid).child("children").child(finalDeviceId).setValue(true);
                    callback.onCodeGenerated(code, finalDeviceId);
                })
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    public void listenForDeviceLinked(String deviceId, ValueEventListener listener) {
        rootRef.child("devices").child(deviceId).child("linked").addValueEventListener(listener);
    }

    public void removeDeviceLinkedListener(String deviceId, ValueEventListener listener) {
        rootRef.child("devices").child(deviceId).child("linked").removeEventListener(listener);
    }

    // ==================== DEVICE LIST & STATUS ====================

    public void loadMyChildren(ChildrenCallback callback) {
        String uid = getCurrentUid();
        if (TextUtils.isEmpty(uid)) {
            callback.onError("Not authenticated");
            return;
        }

        rootRef.child("users").child(uid).child("children")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (!snapshot.exists() || snapshot.getChildrenCount() == 0) {
                            callback.onLoaded(new ArrayList<>());
                            return;
                        }
                        List<String> deviceIds = new ArrayList<>();
                        for (DataSnapshot child : snapshot.getChildren()) {
                            if (child.getKey() != null) deviceIds.add(child.getKey());
                        }
                        fetchDevicesByIds(deviceIds, callback);
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        callback.onError(error.getMessage());
                    }
                });
    }

    private void fetchDevicesByIds(List<String> ids, ChildrenCallback callback) {
        List<ChildDevice> result = new ArrayList<>();
        final int[] remaining = {ids.size()};

        for (String id : ids) {
            rootRef.child("devices").child(id).addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snap) {
                    Boolean linked = snap.child("linked").getValue(Boolean.class);
                    if (Boolean.TRUE.equals(linked)) {
                        String name = snap.child("deviceName").getValue(String.class);
                        Long lastSeen = snap.child("lastSeen").getValue(Long.class);
                        result.add(new ChildDevice(
                                id,
                                name != null ? name : "Child Phone",
                                lastSeen != null ? lastSeen : 0L,
                                true
                        ));
                    }
                    remaining[0]--;
                    if (remaining[0] == 0) callback.onLoaded(result);
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    remaining[0]--;
                    if (remaining[0] == 0) callback.onLoaded(result);
                }
            });
        }
    }

    public void listenToDevice(String deviceId, ValueEventListener listener) {
        rootRef.child("devices").child(deviceId).addValueEventListener(listener);
    }

    public void removeDeviceListener(String deviceId, ValueEventListener listener) {
        rootRef.child("devices").child(deviceId).removeEventListener(listener);
    }

    // ==================== APPS & BLOCKLIST ====================

    public void fetchInstalledApps(String deviceId, AppsCallback callback) {
        rootRef.child("devices").child(deviceId).child("apps")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot appsSnap) {
                        rootRef.child("settings").child(deviceId).child("blockedApps")
                                .addListenerForSingleValueEvent(new ValueEventListener() {
                                    @Override
                                    public void onDataChange(@NonNull DataSnapshot blockedSnap) {
                                        Set<String> blockedSet = new HashSet<>();
                                        for (DataSnapshot b : blockedSnap.getChildren()) {
                                            if (b.getValue() instanceof String) {
                                                blockedSet.add((String) b.getValue());
                                            } else if (Boolean.TRUE.equals(b.getValue(Boolean.class)) && b.getKey() != null) {
                                                blockedSet.add(unsanitizePackageKey(b.getKey()));
                                            }
                                        }

                                        List<AppInfo> list = new ArrayList<>();
                                        for (DataSnapshot appChild : appsSnap.getChildren()) {
                                            if (appChild.getKey() == null) continue;
                                            String pkg = unsanitizePackageKey(appChild.getKey());
                                            String name = appChild.getValue(String.class);
                                            list.add(new AppInfo(pkg, name != null ? name : pkg, blockedSet.contains(pkg)));
                                        }
                                        Collections.sort(list, (a, b) -> a.getAppName().compareToIgnoreCase(b.getAppName()));
                                        callback.onLoaded(list);
                                    }

                                    @Override
                                    public void onCancelled(@NonNull DatabaseError error) {
                                        callback.onError(error.getMessage());
                                    }
                                });
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        callback.onError(error.getMessage());
                    }
                });
    }

    public void saveBlockedApps(String deviceId, List<String> blockedPackages, SimpleCallback callback) {
        rootRef.child("settings").child(deviceId).child("blockedApps").setValue(blockedPackages)
                .addOnSuccessListener(u -> callback.onComplete(true, null))
                .addOnFailureListener(e -> callback.onComplete(false, e.getMessage()));
    }

    // ==================== SETTINGS, TIME LIMIT & REMOTE LOCK ====================

    public void fetchSettings(String deviceId, SettingsCallback callback) {
        rootRef.child("settings").child(deviceId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot s) {
                Integer limit = s.child("dailyLimitMin").getValue(Integer.class);
                String start = s.child("sleepStart").getValue(String.class);
                String end = s.child("sleepEnd").getValue(String.class);
                String pin = s.child("pin").getValue(String.class);
                callback.onLoaded(
                        limit != null ? limit : 120,
                        start != null ? start : "22:00",
                        end != null ? end : "07:00",
                        pin != null ? pin : "1234"
                );
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                callback.onLoaded(120, "22:00", "07:00", "1234");
            }
        });
    }

    public void saveTimeLimitAndSchedule(String deviceId, int dailyLimitMin,
                                         String sleepStart, String sleepEnd, SimpleCallback callback) {
        Map<String, Object> updates = new HashMap<>();
        updates.put("dailyLimitMin", dailyLimitMin);
        updates.put("sleepStart", sleepStart);
        updates.put("sleepEnd", sleepEnd);

        rootRef.child("settings").child(deviceId).updateChildren(updates)
                .addOnSuccessListener(u -> callback.onComplete(true, null))
                .addOnFailureListener(e -> callback.onComplete(false, e.getMessage()));
    }

    public void savePin(String deviceId, String pin, SimpleCallback callback) {
        if (!TextUtils.isEmpty(deviceId)) {
            rootRef.child("settings").child(deviceId).child("pin").setValue(pin)
                    .addOnSuccessListener(u -> callback.onComplete(true, null))
                    .addOnFailureListener(e -> callback.onComplete(false, e.getMessage()));
        } else {
            // Update PIN for all children of logged-in parent
            loadMyChildren(new ChildrenCallback() {
                @Override
                public void onLoaded(List<ChildDevice> devices) {
                    for (ChildDevice d : devices) {
                        rootRef.child("settings").child(d.getDeviceId()).child("pin").setValue(pin);
                    }
                    callback.onComplete(true, null);
                }

                @Override
                public void onError(String message) {
                    callback.onComplete(false, message);
                }
            });
        }
    }

    public void sendRemoteLock(String deviceId, SimpleCallback callback) {
        Map<String, Object> cmd = new HashMap<>();
        cmd.put("lock", true);
        cmd.put("lockTime", ServerValue.TIMESTAMP);

        rootRef.child("commands").child(deviceId).updateChildren(cmd)
                .addOnSuccessListener(u -> {
                    Map<String, Object> alert = new HashMap<>();
                    alert.put("type", "REMOTE_LOCK");
                    alert.put("message", "Device locked remotely");
                    alert.put("time", ServerValue.TIMESTAMP);
                    rootRef.child("devices").child(deviceId).child("alerts").push().setValue(alert);
                    callback.onComplete(true, null);
                })
                .addOnFailureListener(e -> callback.onComplete(false, e.getMessage()));
    }

    // ==================== REPORTS & ALERTS ====================

    public void fetchUsageForDate(String deviceId, String date, UsageCallback callback) {
        rootRef.child("devices").child(deviceId).child("apps")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot appsSnap) {
                        Map<String, String> nameMap = new HashMap<>();
                        for (DataSnapshot c : appsSnap.getChildren()) {
                            if (c.getKey() != null) {
                                nameMap.put(c.getKey(), c.getValue(String.class));
                            }
                        }

                        rootRef.child("devices").child(deviceId).child("usage").child(date)
                                .addListenerForSingleValueEvent(new ValueEventListener() {
                                    @Override
                                    public void onDataChange(@NonNull DataSnapshot usageSnap) {
                                        List<UsageReport> list = new ArrayList<>();
                                        for (DataSnapshot u : usageSnap.getChildren()) {
                                            if (u.getKey() == null) continue;
                                            Long mins = u.getValue(Long.class);
                                            if (mins != null && mins > 0) {
                                                String pkg = unsanitizePackageKey(u.getKey());
                                                String appName = nameMap.containsKey(u.getKey())
                                                        ? nameMap.get(u.getKey()) : pkg;
                                                list.add(new UsageReport(pkg, appName, mins));
                                            }
                                        }
                                        Collections.sort(list, (a, b) -> Long.compare(b.getMinutes(), a.getMinutes()));
                                        callback.onLoaded(list);
                                    }

                                    @Override
                                    public void onCancelled(@NonNull DatabaseError error) {
                                        callback.onLoaded(new ArrayList<>());
                                    }
                                });
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        callback.onLoaded(new ArrayList<>());
                    }
                });
    }

    public void fetchWeeklyUsageTotals(String deviceId, List<String> dates, WeeklyUsageCallback callback) {
        rootRef.child("devices").child(deviceId).child("usage")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        Map<String, Long> totals = new HashMap<>();
                        for (String date : dates) {
                            long sum = 0L;
                            DataSnapshot daySnap = snapshot.child(date);
                            for (DataSnapshot app : daySnap.getChildren()) {
                                Long m = app.getValue(Long.class);
                                if (m != null) sum += m;
                            }
                            totals.put(date, sum);
                        }
                        callback.onLoaded(totals);
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        callback.onLoaded(new HashMap<>());
                    }
                });
    }

    public void listenToAlerts(String deviceId, ValueEventListener listener) {
        rootRef.child("devices").child(deviceId).child("alerts").addValueEventListener(listener);
    }

    public void removeAlertsListener(String deviceId, ValueEventListener listener) {
        rootRef.child("devices").child(deviceId).child("alerts").removeEventListener(listener);
    }

    public void dismissAlert(String deviceId, String alertId) {
        rootRef.child("devices").child(deviceId).child("alerts").child(alertId).removeValue();
    }

    public static String unsanitizePackageKey(String key) {
        if (key == null) return "";
        if (key.contains("_dot_")) return key.replace("_dot_", ".");
        if (key.contains(",")) return key.replace(",", ".");
        if (!key.contains(".")) return key.replace("_", ".");
        return key;
    }
}
