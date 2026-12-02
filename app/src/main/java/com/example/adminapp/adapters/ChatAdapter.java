package com.example.adminapp.adapters;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaPlayer;
import android.util.Base64;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.models.ChatMessage;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.io.FileOutputStream;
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
    private MediaPlayer activePlayer;
    private MaterialButton activeVoiceBtn;

    public void setMessages(List<ChatMessage> list) {
        chatList.clear();
        if (list != null) chatList.addAll(list);
        notifyDataSetChanged();
    }

    public void releasePlayer() {
        if (activePlayer != null) {
            try {
                if (activePlayer.isPlaying()) activePlayer.stop();
                activePlayer.release();
            } catch (Exception ignored) {}
            activePlayer = null;
        }
        if (activeVoiceBtn != null) {
            activeVoiceBtn.setText("▶ Play Voice Note");
            activeVoiceBtn = null;
        }
    }

    @Override
    public int getItemViewType(int position) {
        return chatList.get(position).isOutgoing() ? VIEW_TYPE_OUTGOING : VIEW_TYPE_INCOMING;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == VIEW_TYPE_OUTGOING) {
            return new OutgoingViewHolder(inflater.inflate(R.layout.item_chat_outgoing, parent, false));
        } else {
            return new IncomingViewHolder(inflater.inflate(R.layout.item_chat_incoming, parent, false));
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        ChatMessage msg = chatList.get(position);
        String timeStr = timeFormat.format(new Date(msg.getTimestamp()));

        if (holder instanceof OutgoingViewHolder) {
            OutgoingViewHolder out = (OutgoingViewHolder) holder;
            out.tvTime.setText(timeStr);
            out.tvApp.setText(msg.getApp());
            bindMediaAndText(out.itemView.getContext(), msg, out.tvMessage, out.tvDeletedBadge, out.ivPhoto, out.layoutVoice, out.btnPlayVoice);
        } else if (holder instanceof IncomingViewHolder) {
            IncomingViewHolder in = (IncomingViewHolder) holder;
            in.tvSender.setText(msg.getSender());
            in.tvTime.setText(timeStr);
            in.tvAppBadge.setText(msg.getApp());
            bindMediaAndText(in.itemView.getContext(), msg, in.tvMessage, in.tvDeletedBadge, in.ivPhoto, in.layoutVoice, in.btnPlayVoice);
        }
    }

    private void bindMediaAndText(Context ctx, ChatMessage msg, TextView tvMsg, TextView tvDeleted,
                                  ImageView ivPhoto, LinearLayout layoutVoice, MaterialButton btnPlayVoice) {
        // ১. ডিলিট হওয়া মেসেজ ব্যাজ
        if (msg.isWasDeleted()) {
            tvDeleted.setVisibility(View.VISIBLE);
        } else {
            tvDeleted.setVisibility(View.GONE);
        }

        // ২. ছবি (Image) প্রদর্শন
        if (msg.isImage()) {
            ivPhoto.setVisibility(View.VISIBLE);
            tvMsg.setVisibility(View.GONE);
            layoutVoice.setVisibility(View.GONE);

            try {
                byte[] decoded = Base64.decode(msg.getMediaData(), Base64.DEFAULT);
                final Bitmap bmp = BitmapFactory.decodeByteArray(decoded, 0, decoded.length);
                ivPhoto.setImageBitmap(bmp);
                ivPhoto.setOnClickListener(v -> showFullImageDialog(ctx, bmp));
            } catch (Exception e) {
                ivPhoto.setVisibility(View.GONE);
                tvMsg.setVisibility(View.VISIBLE);
                tvMsg.setText("📷 [Photo failed to load]");
            }
            return;
        }

        // ৩. ভয়েস নোট (Voice Audio) প্রদর্শন
        if (msg.isVoice()) {
            layoutVoice.setVisibility(View.VISIBLE);
            ivPhoto.setVisibility(View.GONE);
            tvMsg.setVisibility(View.GONE);
            btnPlayVoice.setText("▶ Play Voice Note");
            btnPlayVoice.setOnClickListener(v -> playVoiceNote(ctx, msg, btnPlayVoice));
            return;
        }

        // ৪. সাধারণ টেক্সট
        ivPhoto.setVisibility(View.GONE);
        layoutVoice.setVisibility(View.GONE);
        tvMsg.setVisibility(View.VISIBLE);
        tvMsg.setText(msg.getMessage());
    }

    private void showFullImageDialog(Context ctx, Bitmap bmp) {
        if (bmp == null) return;
        Dialog dialog = new Dialog(ctx, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ImageView fullView = new ImageView(ctx);
        fullView.setImageBitmap(bmp);
        fullView.setBackgroundColor(0xFF000000);
        fullView.setOnClickListener(v -> dialog.dismiss());
        dialog.setContentView(fullView);
        dialog.show();
    }

    private void playVoiceNote(Context ctx, ChatMessage msg, MaterialButton btn) {
        if (activeVoiceBtn == btn && activePlayer != null && activePlayer.isPlaying()) {
            releasePlayer();
            return;
        }
        releasePlayer();

        try {
            byte[] audioBytes = Base64.decode(msg.getMediaData(), Base64.DEFAULT);
            File tempFile = new File(ctx.getCacheDir(), "voice_" + msg.getTimestamp() + ".m4a");
            FileOutputStream fos = new FileOutputStream(tempFile);
            fos.write(audioBytes);
            fos.close();

            activePlayer = new MediaPlayer();
            activePlayer.setDataSource(tempFile.getAbsolutePath());
            activePlayer.prepare();
            activePlayer.start();

            activeVoiceBtn = btn;
            btn.setText("⏹ Stop Voice");
            activePlayer.setOnCompletionListener(mp -> releasePlayer());
        } catch (Exception e) {
            Toast.makeText(ctx, "Unable to play voice format on this device", Toast.LENGTH_SHORT).show();
            releasePlayer();
        }
    }

    @Override
    public int getItemCount() {
        return chatList.size();
    }

    static class IncomingViewHolder extends RecyclerView.ViewHolder {
        final TextView tvSender, tvMessage, tvDeletedBadge, tvTime, tvAppBadge;
        final ImageView ivPhoto;
        final LinearLayout layoutVoice;
        final MaterialButton btnPlayVoice;

        IncomingViewHolder(@NonNull View v) {
            super(v);
            tvSender = v.findViewById(R.id.tvChatSender);
            tvMessage = v.findViewById(R.id.tvChatMessage);
            tvDeletedBadge = v.findViewById(R.id.tvDeletedBadgeIn);
            tvTime = v.findViewById(R.id.tvChatTime);
            tvAppBadge = v.findViewById(R.id.tvChatAppBadge);
            ivPhoto = v.findViewById(R.id.ivChatImageIn);
            layoutVoice = v.findViewById(R.id.layoutVoiceIn);
            btnPlayVoice = v.findViewById(R.id.btnPlayVoiceIn);
        }
    }

    static class OutgoingViewHolder extends RecyclerView.ViewHolder {
        final TextView tvMessage, tvDeletedBadge, tvTime, tvApp;
        final ImageView ivPhoto;
        final LinearLayout layoutVoice;
        final MaterialButton btnPlayVoice;

        OutgoingViewHolder(@NonNull View v) {
            super(v);
            tvMessage = v.findViewById(R.id.tvChatMessageOut);
            tvDeletedBadge = v.findViewById(R.id.tvDeletedBadgeOut);
            tvTime = v.findViewById(R.id.tvChatTimeOut);
            tvApp = v.findViewById(R.id.tvChatAppOut);
            ivPhoto = v.findViewById(R.id.ivChatImageOut);
            layoutVoice = v.findViewById(R.id.layoutVoiceOut);
            btnPlayVoice = v.findViewById(R.id.btnPlayVoiceOut);
        }
    }
}