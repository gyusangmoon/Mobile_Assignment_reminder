package com.knu.deadline;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** ① 홈 화면: 안 본 영상강의 목록, 마감 전 과제 목록. */
public class HomeFragment extends MainActivity.TabFragment {

    private LinearLayout urgentList, unwatchedList;
    private TextView unwatchedCount;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_home, container, false);
        urgentList = v.findViewById(R.id.urgent_list);
        unwatchedList = v.findViewById(R.id.unwatched_list);
        unwatchedCount = v.findViewById(R.id.unwatched_count);

        v.findViewById(R.id.unwatched_card).setOnClickListener(x -> main().selectTab(MainActivity.TAB_LECTURES));
        v.findViewById(R.id.settings).setOnClickListener(this::showSettingsMenu);
        return v;
    }

    @Override
    public void refresh() {
        if (getView() == null) return;
        long now = System.currentTimeMillis();
        List<Task> upcoming = new ArrayList<>();
        for (Task t : AppDb.get(requireContext()).getTasks()) {
            if (!t.completed && t.dueAt > now && Store.isVisible(requireContext(), t)) upcoming.add(t);
        }

        // ⏰ 마감 전인 '과제' 전부 (마감 빠른 순, 영상강의는 위 카드에서 따로 보여 줌)
        List<Task> urgent = new ArrayList<>();
        for (Task t : upcoming) if (!t.isVideo()) urgent.add(t);
        Collections.sort(urgent, (a, b) -> Long.compare(a.dueAt, b.dueAt));
        fillList(urgentList, urgent);

        // 🎬 안 본 영상강의: 목록으로 (숨긴 과목 제외, 마감 지난 것은 맨 아래)
        List<Task> unwatched = new ArrayList<>();
        for (Task t : AppDb.get(requireContext()).getTasks()) {
            if (!t.isVideo() || t.completed || !Store.isVisible(requireContext(), t)) continue;
            unwatched.add(t);
        }
        Collections.sort(unwatched, (a, b) -> {
            boolean pa = a.dueAt <= now, pb = b.dueAt <= now;
            if (pa != pb) return pa ? 1 : -1;
            return Long.compare(a.dueAt, b.dueAt);
        });
        fillList(unwatchedList, unwatched);
        unwatchedCount.setText(unwatched.size() + "개");
    }

    private void fillList(LinearLayout parent, List<Task> tasks) {
        parent.removeAllViews();
        LayoutInflater inf = LayoutInflater.from(parent.getContext());
        for (Task t : tasks) {
            View row = inf.inflate(R.layout.item_home_task, parent, false);
            TextView title = row.findViewById(R.id.title);
            String name = t.title;
            title.setText(t.subject.isEmpty() ? name : name + "  ·  " + t.subject);
            Task.bindDday(row.findViewById(R.id.dday), t);
            row.setOnClickListener(v ->
                    main().selectTab(t.isVideo() ? MainActivity.TAB_LECTURES : MainActivity.TAB_TASKS));
            parent.addView(row);
        }
    }

    private void showSettingsMenu(View anchor) {
        PopupMenu menu = new PopupMenu(requireContext(), anchor);
        menu.inflate(R.menu.main);
        menu.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_courses) {
                startActivity(new Intent(requireContext(), CourseSettingsActivity.class));
            } else if (id == R.id.action_token) {
                startActivity(new Intent(requireContext(), TokenActivity.class));
            }
            return true;
        });
        menu.show();
    }
}
