package com.knu.deadline;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** ① 홈 화면: 오늘의 일정, 안 본 영상강의 수, 마감 임박 과제. */
public class HomeFragment extends TabFragment {
    private static final int TODAY_MAX = 3;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    private LinearLayout todayList, urgentList;
    private TextView todayEmpty, urgentEmpty, unwatchedCount, unwatchedSub;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_home, container, false);
        todayList = v.findViewById(R.id.today_list);
        urgentList = v.findViewById(R.id.urgent_list);
        todayEmpty = v.findViewById(R.id.today_empty);
        urgentEmpty = v.findViewById(R.id.urgent_empty);
        unwatchedCount = v.findViewById(R.id.unwatched_count);
        unwatchedSub = v.findViewById(R.id.unwatched_sub);

        v.findViewById(R.id.more).setOnClickListener(x -> main().selectTab(MainActivity.TAB_TASKS));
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
            if (!t.completed && t.dueAt > now && Courses.isVisible(requireContext(), t)) upcoming.add(t);
        }
        Collections.sort(upcoming, Task.BY_PRIORITY);

        // 📅 오늘의 일정: 우선순위 상위 3개
        fillList(todayList, upcoming.subList(0, Math.min(TODAY_MAX, upcoming.size())));
        todayEmpty.setVisibility(upcoming.isEmpty() ? View.VISIBLE : View.GONE);

        // ⏰ 마감 임박: 마감까지 2일 이하
        List<Task> urgent = new ArrayList<>();
        for (Task t : upcoming) if (t.dDay() <= 2) urgent.add(t);
        Collections.sort(urgent, (a, b) -> Long.compare(a.dueAt, b.dueAt));
        fillList(urgentList, urgent);
        urgentEmpty.setVisibility(urgent.isEmpty() ? View.VISIBLE : View.GONE);

        // 🎬 안 본 영상강의 (숨긴 과목 제외, 마감 지난 것 포함)
        int unwatched = 0, soon = 0;
        for (Task t : AppDb.get(requireContext()).getTasks()) {
            if (!t.isVideo() || t.completed || !Courses.isVisible(requireContext(), t)) continue;
            unwatched++;
            if (t.dueAt > now && t.dDay() <= 2) soon++;
        }
        unwatchedCount.setText(unwatched + "개");
        unwatchedSub.setText(unwatched == 0 ? "모든 강의를 시청했어요 🎉"
                : soon > 0 ? "그중 " + soon + "개는 2일 안에 마감돼요" : "강의 탭에서 확인하기 ›");
    }

    private void fillList(LinearLayout parent, List<Task> tasks) {
        parent.removeAllViews();
        LayoutInflater inf = LayoutInflater.from(parent.getContext());
        for (Task t : tasks) {
            View row = inf.inflate(R.layout.item_home_task, parent, false);
            TextView title = row.findViewById(R.id.title);
            String name = (t.isVideo() ? "🎬 " : "") + t.title;
            title.setText(t.subject.isEmpty() ? name : name + "  ·  " + t.subject);
            TaskUi.bindDday(row.findViewById(R.id.dday), t);
            row.setOnClickListener(v -> startActivity(new Intent(requireContext(), TaskDetailActivity.class)
                    .putExtra(TaskDetailActivity.EXTRA_TASK_ID, t.id)));
            parent.addView(row);
        }
    }

    private void showSettingsMenu(View anchor) {
        PopupMenu menu = new PopupMenu(requireContext(), anchor);
        menu.inflate(R.menu.main);
        Menu m = menu.getMenu();
        m.findItem(R.id.action_refresh).setVisible(Store.getToken(requireContext()) != null);
        menu.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_courses) {
                startActivity(new Intent(requireContext(), CourseSettingsActivity.class));
            } else if (id == R.id.action_token) {
                startActivity(new Intent(requireContext(), TokenActivity.class));
            } else if (id == R.id.action_refresh) {
                syncCanvas();
            }
            return true;
        });
        menu.show();
    }

    /** (선택 기능) Canvas LMS에서 과제 가져오기 */
    private void syncCanvas() {
        Toast.makeText(requireContext(), "LMS에서 가져오는 중…", Toast.LENGTH_SHORT).show();
        android.content.Context app = requireContext().getApplicationContext();
        io.execute(() -> {
            String msg;
            try {
                int added = SyncWorker.sync(app);
                msg = added > 0 ? "새 과제 " + added + "개를 가져왔습니다" : "새로 가져올 과제가 없습니다";
            } catch (CanvasClient.AuthException e) {
                msg = "토큰이 만료되었거나 잘못되었습니다. 다시 연동해 주세요.";
            } catch (Exception e) {
                msg = "가져오기 실패: " + (e.getMessage() != null ? e.getMessage() : "네트워크 오류");
            }
            final String text = msg;
            ui.post(() -> {
                Toast.makeText(app, text, Toast.LENGTH_LONG).show();
                if (getView() != null && !isHidden()) refresh();
            });
        });
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        io.shutdown();
    }
}
