package com.example.adminapp.adapters;

import android.content.Context;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.models.AppInfo;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.switchmaterial.SwitchMaterial;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// Adapter for child installed apps with search + red highlight when blocked
public class AppListAdapter extends RecyclerView.Adapter<AppListAdapter.AppVH> {

    private final List<AppInfo> allApps = new ArrayList<>();
    private final List<AppInfo> filteredApps = new ArrayList<>();
    private String currentQuery = "";

    public void setApps(List<AppInfo> apps) {
        allApps.clear();
        if (apps != null) allApps.addAll(apps);
        filter(currentQuery);
    }

    public void filter(String query) {
        currentQuery = query != null ? query.trim().toLowerCase(Locale.US) : "";
        filteredApps.clear();
        for (AppInfo app : allApps) {
            if (TextUtils.isEmpty(currentQuery)
                    || app.getAppName().toLowerCase(Locale.US).contains(currentQuery)
                    || app.getPackageName().toLowerCase(Locale.US).contains(currentQuery)) {
                filteredApps.add(app);
            }
        }
        notifyDataSetChanged();
    }

    public List<String> getBlockedPackageNames() {
        List<String> blocked = new ArrayList<>();
        for (AppInfo app : allApps) {
            if (app.isBlocked()) blocked.add(app.getPackageName());
        }
        return blocked;
    }

    @NonNull
    @Override
    public AppVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_app_control, parent, false);
        return new AppVH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull AppVH holder, int position) {
        AppInfo app = filteredApps.get(position);
        Context ctx = holder.itemView.getContext();

        String name = app.getAppName();
        holder.tvAppInitial.setText(!TextUtils.isEmpty(name) ? name.substring(0, 1).toUpperCase(Locale.US) : "A");
        holder.tvAppName.setText(name);
        holder.tvPackageName.setText(app.getPackageName());

        // Prevent recycle callback bug
        holder.switchBlock.setOnCheckedChangeListener(null);
        holder.switchBlock.setChecked(app.isBlocked());
        applyCardHighlight(holder.cardAppItem, ctx, app.isBlocked());

        holder.switchBlock.setOnCheckedChangeListener((buttonView, isChecked) -> {
            app.setBlocked(isChecked);
            applyCardHighlight(holder.cardAppItem, ctx, isChecked);
        });
    }

    private void applyCardHighlight(MaterialCardView card, Context ctx, boolean blocked) {
        card.setCardBackgroundColor(ContextCompat.getColor(
                ctx, blocked ? R.color.colorWarningBg : R.color.colorSurface));
    }

    @Override
    public int getItemCount() {
        return filteredApps.size();
    }

    static class AppVH extends RecyclerView.ViewHolder {
        final MaterialCardView cardAppItem;
        final TextView tvAppInitial, tvAppName, tvPackageName;
        final SwitchMaterial switchBlock;

        AppVH(@NonNull View itemView) {
            super(itemView);
            cardAppItem = itemView.findViewById(R.id.cardAppItem);
            tvAppInitial = itemView.findViewById(R.id.tvAppInitial);
            tvAppName = itemView.findViewById(R.id.tvAppName);
            tvPackageName = itemView.findViewById(R.id.tvPackageName);
            switchBlock = itemView.findViewById(R.id.switchBlock);
        }
    }
}
