package com.example.adminapp.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.models.ChatMessage;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ChatAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int VIEW_TYPE_INCOMING = 1;
    private static final int VIEW_TYPE_OUTGOING = 2;

    private final List<ChatMessage> chatList = new ArrayList<>();
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("hh:mm a", Locale.getDefault());

    public void setMessages(List<ChatMessage> list) {
        chatList.clear();
        if (list != null) {
            chatList.addAll(list);
        }
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        ChatMessage msg = chatList.get(position);
        return msg.isOutgoing() ? VIEW_TYPE_OUTGOING : VIEW_TYPE_INCOMING;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == VIEW_TYPE_OUTGOING) {
            View v = inflater.inflate(R.layout.item_chat_outgoing, parent, false);
            return new OutgoingViewHolder(v);
        } else {
            View v = inflater.inflate(R.layout.item_chat_incoming, parent, false);
            return new IncomingViewHolder(v);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        ChatMessage msg = chatList.get(position);
        String timeStr = timeFormat.format(new Date(msg.getTimestamp()));

        if (holder instanceof OutgoingViewHolder) {
            OutgoingViewHolder outHolder = (OutgoingViewHolder) holder;
            outHolder.tvMessage.setText(msg.getMessage());
            outHolder.tvTime.setText(timeStr);
            outHolder.tvApp.setText(msg.getApp());
        } else if (holder instanceof IncomingViewHolder) {
            IncomingViewHolder inHolder = (IncomingViewHolder) holder;
            inHolder.tvSender.setText(msg.getSender());
            
            // অ্যান্টি-ডিলিট মেসেজ চিহ্নিত করা
            if (msg.isWasDeleted()) {
                inHolder.tvMessage.setText("⚠️ [DELETED BY SENDER]\n" + msg.getMessage());
                inHolder.tvMessage.setTextColor(0xFFEF4444); // লাল সতর্কবার্তা
            } else {
                inHolder.tvMessage.setText(msg.getMessage());
                inHolder.tvMessage.setTextColor(0xFFFFFFFF);
            }
            
            inHolder.tvTime.setText(timeStr);
            inHolder.tvAppBadge.setText(msg.getApp());
        }
    }

    @Override
    public int getItemCount() {
        return chatList.size();
    }

    static class IncomingViewHolder extends RecyclerView.ViewHolder {
        final TextView tvSender, tvMessage, tvTime, tvAppBadge;
        IncomingViewHolder(@NonNull View v) {
            super(v);
            tvSender = v.findViewById(R.id.tvChatSender);
            tvMessage = v.findViewById(R.id.tvChatMessage);
            tvTime = v.findViewById(R.id.tvChatTime);
            tvAppBadge = v.findViewById(R.id.tvChatAppBadge);
        }
    }

    static class OutgoingViewHolder extends RecyclerView.ViewHolder {
        final TextView tvMessage, tvTime, tvApp;
        OutgoingViewHolder(@NonNull View v) {
            super(v);
            tvMessage = v.findViewById(R.id.tvChatMessageOut);
            tvTime = v.findViewById(R.id.tvChatTimeOut);
            tvApp = v.findViewById(R.id.tvChatAppOut);
        }
    }
}