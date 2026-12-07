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

import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** ① 홈 화면: 오늘의 일정, 오늘 집중 시간, 타이머 바로 실행, 마감 임박 과제. */
public class HomeFragment extends TabFragment {
    private static final int TODAY_MAX = 3;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    private LinearLayout todayList, urgentList;
    private TextView todayEmpty, urgentEmpty, todayFocus, timerStatus;
    private BarChartView miniChart;
    private MaterialButton startTimer;

    /** 타이머가 돌고 있으면 1초마다 '진행 중' 문구 갱신 */
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (getView() == null || isHidden()) return;
            if (bindTimerStatus()) ui.postDelayed(this, 1000);
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_home, container, false);
        todayList = v.findViewById(R.id.today_list);
        urgentList = v.findViewById(R.id.urgent_list);
        todayEmpty = v.findViewById(R.id.today_empty);
        urgentEmpty = v.findViewById(R.id.urgent_empty);
        todayFocus = v.findViewById(R.id.today_focus);
        timerStatus = v.findViewById(R.id.timer_status);
        miniChart = v.findViewById(R.id.mini_chart);
        startTimer = v.findViewById(R.id.start_timer);

        v.findViewById(R.id.more).setOnClickListener(x -> main().selectTab(MainActivity.TAB_TASKS));
        startTimer.setOnClickListener(x -> main().openTimer(-1, true));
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

        // ⏱ 오늘의 집중 시간 + 최근 5일 미니 그래프
        AppDb db = AppDb.get(requireContext());
        long today = Format.startOfDay(now);
        todayFocus.setText(Format.duration(db.focusMs(today, Format.addDays(today, 1))));
        float[] last5 = new float[5];
        for (int i = 0; i < 5; i++) {
            long day = Format.addDays(today, i - 4);
            last5[i] = db.focusMs(day, Format.addDays(day, 1)) / (float) Format.MINUTE;
        }
        miniChart.setData(last5, null, 4);

        ui.removeCallbacks(tick);
        if (bindTimerStatus()) ui.postDelayed(tick, 1000);
    }

    /** 진행 중 타이머 표시. 계속 갱신이 필요하면 true. */
    private boolean bindTimerStatus() {
        TimerState s = TimerState.load(requireContext());
        String mode = s.isFocus() ? "집중" : "휴식";
        if (s.running) {
            timerStatus.setText("● " + mode + " 진행 중 · " + Format.clock(s.remaining()) + " 남음");
            timerStatus.setVisibility(View.VISIBLE);
            startTimer.setText("타이머 보기");
            if (s.remaining() <= 0) { // 끝났으면 정리
                TimerState.checkFinished(requireContext());
                refresh();
                return false;
            }
            return true;
        }
        if (!s.isFresh()) {
            timerStatus.setText("⏸ " + mode + " 일시정지 · " + Format.clock(s.remaining()) + " 남음");
            timerStatus.setVisibility(View.VISIBLE);
        } else if (!s.isFocus()) {
            timerStatus.setText("☕ 휴식 시간이에요 (" + Store.breakMinutes(requireContext()) + "분)");
            timerStatus.setVisibility(View.VISIBLE);
        } else {
            timerStatus.setVisibility(View.GONE);
        }
        startTimer.setText(R.string.home_start_timer);
        return false;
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
            } else if (id == R.id.action_focus_length) {
                TimerDialogs.chooseFocus(requireContext(), this::refresh);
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
    public void onPause() {
        super.onPause();
        ui.removeCallbacks(tick);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        io.shutdown();
    }
}
