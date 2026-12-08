package com.knu.deadline;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * ③ 과제 등록 화면. EXTRA_TASK_ID 가 있으면 수정 화면이 되고,
 * 오른쪽 위 메뉴에서 삭제와 LMS에서 열기를 할 수 있다 (목록·알림에서 과제를 누르면 이 화면이 열림).
 */
public class TaskEditActivity extends AppCompatActivity {
    public static final String EXTRA_TASK_ID = "task_id";
    /** 새로 등록할 때 기본 종류 (강의 탭에서 누르면 영상강의) */
    public static final String EXTRA_KIND = "kind";

    private EditText title, estimate, desc;
    private Spinner subject;
    private TextView dueDate, dueTime;
    private RadioGroup importance, kind;

    private final List<String> subjectItems = new ArrayList<>(); // [안내문구, 과목..., +새 과목]
    private ArrayAdapter<String> subjectAdapter;
    private int lastSubjectPos = 0;

    private final Calendar due = Calendar.getInstance();
    private boolean dueSet = false;
    private Task editing; // 수정 중인 과제 (새 과제면 null)

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_task_edit);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        title = findViewById(R.id.title);
        subject = findViewById(R.id.subject);
        dueDate = findViewById(R.id.due_date);
        dueTime = findViewById(R.id.due_time);
        importance = findViewById(R.id.importance);
        kind = findViewById(R.id.kind);
        if (Task.KIND_VIDEO.equals(getIntent().getStringExtra(EXTRA_KIND))) {
            kind.check(R.id.kind_video);
            toolbar.setTitle(R.string.edit_title_new_lecture);
        }
        estimate = findViewById(R.id.estimate);
        desc = findViewById(R.id.desc);

        // 기본 마감 시각 23:59
        due.set(Calendar.HOUR_OF_DAY, 23);
        due.set(Calendar.MINUTE, 59);
        due.set(Calendar.SECOND, 0);
        due.set(Calendar.MILLISECOND, 0);

        long id = getIntent().getLongExtra(EXTRA_TASK_ID, -1);
        if (id >= 0) editing = AppDb.get(this).getTask(id);
        if (id >= 0 && editing == null) {
            Toast.makeText(this, "삭제된 과제입니다", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        setupSubjects(editing != null ? editing.subject : null);

        if (editing != null) {
            toolbar.setTitle(R.string.edit_title_edit);
            kind.check(editing.isVideo() ? R.id.kind_video : R.id.kind_task);
            title.setText(editing.title);
            due.setTimeInMillis(editing.dueAt);
            dueSet = true;
            importance.check(editing.importance == Task.IMPORTANCE_HIGH ? R.id.imp_high
                    : editing.importance == Task.IMPORTANCE_LOW ? R.id.imp_low : R.id.imp_normal);
            if (editing.estimatedMinutes > 0) estimate.setText(String.valueOf(editing.estimatedMinutes));
            desc.setText(editing.description);
        }
        if (savedInstanceState != null && savedInstanceState.getBoolean("due_set")) {
            due.setTimeInMillis(savedInstanceState.getLong("due"));
            dueSet = true;
        }
        showDue();

        dueDate.setOnClickListener(v -> pickDate());
        dueTime.setOnClickListener(v -> pickTime());
        findViewById(R.id.save).setOnClickListener(v -> save());
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean("due_set", dueSet);
        outState.putLong("due", due.getTimeInMillis());
    }

    @Override
    public boolean onSupportNavigateUp() {
        if (isTaskRoot()) startActivity(new Intent(this, MainActivity.class)); // 알림에서 바로 열었을 때
        finish();
        return true;
    }

    // ───────── 수정 화면 메뉴: LMS에서 열기 / 삭제 ─────────

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        if (editing == null) return false; // 새로 등록할 때는 메뉴 없음
        getMenuInflater().inflate(R.menu.task_edit, menu);
        menu.findItem(R.id.action_open_lms).setVisible(!editing.url.isEmpty());
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.action_open_lms) {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(editing.url)));
            return true;
        } else if (item.getItemId() == R.id.action_delete) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("삭제")
                    .setMessage("'" + editing.title + "'을(를) 삭제할까요?")
                    .setPositiveButton(R.string.menu_delete, (d, w) -> {
                        AppDb.get(this).deleteTask(editing.id);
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

    // ───────── 과목 Spinner ─────────

    private void setupSubjects(String select) {
        subjectItems.clear();
        subjectItems.add(getString(R.string.hint_subject));
        subjectItems.addAll(Store.subjects(this));
        if (select != null && !select.isEmpty() && !subjectItems.contains(select)) subjectItems.add(select);
        subjectItems.add(getString(R.string.subject_add));

        subjectAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, subjectItems);
        subjectAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        subject.setAdapter(subjectAdapter);

        int pos = select == null ? 0 : Math.max(0, subjectItems.indexOf(select));
        subject.setSelection(pos, false);
        lastSubjectPos = pos;

        subject.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position == subjectItems.size() - 1) {
                    subject.setSelection(lastSubjectPos, false); // 일단 원래대로
                    askNewSubject();
                } else {
                    lastSubjectPos = position;
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) { }
        });
    }

    private void askNewSubject() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setHint("예: 알고리즘");
        FrameLayout box = new FrameLayout(this);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input);

        new MaterialAlertDialogBuilder(this)
                .setTitle("새 과목 추가")
                .setView(box)
                .setPositiveButton(R.string.ok, (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) return;
                    Store.addSubject(this, name);
                    setupSubjects(name);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private String selectedSubject() {
        int pos = subject.getSelectedItemPosition();
        if (pos <= 0 || pos >= subjectItems.size() - 1) return "";
        return subjectItems.get(pos);
    }

    // ───────── 마감일 ─────────

    private void pickDate() {
        Calendar c = Calendar.getInstance();
        if (dueSet) c.setTimeInMillis(due.getTimeInMillis());
        DatePickerDialog dlg = new DatePickerDialog(this, (view, y, m, d) -> {
            due.set(Calendar.YEAR, y);
            due.set(Calendar.MONTH, m);
            due.set(Calendar.DAY_OF_MONTH, d);
            dueSet = true;
            showDue();
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        dlg.show();
    }

    private void pickTime() {
        new TimePickerDialog(this, (view, h, m) -> {
            due.set(Calendar.HOUR_OF_DAY, h);
            due.set(Calendar.MINUTE, m);
            showDue();
        }, due.get(Calendar.HOUR_OF_DAY), due.get(Calendar.MINUTE), true).show();
    }

    private void showDue() {
        dueDate.setText(dueSet ? Format.fullDate(due.getTimeInMillis()) : "");
        dueTime.setText(Format.time(due.getTimeInMillis()));
    }

    // ───────── 저장 ─────────

    private void save() {
        String t = title.getText().toString().trim();
        if (t.isEmpty()) {
            title.setError("과제명을 입력하세요");
            title.requestFocus();
            return;
        }
        if (!dueSet) {
            Toast.makeText(this, "마감일을 선택하세요", Toast.LENGTH_SHORT).show();
            pickDate();
            return;
        }
        int est = 0;
        try {
            String s = estimate.getText().toString().trim();
            if (!s.isEmpty()) est = Integer.parseInt(s);
        } catch (NumberFormatException ignored) { }

        Task task = editing != null ? editing : new Task();
        task.title = t;
        task.kind = kind.getCheckedRadioButtonId() == R.id.kind_video ? Task.KIND_VIDEO : Task.KIND_TASK;
        task.subject = selectedSubject();
        task.dueAt = due.getTimeInMillis();
        int checked = importance.getCheckedRadioButtonId();
        task.importance = checked == R.id.imp_high ? Task.IMPORTANCE_HIGH
                : checked == R.id.imp_low ? Task.IMPORTANCE_LOW : Task.IMPORTANCE_NORMAL;
        task.estimatedMinutes = est;
        task.description = desc.getText().toString().trim();

        AppDb db = AppDb.get(this);
        if (editing != null) db.updateTask(task);
        else db.insertTask(task);
        ReminderScheduler.reschedule(this);

        Toast.makeText(this, editing != null ? "수정되었습니다" : "과제가 등록되었습니다",
                Toast.LENGTH_SHORT).show();
        setResult(RESULT_OK);
        finish();
    }
}
