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
    private static final String KEY_LX_TOKEN = "learningx_token";
    private static final String KEY_LX_EXPIRED = "learningx_expired";
    private static final String KEY_SYNCED = "last_sync";
    private static final String KEY_ERROR = "last_error";
    private static final String KEY_SUBJECTS = "subjects";
    private static final String KEY_VIDEO_BASELINE = "video_baseline_done";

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

    /** 앱 안 LMS 로그인으로 받은 '주차학습(LearningX)' 접속 토큰. 영상 학습 진행 상태 확인용. */
    public static String getLearningxToken(Context ctx) {
        return secure(ctx).getString(KEY_LX_TOKEN, null);
    }

    public static void setLearningxToken(Context ctx, String token) {
        if (token == null) secure(ctx).edit().remove(KEY_LX_TOKEN).apply();
        else secure(ctx).edit().putString(KEY_LX_TOKEN, token).apply();
        plain(ctx).edit().putBoolean(KEY_LX_EXPIRED, false).apply();
    }

    /** 로그인이 만료돼 다시 로그인해야 하는지. */
    public static boolean learningxExpired(Context ctx) {
        return plain(ctx).getBoolean(KEY_LX_EXPIRED, false);
    }

    public static void setLearningxExpired(Context ctx) {
        secure(ctx).edit().remove(KEY_LX_TOKEN).apply();
        plain(ctx).edit().putBoolean(KEY_LX_EXPIRED, true).apply();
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
}
