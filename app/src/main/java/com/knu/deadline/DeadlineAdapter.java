package com.knu.deadline;

import android.content.Intent;
import android.graphics.Paint;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class DeadlineAdapter extends RecyclerView.Adapter<DeadlineAdapter.Holder> {
    private final List<DeadlineItem> items = new ArrayList<>();

    public void setItems(List<DeadlineItem> list) {
        items.clear();
        items.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_deadline, parent, false);
        return new Holder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        DeadlineItem item = items.get(position);
        long now = System.currentTimeMillis();
        long left = item.dueAt - now;

        h.course.setText(item.typeLabel() + (item.course.isEmpty() ? "" : " · " + item.course));
        h.title.setText(item.title);
        h.due.setText("마감 " + Format.dateTime(item.dueAt));

        int color;
        String remain;
        if (item.completed) {
            color = R.color.muted;
            remain = "완료";
        } else if (left <= 0) {
            color = R.color.muted;
            remain = "마감됨";
        } else {
            color = left < 24 * 3600_000L ? R.color.urgent
                    : left < 3 * 24 * 3600_000L ? R.color.soon : R.color.normal;
            remain = Format.remaining(item.dueAt, now) + " 남음";
        }
        int c = ContextCompat.getColor(h.itemView.getContext(), color);
        h.bar.setBackgroundColor(c);
        h.remain.setTextColor(c);
        h.remain.setText(remain);

        int flags = h.title.getPaintFlags();
        h.title.setPaintFlags(item.completed ? flags | Paint.STRIKE_THRU_TEXT_FLAG
                : flags & ~Paint.STRIKE_THRU_TEXT_FLAG);

        h.itemView.setOnClickListener(v -> {
            if (!item.url.isEmpty()) {
                v.getContext().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(item.url)));
            }
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final View bar;
        final TextView course, title, due, remain;

        Holder(View v) {
            super(v);
            bar = v.findViewById(R.id.bar);
            course = v.findViewById(R.id.course);
            title = v.findViewById(R.id.title);
            due = v.findViewById(R.id.due);
            remain = v.findViewById(R.id.remain);
        }
    }
}
