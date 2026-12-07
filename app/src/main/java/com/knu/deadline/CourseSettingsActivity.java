package com.knu.deadline;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.chip.Chip;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.ArrayList;
import java.util.List;

/**
 * 과목 관리 화면.
 * 과목을 교과목/비교과목으로 나눠 보여 주고, 분류 전체 또는 과목 하나씩
 * 화면에 보일지·알림을 받을지 정한다. 과목 이름을 누르면 다른 분류로 옮길 수 있다.
 */
public class CourseSettingsActivity extends AppCompatActivity {
    private LinearLayout content;
    private int fixedChildren; // 맨 위 설명 글

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_course_settings);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        content = findViewById(R.id.content);
        fixedChildren = content.getChildCount();
        render();
    }

    private void render() {
        content.removeViews(fixedChildren, content.getChildCount() - fixedChildren);
        List<String> curricular = new ArrayList<>(), extra = new ArrayList<>();
        for (String c : Courses.all(this)) {
            (Courses.category(this, c) == Courses.EXTRA ? extra : curricular).add(c);
        }
        addSection(Courses.CURRICULAR, "📚 교과목", curricular);
        addSection(Courses.EXTRA, "🌱 비교과목", extra);
    }

    private void addSection(int category, String title, List<String> courses) {
        LayoutInflater inf = LayoutInflater.from(this);
        View section = inf.inflate(R.layout.item_course_section, content, false);
        ((TextView) section.findViewById(R.id.section_title)).setText(title + " (" + courses.size() + ")");

        MaterialSwitch show = section.findViewById(R.id.section_show);
        MaterialSwitch alarm = section.findViewById(R.id.section_alarm);
        show.setChecked(Courses.categoryVisible(this, category));
        alarm.setChecked(Courses.categoryAlarm(this, category));
        show.setOnCheckedChangeListener((b, on) -> {
            Courses.setCategoryVisible(this, category, on);
            render();
        });
        alarm.setOnCheckedChangeListener((b, on) -> {
            Courses.setCategoryAlarm(this, category, on);
            ReminderScheduler.reschedule(this);
            render();
        });

        LinearLayout box = (LinearLayout) section;
        if (courses.isEmpty()) {
            TextView none = new TextView(this);
            none.setText(category == Courses.EXTRA ? "비교과목이 없습니다." : "교과목이 없습니다.");
            none.setTextColor(getColor(R.color.muted));
            none.setPadding(4, 16, 4, 4);
            box.addView(none);
        }
        boolean sectionShow = show.isChecked(), sectionAlarm = alarm.isChecked();
        for (String course : courses) box.addView(courseRow(inf, box, course, category, sectionShow, sectionAlarm));
        content.addView(section);
    }

    private View courseRow(LayoutInflater inf, LinearLayout parent, String course, int category,
                           boolean sectionShow, boolean sectionAlarm) {
        View row = inf.inflate(R.layout.item_course, parent, false);
        ((TextView) row.findViewById(R.id.name)).setText(course);
        ((TextView) row.findViewById(R.id.sub)).setText(Courses.isManual(this, course)
                ? "직접 분류함 · 눌러서 옮기기" : "자동 분류 · 눌러서 옮기기");

        Chip show = row.findViewById(R.id.show);
        Chip alarm = row.findViewById(R.id.alarm);
        show.setChecked(Courses.courseVisible(this, course));
        alarm.setChecked(Courses.courseAlarm(this, course));
        // 분류 전체가 꺼져 있으면 과목 스위치는 의미가 없으므로 흐리게
        show.setEnabled(sectionShow);
        alarm.setEnabled(sectionAlarm);
        show.setOnCheckedChangeListener((b, on) -> Courses.setCourseVisible(this, course, on));
        alarm.setOnCheckedChangeListener((b, on) -> {
            Courses.setCourseAlarm(this, course, on);
            ReminderScheduler.reschedule(this);
        });

        row.findViewById(R.id.name_area).setOnClickListener(v -> {
            int other = category == Courses.EXTRA ? Courses.CURRICULAR : Courses.EXTRA;
            List<String> options = new ArrayList<>();
            options.add(Courses.categoryName(other) + "(으)로 옮기기");
            if (Courses.isManual(this, course)) {
                options.add("자동 분류로 되돌리기 (" + Courses.categoryName(Courses.autoCategory(course)) + ")");
            }
            new MaterialAlertDialogBuilder(this)
                    .setTitle(course)
                    .setItems(options.toArray(new String[0]), (d, which) -> {
                        if (which == 0) Courses.setCategory(this, course, other);
                        else Courses.resetCategory(this, course);
                        ReminderScheduler.reschedule(this);
                        render();
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        });
        return row;
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
