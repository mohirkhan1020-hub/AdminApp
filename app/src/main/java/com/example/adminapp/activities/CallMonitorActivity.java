package com.example.adminapp.activities;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.adapters.CallLogAdapter;
import com.example.adminapp.models.CallLogItem;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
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

public class CallMonitorActivity extends AppCompatActivity {

    public static final String EXTRA_DEVICE_ID = "extra_device_id";

    private String deviceId = "";
    private String selectedDate = "";

    private SwitchMaterial switchBlockUnknownCalls;
    private TextView tvCallSelectedDate, tvNoCalls;
    private ProgressBar progressCalls;
    private CallLogAdapter adapter;

    private DatabaseReference settingsRef, callsRef;
    private ValueEventListener settingsListener, callsListener;
    private final Calendar calendar = Calendar.getInstance();
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_call_monitor);

        deviceId = getIntent().getStringExtra(EXTRA_DEVICE_ID);
        if (deviceId == null) deviceId = "";

        MaterialToolbar toolbar = findViewById(R.id.toolbarCalls);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> finish());

        switchBlockUnknownCalls = findViewById(R.id.switchBlockUnknownCalls);
        tvCallSelectedDate = findViewById(R.id.tvCallSelectedDate);
        tvNoCalls = findViewById(R.id.tvNoCalls);
        progressCalls = findViewById(R.id.progressCalls);
        MaterialButton btnPickCallDate = findViewById(R.id.btnPickCallDate);
        RecyclerView recyclerCalls = findViewById(R.id.recyclerCalls);

        adapter = new CallLogAdapter();
        recyclerCalls.setLayoutManager(new LinearLayoutManager(this));
        recyclerCalls.setAdapter(adapter);

        settingsRef = FirebaseDatabase.getInstance().getReference("settings")
                .child(deviceId).child("blockUnknownCalls");

        switchBlockUnknownCalls.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (buttonView.isPressed()) {
                settingsRef.setValue(isChecked);
                Toast.makeText(this,
                        isChecked ? "Unknown callers will be blocked" : "Unknown caller blocking disabled",
                        Toast.LENGTH_SHORT).show();
            }
        });

        selectedDate = dateFormat.format(new Date());
        tvCallSelectedDate.setText("Date: " + selectedDate);
        btnPickCallDate.setOnClickListener(v -> showDatePicker());

        listenToSettings();
        loadCallsForDate(selectedDate);
    }

    private void listenToSettings() {
        settingsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Boolean enabled = snapshot.getValue(Boolean.class);
                switchBlockUnknownCalls.setChecked(Boolean.TRUE.equals(enabled));
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        settingsRef.addValueEventListener(settingsListener);
    }

    private void showDatePicker() {
        new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            calendar.set(year, month, dayOfMonth);
            selectedDate = dateFormat.format(calendar.getTime());
            tvCallSelectedDate.setText("Date: " + selectedDate);
            loadCallsForDate(selectedDate);
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void loadCallsForDate(String date) {
        if (callsRef != null && callsListener != null) {
            callsRef.removeEventListener(callsListener);
        }
        progressCalls.setVisibility(View.VISIBLE);
        tvNoCalls.setVisibility(View.GONE);

        callsRef = FirebaseDatabase.getInstance().getReference("devices")
                .child(deviceId).child("callLogs").child(date);

        callsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                progressCalls.setVisibility(View.GONE);
                List<CallLogItem> list = new ArrayList<>();
                for (DataSnapshot c : snapshot.getChildren()) {
                    CallLogItem item = c.getValue(CallLogItem.class);
                    if (item != null) {
                        item.setId(c.getKey());
                        list.add(item);
                    }
                }
                Collections.sort(list, (a, b) -> Long.compare(b.getTimestamp(), a.getTimestamp()));
                tvNoCalls.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
                adapter.setCalls(list);
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                progressCalls.setVisibility(View.GONE);
            }
        };
        callsRef.addValueEventListener(callsListener);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (settingsRef != null && settingsListener != null) settingsRef.removeEventListener(settingsListener);
        if (callsRef != null && callsListener != null) callsRef.removeEventListener(callsListener);
    }
}