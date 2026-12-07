package com.knu.deadline;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** 과제 상세: 정보 확인, 수정·삭제, 완료 처리, '집중 시작'으로 타이머 바로 실행. */
public class TaskDetailActivity extends AppCompatActivity {
    public static final String EXTRA_TASK_ID = "task_id";

    private long taskId;
    private Task task;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_task_detail);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        taskId = getIntent().getLongExtra(EXTRA_TASK_ID, -1);

        findViewById(R.id.start_focus).setOnClickListener(v -> {
            startActivity(new Intent(this, MainActivity.class)
                    .putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_TIMER)
                    .putExtra(MainActivity.EXTRA_TASK_ID, taskId)
                    .putExtra(MainActivity.EXTRA_AUTO_START, true)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            finish();
        });
        findViewById(R.id.toggle_done).setOnClickListener(v -> {
            boolean done = !task.completed;
            AppDb.get(this).setCompleted(taskId, done);
            ReminderScheduler.reschedule(this);
            Toast.makeText(this, task.isVideo()
                            ? (done ? "시청 완료로 표시했습니다 🎉" : "안 본 강의로 되돌렸습니다")
                            : (done ? "완료 처리했습니다 🎉" : "진행 중으로 되돌렸습니다"),
                    Toast.LENGTH_SHORT).show();
            render();
        });
        findViewById(R.id.open_lms).setOnClickListener(v ->
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(task.url))));
    }

    @Override
    protected void onResume() {
        super.onResume();
        render(); // 수정 화면에서 돌아오면 다시 그림
    }

    private void render() {
        task = AppDb.get(this).getTask(taskId);
        if (task == null) {
            Toast.makeText(this, "삭제된 과제입니다", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        ((TextView) findViewById(R.id.subject)).setText(task.subject.isEmpty() ? "과목 없음" : task.subject);
        ((TextView) findViewById(R.id.title)).setText(task.title);
        TaskUi.bindDday(findViewById(R.id.dday), task);

        LinearLayout info = findViewById(R.id.info);
        info.removeAllViews();
        long now = System.currentTimeMillis();
        addRow(info, "종류", (task.isVideo() ? "영상강의" : "과제") + " · "
                + Courses.categoryName(Courses.category(this, task.subject)));
        addRow(info, "마감일", Format.fullDate(task.dueAt) + " " + Format.time(task.dueAt));
        addRow(info, "남은 기간", task.completed ? "완료한 과제"
                : task.dueAt <= now ? "마감 지남" : Format.remaining(task.dueAt, now) + " 남음");
        addRow(info, "중요도", task.importanceLabel());
        addRow(info, "예상 소요시간", task.estimatedMinutes > 0
                ? Format.duration(task.estimatedMinutes * Format.MINUTE) : "-");
        addRow(info, "누적 집중 시간", Format.duration(AppDb.get(this).focusMsForTask(task.id)));
        String doneLabel = task.isVideo() ? "시청 완료" : "완료";
        addRow(info, "상태", task.completed
                ? doneLabel + " (" + Format.dateTime(task.completedAt) + ")"
                : (task.isVideo() ? "안 봄" : "진행 중"));

        TextView desc = findViewById(R.id.desc);
        desc.setText(task.description.isEmpty() ? "설명이 없습니다." : task.description);

        findViewById(R.id.open_lms).setVisibility(task.url.isEmpty() ? View.GONE : View.VISIBLE);
        MaterialButton toggle = findViewById(R.id.toggle_done);
        if (task.isVideo()) {
            toggle.setText(task.completed ? R.string.detail_mark_unwatched : R.string.detail_mark_watched);
        } else {
            toggle.setText(task.completed ? R.string.detail_mark_undone : R.string.detail_mark_done);
        }
        findViewById(R.id.start_focus).setEnabled(!task.completed);
    }

    private void addRow(LinearLayout parent, String label, String value) {
        View row = LayoutInflater.from(this).inflate(R.layout.item_info_row, parent, false);
        ((TextView) row.findViewById(R.id.label)).setText(label);
        ((TextView) row.findViewById(R.id.value)).setText(value);
        parent.addView(row);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.detail, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.action_edit) {
            startActivity(new Intent(this, TaskEditActivity.class)
                    .putExtra(TaskEditActivity.EXTRA_TASK_ID, taskId));
            return true;
        } else if (item.getItemId() == R.id.action_delete) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("과제 삭제")
                    .setMessage("'" + task.title + "' 과제를 삭제할까요?\n집중 기록은 통계에 그대로 남습니다.")
                    .setPositiveButton(R.string.menu_delete, (d, w) -> {
                        AppDb.get(this).deleteTask(taskId);
                        ReminderScheduler.reschedule(this);
                        Toast.makeText(this, "삭제되었습니다", Toast.LENGTH_SHORT).show();
                        finish();
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public boolean onSupportNavigateUp() {
        if (isTaskRoot()) startActivity(new Intent(this, MainActivity.class)); // 알림에서 바로 열었을 때
        finish();
        return true;
    }
}
