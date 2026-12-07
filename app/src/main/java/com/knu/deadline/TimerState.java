package com.knu.deadline;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

/**
 * 집중/휴식 타이머 상태.
 * 화면을 닫거나 탭을 바꿔도 이어지도록 SharedPreferences에 저장하고,
 * 앱이 꺼져 있어도 끝나는 시각에 알림이 오도록 AlarmManager에 예약한다.
 */
public final class TimerState {
    public static final String MODE_FOCUS = "focus";
    public static final String MODE_BREAK = "break";

    /** checkFinished() 결과 */
    public static final int NOTHING = 0;
    public static final int FOCUS_DONE = 1;
    public static final int BREAK_DONE = 2;

    private static final String PREFS = "timer";
    private static final int ALARM_REQUEST = 1001;

    public String mode = MODE_FOCUS;
    public boolean running;
    public long endAt;          // running 일 때 끝나는 시각
    public long remainingMs;    // 멈춰 있을 때 남은 시간
    public long sessionStart;   // 이번 집중을 처음 시작한 시각 (0 = 아직 시작 안 함)
    public long taskId = -1;    // 집중 중인 과제 (-1 = 선택 안 함)

    private TimerState() {}

    public boolean isFocus() {
        return MODE_FOCUS.equals(mode);
    }

    /** 지금 남은 시간. */
    public long remaining() {
        return running ? Math.max(0, endAt - System.currentTimeMillis()) : remainingMs;
    }

    /** 현재 모드의 전체 길이. */
    public long total(Context ctx) {
        return (isFocus() ? Store.focusMinutes(ctx) : Store.breakMinutes(ctx)) * Format.MINUTE;
    }

    /** 시작 전 그대로인지 (한 번도 시작하지 않은 상태). */
    public boolean isFresh() {
        return !running && sessionStart == 0;
    }

    // ───────── 저장/불러오기 ─────────

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static synchronized TimerState load(Context ctx) {
        SharedPreferences p = prefs(ctx);
        TimerState s = new TimerState();
        s.mode = p.getString("mode", MODE_FOCUS);
        s.running = p.getBoolean("running", false);
        s.endAt = p.getLong("end_at", 0);
        s.sessionStart = p.getLong("session_start", 0);
        s.taskId = p.getLong("task_id", -1);
        s.remainingMs = p.getLong("remaining", -1);
        if (s.remainingMs < 0) s.remainingMs = s.total(ctx);
        return s;
    }

    private void save(Context ctx) {
        prefs(ctx).edit()
                .putString("mode", mode)
                .putBoolean("running", running)
                .putLong("end_at", endAt)
                .putLong("remaining", remainingMs)
                .putLong("session_start", sessionStart)
                .putLong("task_id", taskId)
                .commit(); // 알람 수신과 경쟁하지 않도록 즉시 기록
    }

    // ───────── 조작 ─────────

    public static synchronized void start(Context ctx) {
        TimerState s = load(ctx);
        if (s.running) return;
        long now = System.currentTimeMillis();
        if (s.remainingMs <= 0) s.remainingMs = s.total(ctx);
        s.running = true;
        s.endAt = now + s.remainingMs;
        if (s.sessionStart == 0) s.sessionStart = now;
        s.save(ctx);
        scheduleAlarm(ctx, s.endAt);
    }

    public static synchronized void pause(Context ctx) {
        TimerState s = load(ctx);
        if (!s.running) return;
        s.remainingMs = Math.max(0, s.endAt - System.currentTimeMillis());
        s.running = false;
        s.save(ctx);
        cancelAlarm(ctx);
    }

    /** 초기화: 진행한 집중 시간이 1분 이상이면 기록으로 남기고, 집중 모드 처음으로 돌아간다. */
    public static synchronized void reset(Context ctx) {
        TimerState s = load(ctx);
        if (s.isFocus() && s.sessionStart != 0) {
            long done = s.total(ctx) - s.remaining();
            if (done >= Format.MINUTE) {
                AppDb.get(ctx).addSession(s.sessionStart, done, s.taskId, false);
            }
        }
        s.mode = MODE_FOCUS;
        s.running = false;
        s.sessionStart = 0;
        s.remainingMs = s.total(ctx);
        s.save(ctx);
        cancelAlarm(ctx);
    }

    public static synchronized void setTask(Context ctx, long taskId) {
        TimerState s = load(ctx);
        s.taskId = taskId;
        s.save(ctx);
    }

    /** 설정에서 시간을 바꿨을 때, 시작 전 상태라면 새 길이로 맞춘다. */
    public static synchronized void onDurationChanged(Context ctx) {
        TimerState s = load(ctx);
        if (s.isFresh()) {
            s.remainingMs = s.total(ctx);
            s.save(ctx);
        }
    }

    /**
     * 끝났는지 확인하고, 끝났다면 기록·모드 전환·알림을 한 번만 처리한다.
     * 화면(CountDownTimer 종료)과 알람 수신 양쪽에서 불러도 안전하다.
     */
    public static synchronized int checkFinished(Context ctx) {
        TimerState s = load(ctx);
        if (!s.running || System.currentTimeMillis() < s.endAt) return NOTHING;
        cancelAlarm(ctx);
        int result;
        if (s.isFocus()) {
            AppDb.get(ctx).addSession(s.sessionStart, s.total(ctx), s.taskId, true);
            s.mode = MODE_BREAK;
            result = FOCUS_DONE;
        } else {
            s.mode = MODE_FOCUS;
            result = BREAK_DONE;
        }
        s.running = false;
        s.sessionStart = 0;
        s.remainingMs = s.total(ctx);
        s.save(ctx);
        Notifications.showTimerDone(ctx, result == FOCUS_DONE, Store.breakMinutes(ctx));
        return result;
    }

    // ───────── 알람 ─────────

    private static PendingIntent alarmIntent(Context ctx) {
        Intent i = new Intent(ctx, TimerReceiver.class);
        return PendingIntent.getBroadcast(ctx, ALARM_REQUEST, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void scheduleAlarm(Context ctx, long at) {
        AlarmManager am = ctx.getSystemService(AlarmManager.class);
        if (am == null) return;
        PendingIntent pi = alarmIntent(ctx);
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            }
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }

    private static void cancelAlarm(Context ctx) {
        AlarmManager am = ctx.getSystemService(AlarmManager.class);
        if (am != null) am.cancel(alarmIntent(ctx));
    }
}
