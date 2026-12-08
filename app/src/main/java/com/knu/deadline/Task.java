package com.knu.deadline;

import android.content.Context;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import java.util.Comparator;

/** 사용자가 등록한 과제 하나. */
public class Task {
    public static final int IMPORTANCE_LOW = 1;
    public static final int IMPORTANCE_NORMAL = 2;
    public static final int IMPORTANCE_HIGH = 3;

    public static final String KIND_TASK = "task";   // 과제
    public static final String KIND_VIDEO = "video"; // 영상강의

    public long id = -1;            // SQLite rowid (-1 이면 아직 저장 전)
    public String externalId;       // Canvas에서 가져온 항목이면 그 id, 직접 등록이면 null
    public String kind = KIND_TASK;
    public String title = "";
    public String subject = "";
    public String description = "";
    public String url = "";
    public long dueAt;              // epoch millis
    public int importance = IMPORTANCE_NORMAL;
    public int estimatedMinutes;    // 0 이면 미입력
    public boolean completed;
    public long completedAt;
    public long createdAt;

    public boolean isVideo() {
        return KIND_VIDEO.equals(kind);
    }

    public String importanceLabel() {
        return importanceLabel(importance);
    }

    public static String importanceLabel(int importance) {
        switch (importance) {
            case IMPORTANCE_HIGH: return "높음";
            case IMPORTANCE_LOW: return "낮음";
            default: return "보통";
        }
    }

    /** 우선순위 정렬: 미완료 먼저 → 마감일(날짜) 빠른 순 → 중요도 높은 순 → 마감 시각 순. */
    public static final Comparator<Task> BY_PRIORITY = (a, b) -> {
        if (a.completed != b.completed) return a.completed ? 1 : -1;
        int d = Integer.compare(a.dDay(), b.dDay());
        if (d != 0) return d;
        int i = Integer.compare(b.importance, a.importance);
        if (i != 0) return i;
        return Long.compare(a.dueAt, b.dueAt);
    };

    /** 중요도 정렬: 미완료 먼저 → 중요도 높은 순 → 마감 빠른 순. */
    public static final Comparator<Task> BY_IMPORTANCE = (a, b) -> {
        if (a.completed != b.completed) return a.completed ? 1 : -1;
        int i = Integer.compare(b.importance, a.importance);
        if (i != 0) return i;
        return Long.compare(a.dueAt, b.dueAt);
    };

    /** 오늘 기준 D-Day 숫자 (0 = 오늘 마감, 음수 = 지남). */
    public int dDay() {
        return Format.daysUntil(dueAt);
    }

    /** D-Day 배지: 오늘/내일 빨강, 3일 이내 주황, 그 외 기본, 완료·지남은 회색. */
    public static void bindDday(TextView badge, Task t) {
        Context ctx = badge.getContext();
        int color;
        String text;
        int d = t.dDay();
        if (t.completed) {
            text = t.isVideo() ? "시청 완료" : "완료";
            color = R.color.muted;
        } else if (t.dueAt <= System.currentTimeMillis()) {
            text = d == 0 ? "마감됨" : Format.dDay(t.dueAt);
            color = R.color.muted;
        } else {
            text = Format.dDay(t.dueAt);
            color = d <= 1 ? R.color.urgent : d <= 3 ? R.color.soon : R.color.text_main;
        }
        badge.setText(text);
        badge.setTextColor(ContextCompat.getColor(ctx, color));
    }
}
