package com.example.adminapp.fragments;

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
import com.example.adminapp.activities.DashboardActivity;
import com.example.adminapp.utils.FirebaseHelper;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.ValueEventListener;

// Home tab: 4 quick action buttons + live child status
public class HomeFragment extends Fragment {

    private static final String ARG_ID = "arg_id";
    private static final String ARG_NAME = "arg_name";

    private String deviceId = "";
    private String deviceName = "Child Device";
    private TextView tvChildNameHeader, tvChildStatusBadge, tvCurrentLimitSummary;
    private FirebaseHelper firebaseHelper;
    private ValueEventListener deviceListener;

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

        tvChildNameHeader.setText(deviceName);

        MaterialCardView cardLockNow = view.findViewById(R.id.cardLockNow);
        MaterialCardView cardTimeLimit = view.findViewById(R.id.cardTimeLimit);
        MaterialCardView cardBlockApps = view.findViewById(R.id.cardBlockApps);
        MaterialCardView cardViewReport = view.findViewById(R.id.cardViewReport);

        cardLockNow.setOnClickListener(v -> confirmRemoteLock());
        cardTimeLimit.setOnClickListener(v -> {
            if (getActivity() instanceof DashboardActivity) {
                ((DashboardActivity) getActivity()).openTimeLimitScreen();
            }
        });
        cardBlockApps.setOnClickListener(v -> {
            if (getActivity() instanceof DashboardActivity) {
                ((DashboardActivity) getActivity()).switchTab(R.id.nav_apps);
            }
        });
        cardViewReport.setOnClickListener(v -> {
            if (getActivity() instanceof DashboardActivity) {
                ((DashboardActivity) getActivity()).switchTab(R.id.nav_reports);
            }
        });

        loadSummaryAndStatus();
    }

    private void loadSummaryAndStatus() {
        firebaseHelper.fetchSettings(deviceId, (limitMin, start, end, pin) -> {
            if (!isAdded()) return;
            tvCurrentLimitSummary.setText("Daily Limit: " + limitMin + " min | Sleep: " + start + " - " + end);
        });

        deviceListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded()) return;
                String name = snapshot.child("deviceName").getValue(String.class);
                if (name != null) tvChildNameHeader.setText(name);
                Long lastSeen = snapshot.child("lastSeen").getValue(Long.class);
                boolean online = lastSeen != null && (System.currentTimeMillis() - lastSeen) < 5 * 60 * 1000L;

                tvChildStatusBadge.setText(online ? R.string.status_online : R.string.status_offline);
                tvChildStatusBadge.setBackgroundResource(online ? R.drawable.bg_badge_online : R.drawable.bg_badge_offline);
                tvChildStatusBadge.setTextColor(ContextCompat.getColor(
                        requireContext(), online ? R.color.colorAccent : R.color.colorOfflineGray));
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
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
        super.onDestroyView();
    }
}
