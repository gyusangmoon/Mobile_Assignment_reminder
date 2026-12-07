package com.knu.deadline;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * 과목 분류(교과목 / 비교과목)와 과목별·분류별 보이기·알림 설정.
 * 이름이 '['로 시작하는 LMS 과목(예: "[취업지원실] 취업준비특강")은 자동으로 비교과목,
 * 나머지는 교과목으로 보고, 사용자가 과목 관리 화면에서 직접 옮길 수 있다.
 */
public final class Courses {
    public static final int CURRICULAR = 0;   // 교과목
    public static final int EXTRA = 1;        // 비교과목
    private static final int AUTO = -1;

    private Courses() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences("courses", Context.MODE_PRIVATE);
    }

    public static String categoryName(int category) {
        return category == EXTRA ? "비교과목" : "교과목";
    }

    // ── 분류 ──

    public static int autoCategory(String course) {
        return course != null && course.trim().startsWith("[") ? EXTRA : CURRICULAR;
    }

    /** 사용자가 직접 정한 분류가 있으면 그것, 없으면 자동 분류. 과목 없음은 교과목. */
    public static int category(Context ctx, String course) {
        if (course == null || course.isEmpty()) return CURRICULAR;
        int c = prefs(ctx).getInt("cat_" + course, AUTO);
        return c == AUTO ? autoCategory(course) : c;
    }

    public static boolean isManual(Context ctx, String course) {
        return prefs(ctx).getInt("cat_" + course, AUTO) != AUTO;
    }

    /** category 에 AUTO(-1)를 주면 자동 분류로 되돌린다. */
    public static void setCategory(Context ctx, String course, int category) {
        if (category == AUTO || category == autoCategory(course)) {
            prefs(ctx).edit().remove("cat_" + course).apply();
        } else {
            prefs(ctx).edit().putInt("cat_" + course, category).apply();
        }
    }

    public static void resetCategory(Context ctx, String course) {
        setCategory(ctx, course, AUTO);
    }

    // ── 분류 전체 스위치 ──

    public static boolean categoryVisible(Context ctx, int category) {
        return prefs(ctx).getBoolean("show_cat_" + category, true);
    }

    public static void setCategoryVisible(Context ctx, int category, boolean on) {
        prefs(ctx).edit().putBoolean("show_cat_" + category, on).apply();
    }

    public static boolean categoryAlarm(Context ctx, int category) {
        return prefs(ctx).getBoolean("alarm_cat_" + category, true);
    }

    public static void setCategoryAlarm(Context ctx, int category, boolean on) {
        prefs(ctx).edit().putBoolean("alarm_cat_" + category, on).apply();
    }

    // ── 과목별 스위치 ──

    public static boolean courseVisible(Context ctx, String course) {
        return !prefs(ctx).getBoolean("hidden_" + course, false);
    }

    public static void setCourseVisible(Context ctx, String course, boolean on) {
        prefs(ctx).edit().putBoolean("hidden_" + course, !on).apply();
    }

    public static boolean courseAlarm(Context ctx, String course) {
        return !prefs(ctx).getBoolean("mute_" + course, false);
    }

    public static void setCourseAlarm(Context ctx, String course, boolean on) {
        prefs(ctx).edit().putBoolean("mute_" + course, !on).apply();
    }

    // ── 최종 판단 (분류 스위치 AND 과목 스위치) ──

    public static boolean isVisible(Context ctx, String course) {
        String c = course == null ? "" : course;
        return categoryVisible(ctx, category(ctx, c)) && courseVisible(ctx, c);
    }

    public static boolean isVisible(Context ctx, Task t) {
        return isVisible(ctx, t.subject);
    }

    public static boolean alarmsOn(Context ctx, String course) {
        String c = course == null ? "" : course;
        return categoryAlarm(ctx, category(ctx, c)) && courseAlarm(ctx, c);
    }

    // ── 과목 목록 ──

    /** LMS 동기화 때 받은 수강 과목 이름을 기억해 둔다 (과제가 없는 과목도 관리 화면에 보이도록). */
    public static void saveKnown(Context ctx, List<String> names) {
        JSONArray arr = new JSONArray();
        for (String n : names) arr.put(n);
        prefs(ctx).edit().putString("known", arr.toString()).apply();
    }

    /** 관리 화면에 보일 과목: LMS 수강 과목 + 과제에 쓰인 과목 (가나다순). */
    public static List<String> all(Context ctx) {
        TreeSet<String> set = new TreeSet<>();
        try {
            JSONArray arr = new JSONArray(prefs(ctx).getString("known", "[]"));
            for (int i = 0; i < arr.length(); i++) set.add(arr.getString(i));
        } catch (JSONException ignored) { }
        set.addAll(AppDb.get(ctx).getSubjects());
        return new ArrayList<>(set);
    }
}
