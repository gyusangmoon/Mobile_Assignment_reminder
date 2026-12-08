package com.knu.deadline;

import android.content.Intent;
import android.graphics.Paint;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/** 과제 목록(RecyclerView) 어댑터. */
public class TaskAdapter extends RecyclerView.Adapter<TaskAdapter.Holder> {

    public interface Listener {
        /** 한 줄을 길게 눌렀을 때 (삭제) */
        void onLongClick(Task task);
        void onToggleDone(Task task, boolean done);
    }

    private final List<Task> items = new ArrayList<>();
    private final Listener listener;

    public TaskAdapter(Listener listener) {
        this.listener = listener;
    }

    public void setItems(List<Task> list) {
        items.clear();
        items.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_task, parent, false);
        return new Holder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        Task t = items.get(position);
        h.title.setText(t.isVideo() ? "🎬 " + t.title : t.title);
        int flags = h.title.getPaintFlags();
        h.title.setPaintFlags(t.completed ? flags | Paint.STRIKE_THRU_TEXT_FLAG
                : flags & ~Paint.STRIKE_THRU_TEXT_FLAG);
        h.title.setAlpha(t.completed ? 0.5f : 1f);

        if (t.description.isEmpty()) {
            h.desc.setVisibility(View.GONE);
        } else {
            h.desc.setVisibility(View.VISIBLE);
            h.desc.setText(t.description);
        }

        StringBuilder meta = new StringBuilder();
        if (!t.subject.isEmpty()) meta.append(t.subject).append(" · ");
        meta.append("마감 ").append(Format.dateTime(t.dueAt));
        if (t.importance == Task.IMPORTANCE_HIGH) meta.append(" · ★중요");
        h.meta.setText(meta);

        TaskUi.bindDday(h.dday, t);

        // LMS에서 가져온 항목이면 'LMS' 버튼으로 바로 LMS 페이지 열기
        if (t.url == null || t.url.isEmpty()) {
            h.openLms.setVisibility(View.GONE);
        } else {
            h.openLms.setVisibility(View.VISIBLE);
            h.openLms.setOnClickListener(v ->
                    v.getContext().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(t.url))));
        }

        h.check.setOnCheckedChangeListener(null); // 재활용 시 이벤트 방지
        h.check.setChecked(t.completed);
        h.check.setOnCheckedChangeListener((b, checked) -> listener.onToggleDone(t, checked));
        // 줄을 누르면: LMS 항목은 LMS 페이지, 직접 등록한 항목은 체크 토글. 길게 누르면 삭제.
        h.row.setOnClickListener(v -> {
            if (t.url != null && !t.url.isEmpty()) {
                v.getContext().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(t.url)));
            } else {
                h.check.toggle();
            }
        });
        h.row.setOnLongClickListener(v -> {
            listener.onLongClick(t);
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final View row;
        final CheckBox check;
        final TextView title, desc, meta, dday, openLms;

        Holder(View v) {
            super(v);
            row = v.findViewById(R.id.row);
            check = v.findViewById(R.id.check);
            title = v.findViewById(R.id.title);
            desc = v.findViewById(R.id.desc);
            meta = v.findViewById(R.id.meta);
            dday = v.findViewById(R.id.dday);
            openLms = v.findViewById(R.id.open_lms);
        }
    }
}
