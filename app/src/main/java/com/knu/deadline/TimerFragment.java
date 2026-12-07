package com.knu.deadline;

import android.os.Bundle;
import android.os.CountDownTimer;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.CircularProgressIndicator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** ④ 집중 타이머 화면: 25분 집중 / 5분 휴식, 시작·일시정지·초기화, 오늘 집중 횟수. */
public class TimerFragment extends TabFragment {
    private CircularProgressIndicator progress;
    private TextView time, mode, task, breakValue, count;
    private MaterialButton start;
    private CountDownTimer countDown;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_timer, container, false);
        progress = v.findViewById(R.id.progress);
        time = v.findViewById(R.id.time);
        mode = v.findViewById(R.id.mode);
        task = v.findViewById(R.id.task);
        breakValue = v.findViewById(R.id.break_value);
        count = v.findViewById(R.id.count);
        start = v.findViewById(R.id.start);

        start.setOnClickListener(x -> {
            TimerState s = TimerState.load(requireContext());
            if (s.running) TimerState.pause(requireContext());
            else TimerState.start(requireContext());
            refresh();
        });
        v.findViewById(R.id.reset).setOnClickListener(x -> {
            TimerState.reset(requireContext());
            refresh();
        });
        task.setOnClickListener(x -> chooseTask());
        v.findViewById(R.id.settings).setOnClickListener(x ->
                TimerDialogs.chooseFocus(requireContext(), this::refresh));
        v.findViewById(R.id.break_row).setOnClickListener(x ->
                TimerDialogs.chooseBreak(requireContext(), this::refresh));
        return v;
    }

    @Override
    public void refresh() {
        if (getView() == null) return;
        TimerState.checkFinished(requireContext());
        TimerState s = TimerState.load(requireContext());
        stopCountDown();

        mode.setText(s.isFocus() ? R.string.timer_focus : R.string.timer_break);
        progress.setIndicatorColor(requireContext().getColor(s.isFocus() ? R.color.knu_blue : R.color.normal));
        showRemaining(s.remaining(), s.total(requireContext()));

        if (s.running) {
            start.setText(R.string.timer_pause);
            start.setIconResource(R.drawable.ic_pause);
            startCountDown(s.endAt, s.total(requireContext()));
        } else {
            start.setText(s.isFresh() ? R.string.timer_start : R.string.timer_resume);
            start.setIconResource(R.drawable.ic_play);
        }

        Task t = s.taskId >= 0 ? AppDb.get(requireContext()).getTask(s.taskId) : null;
        if (s.taskId >= 0 && t == null) TimerState.setTask(requireContext(), -1); // 삭제된 과제
        task.setText(t == null ? getString(R.string.timer_no_task) : "📘 " + t.title);

        breakValue.setText(Store.breakMinutes(requireContext()) + "분");
        long today = Format.startOfDay(System.currentTimeMillis());
        count.setText(AppDb.get(requireContext())
                .completedSessionCount(today, Format.addDays(today, 1)) + "회");
    }

    private void showRemaining(long remaining, long total) {
        time.setText(Format.clock(remaining));
        progress.setProgress(total <= 0 ? 0 : (int) (1000 * remaining / total));
    }

    /** 화면 표시용 CountDownTimer. 실제 종료 처리는 TimerState(알람)와 함께 한다. */
    private void startCountDown(long endAt, long total) {
        long left = endAt - System.currentTimeMillis();
        countDown = new CountDownTimer(Math.max(0, left), 200) {
            @Override
            public void onTick(long millisUntilFinished) {
                showRemaining(Math.max(0, endAt - System.currentTimeMillis()), total);
            }

            @Override
            public void onFinish() {
                countDown = null;
                if (getView() == null) return;
                showRemaining(0, total);
                int result = TimerState.checkFinished(requireContext());
                if (result == TimerState.FOCUS_DONE) {
                    Toast.makeText(requireContext(), "집중 완료! 🎉 " + Store.breakMinutes(requireContext())
                            + "분 휴식을 시작해 보세요", Toast.LENGTH_LONG).show();
                } else if (result == TimerState.BREAK_DONE) {
                    Toast.makeText(requireContext(), "휴식 끝! 다시 집중해 볼까요?", Toast.LENGTH_LONG).show();
                }
                refresh();
            }
        }.start();
    }

    private void stopCountDown() {
        if (countDown != null) {
            countDown.cancel();
            countDown = null;
        }
    }

    /** 집중할 과제 고르기 (미완료 과제 중에서). */
    private void chooseTask() {
        List<Task> tasks = new ArrayList<>();
        for (Task t : AppDb.get(requireContext()).getTasks()) {
            if (!t.completed && Courses.isVisible(requireContext(), t)) tasks.add(t);
        }
        Collections.sort(tasks, Task.BY_PRIORITY);

        String[] labels = new String[tasks.size() + 1];
        labels[0] = "선택 안 함";
        for (int i = 0; i < tasks.size(); i++) {
            Task t = tasks.get(i);
            labels[i + 1] = (t.isVideo() ? "🎬 " : "") + t.title + "  (" + Format.dDay(t.dueAt) + ")";
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("집중할 과제")
                .setItems(labels, (d, which) -> {
                    TimerState.setTask(requireContext(), which == 0 ? -1 : tasks.get(which - 1).id);
                    refresh();
                })
                .show();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (hidden) stopCountDown();
    }

    @Override
    public void onPause() {
        super.onPause();
        stopCountDown();
    }
}
