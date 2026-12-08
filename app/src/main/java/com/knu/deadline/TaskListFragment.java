package com.knu.deadline;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * ② 과제 목록 / 강의 목록 화면 (하단 탭 '과제'와 '강의'가 같이 사용).
 * 과목 분류(교과목/비교과목), 진행 상태, 정렬로 걸러 보고, 완료 체크·추가를 한다.
 * 과목 관리에서 숨긴 과목·분류는 여기서도 보이지 않는다.
 */
public class TaskListFragment extends TabFragment implements TaskAdapter.Listener {
    private static final String ARG_KIND = "kind";
    private static final int FILTER_ALL = 0, FILTER_PROGRESS = 1, FILTER_DONE = 2;
    private static final int CAT_ALL = -1;

    private String kind = Task.KIND_TASK;
    private TaskAdapter adapter;
    private TextView empty, sort;
    private Chip chipProgress, chipDone;
    private int filter = FILTER_ALL;
    private int category = CAT_ALL;
    private boolean sortByImportance = false;

    public static TaskListFragment newInstance(String kind) {
        TaskListFragment f = new TaskListFragment();
        Bundle b = new Bundle();
        b.putString(ARG_KIND, kind);
        f.setArguments(b);
        return f;
    }

    private boolean videos() {
        return Task.KIND_VIDEO.equals(kind);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        if (getArguments() != null) kind = getArguments().getString(ARG_KIND, Task.KIND_TASK);
        View v = inflater.inflate(R.layout.fragment_tasks, container, false);
        empty = v.findViewById(R.id.empty);
        sort = v.findViewById(R.id.sort);
        ((TextView) v.findViewById(R.id.screen_title)).setText(
                videos() ? R.string.lectures_title : R.string.tasks_title);
        ExtendedFloatingActionButton fab = v.findViewById(R.id.fab);
        fab.setText(videos() ? R.string.lecture_add : R.string.task_add);

        RecyclerView list = v.findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new TaskAdapter(this);
        list.setAdapter(adapter);

        ChipGroup categories = v.findViewById(R.id.categories);
        categories.setOnCheckedStateChangeListener((group, ids) -> {
            int id = ids.isEmpty() ? R.id.cat_all : ids.get(0);
            category = id == R.id.cat_curricular ? Courses.CURRICULAR
                    : id == R.id.cat_extra ? Courses.EXTRA : CAT_ALL;
            refresh();
        });

        ChipGroup filters = v.findViewById(R.id.filters);
        chipProgress = v.findViewById(R.id.chip_progress);
        chipDone = v.findViewById(R.id.chip_done);
        if (videos()) {
            // 강의 탭: 진행 중/완료 대신 '안 본 강의 / 본 강의'로 구분하고, 처음엔 안 본 강의부터 보여 줌
            chipProgress.setText(R.string.filter_unwatched);
            chipDone.setText(R.string.filter_watched);
            filter = FILTER_PROGRESS;
            filters.check(R.id.chip_progress);
        }
        filters.setOnCheckedStateChangeListener((group, ids) -> {
            int id = ids.isEmpty() ? R.id.chip_all : ids.get(0);
            filter = id == R.id.chip_progress ? FILTER_PROGRESS
                    : id == R.id.chip_done ? FILTER_DONE : FILTER_ALL;
            refresh();
        });

        sort.setOnClickListener(x -> {
            sortByImportance = !sortByImportance;
            sort.setText(sortByImportance ? R.string.sort_importance : R.string.sort_due);
            refresh();
        });

        v.findViewById(R.id.courses).setOnClickListener(x ->
                startActivity(new Intent(requireContext(), CourseSettingsActivity.class)));
        View.OnClickListener add = x -> startActivity(new Intent(requireContext(), TaskEditActivity.class)
                .putExtra(TaskEditActivity.EXTRA_KIND, kind));
        v.findViewById(R.id.add).setOnClickListener(add);
        fab.setOnClickListener(add);
        return v;
    }

    @Override
    public void refresh() {
        if (getView() == null) return;
        List<Task> shown = new ArrayList<>();
        int hidden = 0, open = 0, done = 0;
        for (Task t : AppDb.get(requireContext()).getTasks()) {
            if (!kind.equals(t.kind)) continue;
            if (!Courses.isVisible(requireContext(), t)) { hidden++; continue; }
            if (category != CAT_ALL && Courses.category(requireContext(), t.subject) != category) continue;
            if (t.completed) done++; else open++;
            if (filter == FILTER_PROGRESS && t.completed) continue;
            if (filter == FILTER_DONE && !t.completed) continue;
            shown.add(t);
        }
        Collections.sort(shown, sortByImportance ? Task.BY_IMPORTANCE : Task.BY_PRIORITY);
        // 칩에 개수 표시: "안 본 강의 3", "본 강의 12"
        chipProgress.setText(getString(videos() ? R.string.filter_unwatched : R.string.filter_progress) + " " + open);
        chipDone.setText(getString(videos() ? R.string.filter_watched : R.string.filter_done) + " " + done);
        adapter.setItems(shown);

        if (shown.isEmpty()) {
            String msg;
            if (videos()) {
                msg = filter == FILTER_DONE ? "아직 본 강의가 없습니다."
                        : filter == FILTER_PROGRESS ? "안 본 강의가 없어요. 모두 시청했어요! 🎉"
                        : getString(R.string.lectures_empty);
            } else {
                msg = filter == FILTER_DONE ? "완료한 과제가 없습니다."
                        : filter == FILTER_PROGRESS ? "진행 중인 과제가 없습니다."
                        : getString(R.string.tasks_empty);
            }
            if (hidden > 0) msg += "\n(숨긴 과목의 항목 " + hidden + "개는 과목 관리에서 다시 볼 수 있어요)";
            empty.setText(msg);
            empty.setVisibility(View.VISIBLE);
        } else {
            empty.setVisibility(View.GONE);
        }
    }

    /** 길게 누르면 삭제 확인 */
    @Override
    public void onLongClick(Task task) {
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                .setTitle("삭제")
                .setMessage("'" + task.title + "'을(를) 삭제할까요?"
                        + (task.externalId != null ? "\n(LMS에서 가져온 항목은 다음 동기화 때 다시 들어올 수 있어요)" : ""))
                .setPositiveButton(R.string.menu_delete, (d, w) -> {
                    AppDb.get(requireContext()).deleteTask(task.id);
                    ReminderScheduler.reschedule(requireContext());
                    refresh();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    @Override
    public void onToggleDone(Task task, boolean done) {
        AppDb.get(requireContext()).setCompleted(task.id, done);
        ReminderScheduler.reschedule(requireContext());
        View root = getView();
        if (root == null) return;
        root.postDelayed(this::refresh, 250); // 체크 애니메이션이 보이도록 살짝 늦게 갱신
        String msg = task.isVideo()
                ? (done ? "'" + task.title + "' 시청 완료!" : "안 본 강의로 되돌렸습니다")
                : (done ? "'" + task.title + "' 완료!" : "진행 중으로 되돌렸습니다");
        Snackbar.make(root, msg,
                Snackbar.LENGTH_SHORT).setAction("되돌리기", x -> {
            AppDb.get(x.getContext()).setCompleted(task.id, !done);
            ReminderScheduler.reschedule(x.getContext());
            refresh();
        }).show();
    }
}
