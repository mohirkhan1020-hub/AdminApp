package com.example.adminapp.activities;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.adapters.WebLogAdapter;
import com.example.adminapp.models.WebLog;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class WebSafetyActivity extends AppCompatActivity {

    public static final String EXTRA_DEVICE_ID = "extra_device_id";

    private String deviceId = "";
    private SwitchMaterial switchAdultBlock;
    private TextInputEditText etDomainInput;
    private TextView tvBlockedDomainsList;
    private WebLogAdapter webLogAdapter;

    private DatabaseReference settingsRef;
    private DatabaseReference webHistoryRef;
    private ValueEventListener settingsListener;
    private ValueEventListener historyListener;

    private final List<String> currentBlockedDomains = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_web_safety);

        deviceId = getIntent().getStringExtra(EXTRA_DEVICE_ID);
        if (deviceId == null) deviceId = "";

        MaterialToolbar toolbar = findViewById(R.id.toolbarWeb);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> finish());

        switchAdultBlock = findViewById(R.id.switchAdultBlock);
        etDomainInput = findViewById(R.id.etDomainInput);
        tvBlockedDomainsList = findViewById(R.id.tvBlockedDomainsList);
        Button btnAddDomain = findViewById(R.id.btnAddDomain);
        RecyclerView recyclerWebLogs = findViewById(R.id.recyclerWebLogs);

        webLogAdapter = new WebLogAdapter();
        recyclerWebLogs.setLayoutManager(new LinearLayoutManager(this));
        recyclerWebLogs.setAdapter(webLogAdapter);

        settingsRef = FirebaseDatabase.getInstance().getReference("settings").child(deviceId).child("webSafety");

        // ১. অ্যাডাল্ট ব্লকিং সুইচ
        switchAdultBlock.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (buttonView.isPressed()) {
                settingsRef.child("blockAdultSites").setValue(isChecked);
                Toast.makeText(this, isChecked ? "Adult site protection enabled" : "Adult site protection disabled", Toast.LENGTH_SHORT).show();
            }
        });

        // ২. কাস্টম ডোমেন অ্যাড
        btnAddDomain.setOnClickListener(v -> {
            String domain = etDomainInput.getText() != null ? etDomainInput.getText().toString().trim().toLowerCase(Locale.ROOT) : "";
            if (!TextUtils.isEmpty(domain)) {
                domain = domain.replace("https://", "").replace("http://", "").replace("www.", "");
                if (!currentBlockedDomains.contains(domain)) {
                    currentBlockedDomains.add(domain);
                    settingsRef.child("blockedDomains").setValue(currentBlockedDomains);
                    etDomainInput.setText("");
                    Toast.makeText(this, "Domain added to blacklist", Toast.LENGTH_SHORT).show();
                }
            }
        });

        listenToWebSettings();
        listenToWebHistory();
    }

    private void listenToWebSettings() {
        settingsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Boolean adultBlock = snapshot.child("blockAdultSites").getValue(Boolean.class);
                switchAdultBlock.setChecked(adultBlock != null && adultBlock);

                currentBlockedDomains.clear();
                for (DataSnapshot d : snapshot.child("blockedDomains").getChildren()) {
                    Object val = d.getValue();
                    if (val instanceof String) {
                        currentBlockedDomains.add((String) val);
                    }
                }

                if (currentBlockedDomains.isEmpty()) {
                    tvBlockedDomainsList.setText("No custom domains blocked yet.");
                } else {
                    StringBuilder sb = new StringBuilder("Blocked: ");
                    for (int i = 0; i < currentBlockedDomains.size(); i++) {
                        sb.append(currentBlockedDomains.get(i));
                        if (i < currentBlockedDomains.size() - 1) sb.append(", ");
                    }
                    tvBlockedDomainsList.setText(sb.toString());
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        settingsRef.addValueEventListener(settingsListener);
    }

    private void listenToWebHistory() {
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        webHistoryRef = FirebaseDatabase.getInstance().getReference("devices")
                .child(deviceId)
                .child("webHistory")
                .child(today);

        historyListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<WebLog> logs = new ArrayList<>();
                for (DataSnapshot c : snapshot.getChildren()) {
                    WebLog log = c.getValue(WebLog.class);
                    if (log != null) {
                        log.setId(c.getKey());
                        logs.add(log);
                    }
                }
                Collections.sort(logs, (a, b) -> Long.compare(b.getTimestamp(), a.getTimestamp()));
                webLogAdapter.setLogs(logs);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        webHistoryRef.addValueEventListener(historyListener);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (settingsRef != null && settingsListener != null) settingsRef.removeEventListener(settingsListener);
        if (webHistoryRef != null && historyListener != null) webHistoryRef.removeEventListener(historyListener);
    }
}
