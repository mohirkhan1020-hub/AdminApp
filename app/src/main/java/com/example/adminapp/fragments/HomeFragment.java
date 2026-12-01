package com.example.adminapp.fragments;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.adminapp.R;
import com.example.adminapp.activities.ChatMonitorActivity;
import com.example.adminapp.activities.DashboardActivity;
import com.example.adminapp.activities.LocationMapActivity;
import com.example.adminapp.activities.WebSafetyActivity;
import com.example.adminapp.models.UnlockRequest;
import com.example.adminapp.utils.FirebaseHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.ValueEventListener;

public class HomeFragment extends Fragment {

    private static final String ARG_ID = "arg_id";
    private static final String ARG_NAME = "arg_name";

    private String deviceId = "";
    private String deviceName = "Child Device";
    private TextView tvChildNameHeader, tvChildStatusBadge, tvCurrentLimitSummary, tvTelemetryStatus, tvRequestTitle;
    private MaterialCardView cardTimeRequest;
    private FirebaseHelper firebaseHelper;
    private ValueEventListener deviceListener, requestListener;
    private UnlockRequest pendingRequest = null;

    public static HomeFragment newInstance(String deviceId, String deviceName) {
        HomeFragment f = new HomeFragment();
        Bundle b = new Bundle();
        b.putString(ARG_ID, deviceId);
        b.putString(ARG_NAME, deviceName);
        f.setArguments(b);
        return f;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (getArguments() != null) {
            deviceId = getArguments().getString(ARG_ID, "");
            deviceName = getArguments().getString(ARG_NAME, "Child Device");
        }

        firebaseHelper = new FirebaseHelper(requireContext());
        tvChildNameHeader = view.findViewById(R.id.tvChildNameHeader);
        tvChildStatusBadge = view.findViewById(R.id.tvChildStatusBadge);
        tvCurrentLimitSummary = view.findViewById(R.id.tvCurrentLimitSummary);
        tvTelemetryStatus = view.findViewById(R.id.tvTelemetryStatus);
        cardTimeRequest = view.findViewById(R.id.cardTimeRequest);
        tvRequestTitle = view.findViewById(R.id.tvRequestTitle);
        MaterialButton btnApproveRequest = view.findViewById(R.id.btnApproveRequest);
        MaterialButton btnRejectRequest = view.findViewById(R.id.btnRejectRequest);

        tvChildNameHeader.setText(deviceName);

        MaterialCardView cardLockNow = view.findViewById(R.id.cardLockNow);
        MaterialCardView cardTimeLimit = view.findViewById(R.id.cardTimeLimit);
        MaterialCardView cardBlockApps = view.findViewById(R.id.cardBlockApps);
        MaterialCardView cardViewReport = view.findViewById(R.id.cardViewReport);
        MaterialCardView cardRingSiren = view.findViewById(R.id.cardRingSiren);
        MaterialCardView cardLiveLocation = view.findViewById(R.id.cardLiveLocation);

        cardLockNow.setOnClickListener(v -> confirmRemoteLock());
        cardTimeLimit.setOnClickListener(v -> {
            if (getActivity() instanceof DashboardActivity) ((DashboardActivity) getActivity()).openTimeLimitScreen();
        });
        cardBlockApps.setOnClickListener(v -> {
            if (getActivity() instanceof DashboardActivity) ((DashboardActivity) getActivity()).switchTab(R.id.nav_apps);
        });
        cardViewReport.setOnClickListener(v -> {
            if (getActivity() instanceof DashboardActivity) ((DashboardActivity) getActivity()).switchTab(R.id.nav_reports);
        });

        cardRingSiren.setOnClickListener(v ->
                firebaseHelper.sendRemoteSiren(deviceId, (ok, msg) -> {
                    if (isAdded()) {
                        Toast.makeText(requireContext(),
                                ok ? getString(R.string.msg_siren_sent) : msg, Toast.LENGTH_SHORT).show();
                    }
                }));

        cardLiveLocation.setOnClickListener(v -> {
            Intent intent = new Intent(requireContext(), LocationMapActivity.class);
            intent.putExtra(DashboardActivity.EXTRA_DEVICE_ID, deviceId);
            intent.putExtra(DashboardActivity.EXTRA_DEVICE_NAME, deviceName);
            startActivity(intent);
        });

        // ডাইনামিক আইডি লুকআপ: চ্যাট মনিটর ও ওয়েব সেফটি (XML-এ আইডি না থাকলেও বিল্ড এরর হবে না)
        int chatCardId = getResources().getIdentifier("cardChatMonitor", "id", requireContext().getPackageName());
        if (chatCardId != 0) {
            View cardChat = view.findViewById(chatCardId);
            if (cardChat != null) {
                cardChat.setOnClickListener(v -> openChatMonitor());
            }
        }

        int webCardId = getResources().getIdentifier("cardWebSafety", "id", requireContext().getPackageName());
        if (webCardId != 0) {
            View cardWeb = view.findViewById(webCardId);
            if (cardWeb != null) {
                cardWeb.setOnClickListener(v -> openWebSafety());
            }
        }

        btnApproveRequest.setOnClickListener(v -> handlePendingRequest(true));
        btnRejectRequest.setOnClickListener(v -> handlePendingRequest(false));

        loadSummaryAndStatus();
        listenForPendingRequests();
    }

    // বাচ্চার সম্পূর্ণ চ্যাট স্ক্রিন ওপেন করার মেথড
    public void openChatMonitor() {
        if (!isAdded() || getContext() == null) return;
        Intent chatIntent = new Intent(requireContext(), ChatMonitorActivity.class);
        chatIntent.putExtra(ChatMonitorActivity.EXTRA_DEVICE_ID, deviceId);
        startActivity(chatIntent);
    }

    // ওয়েব সেফটি ও হিস্ট্রি স্ক্রিন ওপেন করার মেথড
    public void openWebSafety() {
        if (!isAdded() || getContext() == null) return;
        Intent webIntent = new Intent(requireContext(), WebSafetyActivity.class);
        webIntent.putExtra(WebSafetyActivity.EXTRA_DEVICE_ID, deviceId);
        startActivity(webIntent);
    }

    private void handlePendingRequest(boolean approve) {
        if (pendingRequest == null) return;
        firebaseHelper.respondToTimeRequest(deviceId, pendingRequest.getRequestId(), approve, (ok, msg) -> {
            if (isAdded() && ok) {
                Toast.makeText(requireContext(),
                        approve ? R.string.msg_request_approved : R.string.msg_request_rejected,
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void listenForPendingRequests() {
        requestListener = new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded()) return;
                UnlockRequest found = null;
                for (DataSnapshot c : snapshot.getChildren()) {
                    UnlockRequest r = c.getValue(UnlockRequest.class);
                    if (r != null && "PENDING".equals(r.getStatus())) {
                        r.setRequestId(c.getKey());
                        found = r;
                    }
                }
                pendingRequest = found;
                if (found != null) {
                    cardTimeRequest.setVisibility(View.VISIBLE);
                    tvRequestTitle.setText(getString(R.string.request_pending_title, found.getAppName()));
                } else {
                    cardTimeRequest.setVisibility(View.GONE);
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        firebaseHelper.listenToTimeRequests(deviceId, requestListener);
    }

    private void loadSummaryAndStatus() {
        firebaseHelper.fetchSettings(deviceId, (limitMin, start, end, pin) -> {
            if (!isAdded()) return;
            tvCurrentLimitSummary.setText("Daily Limit: " + limitMin + " min | Sleep: " + start + " - " + end);
        });

        deviceListener = new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded()) return;
                String name = snapshot.child("deviceName").getValue(String.class);
                if (name != null) {
                    deviceName = name;
                    tvChildNameHeader.setText(name);
                }
                Long lastSeen = snapshot.child("lastSeen").getValue(Long.class);
                boolean online = lastSeen != null && (System.currentTimeMillis() - lastSeen) < 5 * 60 * 1000L;

                tvChildStatusBadge.setText(online ? R.string.status_online : R.string.status_offline);
                tvChildStatusBadge.setBackgroundResource(online ? R.drawable.bg_badge_online : R.drawable.bg_badge_offline);
                tvChildStatusBadge.setTextColor(ContextCompat.getColor(
                        requireContext(), online ? R.color.colorAccent : R.color.colorOfflineGray));

                DataSnapshot tel = snapshot.child("telemetry");
                if (tel.exists()) {
                    Object batObj = tel.child("battery").getValue();
                    int bat = batObj instanceof Number ? ((Number) batObj).intValue() : -1;
                    boolean charging = Boolean.TRUE.equals(tel.child("charging").getValue(Boolean.class));
                    String net = tel.child("network").getValue(String.class);
                    if (bat >= 0) {
                        tvTelemetryStatus.setText(getString(R.string.telemetry_format,
                                bat, charging ? "⚡" : "", net != null ? net : "Online"));
                    }
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        firebaseHelper.listenToDevice(deviceId, deviceListener);
    }

    private void confirmRemoteLock() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.confirm_lock_title)
                .setMessage(getString(R.string.confirm_lock_msg, deviceName))
                .setPositiveButton(android.R.string.ok, (d, w) ->
                        firebaseHelper.sendRemoteLock(deviceId, (ok, msg) -> {
                            if (isAdded()) {
                                Toast.makeText(requireContext(),
                                        ok ? getString(R.string.msg_lock_sent) : msg,
                                        Toast.LENGTH_SHORT).show();
                            }
                        }))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    @Override
    public void onDestroyView() {
        if (deviceListener != null) {
            firebaseHelper.removeDeviceListener(deviceId, deviceListener);
            deviceListener = null;
        }
        if (requestListener != null) {
            firebaseHelper.removeTimeRequestsListener(deviceId, requestListener);
            requestListener = null;
        }
        super.onDestroyView();
    }
}