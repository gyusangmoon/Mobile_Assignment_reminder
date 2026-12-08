package com.knu.deadline;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;

/** 간단한 설정값 저장 (SharedPreferences). 과제·기록 자체는 AppDb(SQLite)에 저장. */
public final class Store {
    private static final String KEY_TOKEN = "canvas_token";
    private static final String KEY_SYNCED = "last_sync";
    private static final String KEY_ERROR = "last_error";
    private static final String KEY_SUBJECTS = "subjects";
    private static final String KEY_VIDEO_BASELINE = "video_baseline_done";
    private static final String KEY_TASK_BASELINE = "task_baseline_done";

    /** 처음 설치했을 때 과목 선택 목록에 보이는 기본 과목. */
    private static final List<String> DEFAULT_SUBJECTS = Arrays.asList(
            "자료구조", "데이터베이스", "컴퓨터그래픽스", "운영체제", "모바일프로그래밍");

    private Store() {}

    private static SharedPreferences secure(Context ctx) {
        try {
            MasterKey key = new MasterKey.Builder(ctx)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build();
            return EncryptedSharedPreferences.create(ctx, "secure_prefs", key,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM);
        } catch (Exception e) {
            throw new IllegalStateException("보안 저장소를 열 수 없습니다", e);
        }
    }

    private static SharedPreferences plain(Context ctx) {
        return ctx.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    // ── Canvas LMS 연동 (선택 기능) ──

    public static String getToken(Context ctx) {
        return secure(ctx).getString(KEY_TOKEN, null);
    }

    public static void setToken(Context ctx, String token) {
        if (token == null) secure(ctx).edit().remove(KEY_TOKEN).apply();
        else secure(ctx).edit().putString(KEY_TOKEN, token).apply();
    }

    public static long lastSync(Context ctx) {
        return plain(ctx).getLong(KEY_SYNCED, 0);
    }

    public static void setSynced(Context ctx) {
        plain(ctx).edit().putLong(KEY_SYNCED, System.currentTimeMillis()).remove(KEY_ERROR).apply();
    }

    public static String lastError(Context ctx) {
        return plain(ctx).getString(KEY_ERROR, null);
    }

    public static void setError(Context ctx, String error) {
        plain(ctx).edit().putString(KEY_ERROR, error).apply();
    }

    /** 영상강의를 한 번이라도 동기화했는지 (그 뒤부터 '새 영상' 알림). */
    public static boolean videoBaselineDone(Context ctx) {
        return plain(ctx).getBoolean(KEY_VIDEO_BASELINE, false);
    }

    public static void setVideoBaselineDone(Context ctx) {
        plain(ctx).edit().putBoolean(KEY_VIDEO_BASELINE, true).apply();
    }

    /** LMS 과제를 한 번이라도 가져왔는지 (그 뒤부터 '새 과제' 알림). */
    public static boolean taskBaselineDone(Context ctx) {
        return plain(ctx).getBoolean(KEY_TASK_BASELINE, false);
    }

    public static void setTaskBaselineDone(Context ctx) {
        plain(ctx).edit().putBoolean(KEY_TASK_BASELINE, true).apply();
    }

    // ── 과목 목록 ──

    /** 기본 과목 + 사용자가 추가한 과목 + 과제에 쓰인 과목. */
    public static List<String> subjects(Context ctx) {
        TreeSet<String> set = new TreeSet<>(DEFAULT_SUBJECTS);
        try {
            JSONArray arr = new JSONArray(plain(ctx).getString(KEY_SUBJECTS, "[]"));
            for (int i = 0; i < arr.length(); i++) set.add(arr.getString(i));
        } catch (JSONException ignored) { }
        set.addAll(AppDb.get(ctx).getSubjects());
        return new ArrayList<>(set);
    }

    public static void addSubject(Context ctx, String subject) {
        try {
            JSONArray arr = new JSONArray(plain(ctx).getString(KEY_SUBJECTS, "[]"));
            for (int i = 0; i < arr.length(); i++) if (arr.getString(i).equals(subject)) return;
            arr.put(subject);
            plain(ctx).edit().putString(KEY_SUBJECTS, arr.toString()).apply();
        } catch (JSONException ignored) { }
    }

    // ═══════════ 과목 분류 (교과목 / 비교과목) ═══════════
    // 이름이 '['로 시작하는 LMS 과목(예: "[취업지원실] 취업준비특강")은 자동으로 비교과목,
    // 나머지는 교과목. 과목 관리 화면에서 직접 옮길 수 있고, 분류·과목별로 보이기·알림을 끌 수 있다.

    public static final int CURRICULAR = 0;   // 교과목
    public static final int EXTRA = 1;        // 비교과목
    private static final int AUTO = -1;

    private static SharedPreferences coursePrefs(Context ctx) {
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
        int c = coursePrefs(ctx).getInt("cat_" + course, AUTO);
        return c == AUTO ? autoCategory(course) : c;
    }

    public static boolean isManual(Context ctx, String course) {
        return coursePrefs(ctx).getInt("cat_" + course, AUTO) != AUTO;
    }

    /** category 에 AUTO(-1)를 주면 자동 분류로 되돌린다. */
    public static void setCategory(Context ctx, String course, int category) {
        if (category == AUTO || category == autoCategory(course)) {
            coursePrefs(ctx).edit().remove("cat_" + course).apply();
        } else {
            coursePrefs(ctx).edit().putInt("cat_" + course, category).apply();
        }
    }

    public static void resetCategory(Context ctx, String course) {
        setCategory(ctx, course, AUTO);
    }

    // ── 분류 전체 스위치 ──

    public static boolean categoryVisible(Context ctx, int category) {
        return coursePrefs(ctx).getBoolean("show_cat_" + category, true);
    }

    public static void setCategoryVisible(Context ctx, int category, boolean on) {
        coursePrefs(ctx).edit().putBoolean("show_cat_" + category, on).apply();
    }

    public static boolean categoryAlarm(Context ctx, int category) {
        return coursePrefs(ctx).getBoolean("alarm_cat_" + category, true);
    }

    public static void setCategoryAlarm(Context ctx, int category, boolean on) {
        coursePrefs(ctx).edit().putBoolean("alarm_cat_" + category, on).apply();
    }

    // ── 과목별 스위치 ──

    public static boolean courseVisible(Context ctx, String course) {
        return !coursePrefs(ctx).getBoolean("hidden_" + course, false);
    }

    public static void setCourseVisible(Context ctx, String course, boolean on) {
        coursePrefs(ctx).edit().putBoolean("hidden_" + course, !on).apply();
    }

    public static boolean courseAlarm(Context ctx, String course) {
        return !coursePrefs(ctx).getBoolean("mute_" + course, false);
    }

    public static void setCourseAlarm(Context ctx, String course, boolean on) {
        coursePrefs(ctx).edit().putBoolean("mute_" + course, !on).apply();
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
        coursePrefs(ctx).edit().putString("known", arr.toString()).apply();
    }

    /** 관리 화면에 보일 과목: LMS 수강 과목 + 과제에 쓰인 과목 (가나다순). */
    public static List<String> allCourses(Context ctx) {
        TreeSet<String> set = new TreeSet<>();
        try {
            JSONArray arr = new JSONArray(coursePrefs(ctx).getString("known", "[]"));
            for (int i = 0; i < arr.length(); i++) set.add(arr.getString(i));
        } catch (JSONException ignored) { }
        set.addAll(AppDb.get(ctx).getSubjects());
        return new ArrayList<>(set);
    }
}
