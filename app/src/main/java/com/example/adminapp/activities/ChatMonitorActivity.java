package com.example.adminapp.activities;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.adapters.ChatAdapter;
import com.example.adminapp.models.ChatMessage;
import com.google.android.material.appbar.MaterialToolbar;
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

public class ChatMonitorActivity extends AppCompatActivity {

    public static final String EXTRA_DEVICE_ID = "extra_device_id";

    private String deviceId = "";
    private String selectedDate = "";

    private TextView tvSelectedDate, tvNoChats;
    private ProgressBar progressChat;
    private RecyclerView recyclerChats;
    private ChatAdapter chatAdapter;

    private DatabaseReference chatRef;
    private ValueEventListener chatListener;
    private final Calendar calendar = Calendar.getInstance();
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat_monitor);

        deviceId = getIntent().getStringExtra(EXTRA_DEVICE_ID);
        if (deviceId == null) deviceId = "";

        MaterialToolbar toolbar = findViewById(R.id.toolbarChat);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> finish());

        tvSelectedDate = findViewById(R.id.tvSelectedDate);
        tvNoChats = findViewById(R.id.tvNoChats);
        progressChat = findViewById(R.id.progressChat);
        recyclerChats = findViewById(R.id.recyclerChats);
        Button btnPickDate = findViewById(R.id.btnPickDate);

        chatAdapter = new ChatAdapter();
        LinearLayoutManager layoutManager = new LinearLayoutManager(this);
        layoutManager.setStackFromEnd(true); // মেসেঞ্জার স্টাইলে নিচে স্ক্রল থাকবে
        recyclerChats.setLayoutManager(layoutManager);
        recyclerChats.setAdapter(chatAdapter);

        selectedDate = dateFormat.format(new Date());
        updateDateDisplay();

        btnPickDate.setOnClickListener(v -> showDatePicker());

        loadChatsForDate(selectedDate);
    }

    private void updateDateDisplay() {
        tvSelectedDate.setText("Date: " + selectedDate);
    }

    private void showDatePicker() {
        new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            calendar.set(year, month, dayOfMonth);
            selectedDate = dateFormat.format(calendar.getTime());
            updateDateDisplay();
            loadChatsForDate(selectedDate);
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void loadChatsForDate(String date) {
        if (chatRef != null && chatListener != null) {
            chatRef.removeEventListener(chatListener);
        }

        progressChat.setVisibility(View.VISIBLE);
        tvNoChats.setVisibility(View.GONE);

        chatRef = FirebaseDatabase.getInstance().getReference("devices")
                .child(deviceId)
                .child("chats")
                .child(date);

        chatListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                progressChat.setVisibility(View.GONE);
                List<ChatMessage> list = new ArrayList<>();

                for (DataSnapshot c : snapshot.getChildren()) {
                    ChatMessage msg = c.getValue(ChatMessage.class);
                    if (msg != null) {
                        msg.setId(c.getKey());
                        list.add(msg);
                    }
                }

                // টাইমস্ট্যাম্প অনুযায়ী সাজানো
                Collections.sort(list, (a, b) -> Long.compare(a.getTimestamp(), b.getTimestamp()));

                if (list.isEmpty()) {
                    tvNoChats.setVisibility(View.VISIBLE);
                } else {
                    tvNoChats.setVisibility(View.GONE);
                }

                chatAdapter.setMessages(list);
                if (!list.isEmpty()) {
                    recyclerChats.scrollToPosition(list.size() - 1);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                progressChat.setVisibility(View.GONE);
            }
        };

        chatRef.addValueEventListener(chatListener);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (chatRef != null && chatListener != null) {
            chatRef.removeEventListener(chatListener);
        }
    }
}
