package com.smarteye.wifi.demo;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import com.smarteye.wifi.model.WifiScanResult;

import java.util.ArrayList;
import java.util.List;

/**
 * 扫描结果列表适配器（纯原生 BaseAdapter + ViewHolder）。
 */
public class WifiScanAdapter extends BaseAdapter {

    private final LayoutInflater inflater;
    private final List<WifiScanResult> items = new ArrayList<>();

    public WifiScanAdapter(Context context) {
        this.inflater = LayoutInflater.from(context);
    }

    public void setItems(List<WifiScanResult> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return items.size();
    }

    @Override
    public WifiScanResult getItem(int position) {
        return items.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ViewHolder holder;
        if (convertView == null) {
            convertView = inflater.inflate(R.layout.item_wifi_scan, parent, false);
            holder = new ViewHolder();
            holder.tvSsid = convertView.findViewById(R.id.tvItemSsid);
            holder.tvConnected = convertView.findViewById(R.id.tvItemConnected);
            holder.tvMeta = convertView.findViewById(R.id.tvItemMeta);
            holder.tvBadge = convertView.findViewById(R.id.tvItemBadge);
            holder.tvSignal = convertView.findViewById(R.id.tvItemSignal);
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        WifiScanResult item = items.get(position);
        holder.tvSsid.setText(item.getSsid());
        holder.tvConnected.setVisibility(item.isConnected() ? View.VISIBLE : View.GONE);

        String band = item.is5GHz() ? "5G" : (item.is24GHz() ? "2.4G" : item.getFrequency() + "MHz");
        holder.tvMeta.setText(item.getBssid() + "  ·  " + band + " (" + item.getFrequency() + "MHz)");
        holder.tvBadge.setText(item.getSecurityType().name());
        holder.tvSignal.setText(item.getRssi() + " dBm  (" + buildBars(item.getSignalLevel()) + ")");
        return convertView;
    }

    private String buildBars(int level) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            sb.append(i < level ? "█" : "░");
        }
        return sb.toString();
    }

    private static final class ViewHolder {
        TextView tvSsid;
        TextView tvConnected;
        TextView tvMeta;
        TextView tvBadge;
        TextView tvSignal;
    }
}
