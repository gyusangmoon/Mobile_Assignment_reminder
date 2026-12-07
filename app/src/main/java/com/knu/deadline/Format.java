package com.knu.deadline;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** 날짜·시간 표시와 날짜 계산 도우미. */
public final class Format {
    public static final long MINUTE = 60_000L;
    public static final long HOUR = 60 * MINUTE;
    public static final long DAY = 24 * HOUR;

    private Format() {}

    public static String dateTime(long millis) {
        return new SimpleDateFormat("M월 d일 (E) HH:mm", Locale.KOREA).format(new Date(millis));
    }

    public static String fullDate(long millis) {
        return new SimpleDateFormat("yyyy년 M월 d일 (E)", Locale.KOREA).format(new Date(millis));
    }

    public static String time(long millis) {
        return new SimpleDateFormat("HH:mm", Locale.KOREA).format(new Date(millis));
    }

    /** 통계의 날짜별 기록용: "11.04 (수)" */
    public static String shortDay(long millis) {
        return new SimpleDateFormat("MM.dd (E)", Locale.KOREA).format(new Date(millis));
    }

    /** 남은 시간을 "3일", "5시간", "40분", "마감됨" 형태로. */
    public static String remaining(long dueAt, long now) {
        long diff = dueAt - now;
        if (diff <= 0) return "마감됨";
        long minutes = diff / MINUTE;
        if (minutes < 60) return minutes + "분";
        long hours = minutes / 60;
        if (hours < 24) return hours + "시간";
        return (hours / 24) + "일";
    }

    /** 집중 시간 표시: "1시간 20분", "25분", "0분" */
    public static String duration(long millis) {
        long minutes = millis / MINUTE;
        long h = minutes / 60, m = minutes % 60;
        if (h == 0) return m + "분";
        if (m == 0) return h + "시간";
        return h + "시간 " + m + "분";
    }

    /** 타이머 표시: "25:00" */
    public static String clock(long millis) {
        long totalSec = (millis + 999) / 1000; // 올림해서 0초가 되기 전까지 1초로 보이게
        return String.format(Locale.US, "%02d:%02d", totalSec / 60, totalSec % 60);
    }

    /** 해당 시각이 속한 날의 0시. */
    public static long startOfDay(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /** 해당 시각이 속한 주의 월요일 0시. */
    public static long startOfWeek(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(startOfDay(millis));
        int dow = c.get(Calendar.DAY_OF_WEEK); // 일=1 ... 토=7
        int back = (dow + 5) % 7;              // 월=0 ... 일=6
        c.add(Calendar.DAY_OF_MONTH, -back);
        return c.getTimeInMillis();
    }

    /** 해당 시각이 속한 달의 1일 0시. */
    public static long startOfMonth(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(startOfDay(millis));
        c.set(Calendar.DAY_OF_MONTH, 1);
        return c.getTimeInMillis();
    }

    public static long addDays(long millis, int days) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        c.add(Calendar.DAY_OF_MONTH, days);
        return c.getTimeInMillis();
    }

    public static long addMonths(long millis, int months) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        c.add(Calendar.MONTH, months);
        return c.getTimeInMillis();
    }

    /** 0=월 ... 6=일 */
    public static int weekdayIndex(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return (c.get(Calendar.DAY_OF_WEEK) + 5) % 7;
    }

    public static int dayOfMonth(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return c.get(Calendar.DAY_OF_MONTH);
    }

    /** 오늘 0시부터 마감일 0시까지 남은 날 수. */
    public static int daysUntil(long dueAt) {
        long today = startOfDay(System.currentTimeMillis());
        long dueDay = startOfDay(dueAt);
        return (int) Math.round((dueDay - today) / (double) DAY); // 서머타임 대비 반올림
    }

    /** "D-Day", "D-3", "D+2" */
    public static String dDay(long dueAt) {
        int d = daysUntil(dueAt);
        if (d == 0) return "D-Day";
        return d > 0 ? "D-" + d : "D+" + (-d);
    }
}
