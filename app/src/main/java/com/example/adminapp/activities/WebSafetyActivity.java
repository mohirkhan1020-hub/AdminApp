package com.example.adminapp.activities;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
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
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class WebSafetyActivity extends AppCompatActivity {

    public static final String EXTRA_DEVICE_ID = "extra_device_id";

    private String deviceId = "";
    private String selectedDate = "";

    private SwitchMaterial switchAdultBlock;
    private EditText etDomainInput;
    private TextView tvNoDomains, tvWebSelectedDate, tvNoWebLogs;
    private ChipGroup chipGroupBlockedDomains;
    private WebLogAdapter webLogAdapter;

    private DatabaseReference settingsRef, webHistoryRef;
    private ValueEventListener settingsListener, historyListener;

    private final List<String> currentBlockedDomains = new ArrayList<>();
    private final Calendar calendar = Calendar.getInstance();
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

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
        MaterialButton btnAddDomain = findViewById(R.id.btnAddDomain);
        tvNoDomains = findViewById(R.id.tvNoDomains);
        chipGroupBlockedDomains = findViewById(R.id.chipGroupBlockedDomains);
        tvWebSelectedDate = findViewById(R.id.tvWebSelectedDate);
        MaterialButton btnPickWebDate = findViewById(R.id.btnPickWebDate);
        tvNoWebLogs = findViewById(R.id.tvNoWebLogs);
        RecyclerView recyclerWebLogs = findViewById(R.id.recyclerWebLogs);

        webLogAdapter = new WebLogAdapter();
        recyclerWebLogs.setLayoutManager(new LinearLayoutManager(this));
        recyclerWebLogs.setAdapter(webLogAdapter);

        settingsRef = FirebaseDatabase.getInstance().getReference("settings")
                .child(deviceId).child("webSafety");

        switchAdultBlock.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (buttonView.isPressed()) {
                settingsRef.child("blockAdultSites").setValue(isChecked);
                Toast.makeText(this, isChecked ? "Adult site protection enabled" : "Adult site protection disabled", Toast.LENGTH_SHORT).show();
            }
        });

        btnAddDomain.setOnClickListener(v -> {
            String domain = etDomainInput.getText().toString().trim().toLowerCase(Locale.ROOT);
            if (!TextUtils.isEmpty(domain)) {
                domain = domain.replace("https://", "").replace("http://", "").replace("www.", "");
                if (!currentBlockedDomains.contains(domain)) {
                    currentBlockedDomains.add(domain);
                    settingsRef.child("blockedDomains").setValue(currentBlockedDomains);
                    etDomainInput.setText("");
                    Toast.makeText(this, "Domain blocked!", Toast.LENGTH_SHORT).show();
                }
            }
        });

        selectedDate = dateFormat.format(new Date());
        tvWebSelectedDate.setText("Web Logs: " + selectedDate);
        btnPickWebDate.setOnClickListener(v -> showDatePicker());

        listenToWebSettings();
        listenToWebHistory(selectedDate);
    }

    private void showDatePicker() {
        new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            calendar.set(year, month, dayOfMonth);
            selectedDate = dateFormat.format(calendar.getTime());
            tvWebSelectedDate.setText("Web Logs: " + selectedDate);
            listenToWebHistory(selectedDate);
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void listenToWebSettings() {
        settingsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Boolean adultBlock = snapshot.child("blockAdultSites").getValue(Boolean.class);
                switchAdultBlock.setChecked(adultBlock == null || adultBlock);

                currentBlockedDomains.clear();
                for (DataSnapshot d : snapshot.child("blockedDomains").getChildren()) {
                    Object val = d.getValue();
                    if (val instanceof String) currentBlockedDomains.add((String) val);
                }
                renderBlockedChips();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        settingsRef.addValueEventListener(settingsListener);
    }

    private void renderBlockedChips() {
        chipGroupBlockedDomains.removeAllViews();
        tvNoDomains.setVisibility(currentBlockedDomains.isEmpty() ? View.VISIBLE : View.GONE);

        for (final String domain : currentBlockedDomains) {
            Chip chip = new Chip(this);
            chip.setText(domain);
            chip.setCloseIconVisible(true);
            chip.setOnCloseIconClickListener(v -> {
                currentBlockedDomains.remove(domain);
                settingsRef.child("blockedDomains").setValue(currentBlockedDomains);
                Toast.makeText(this, "Unblocked " + domain, Toast.LENGTH_SHORT).show();
            });
            chipGroupBlockedDomains.addView(chip);
        }
    }

    private void listenToWebHistory(String date) {
        if (webHistoryRef != null && historyListener != null) {
            webHistoryRef.removeEventListener(historyListener);
        }
        webHistoryRef = FirebaseDatabase.getInstance().getReference("devices")
                .child(deviceId).child("webHistory").child(date);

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
                tvNoWebLogs.setVisibility(logs.isEmpty() ? View.VISIBLE : View.GONE);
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