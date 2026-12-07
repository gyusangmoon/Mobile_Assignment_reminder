package com.knu.deadline;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.chip.ChipGroup;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** ⑤ 통계 화면: 주간/월간/전체 집중 시간, 요일별 그래프, 과제 완료율, 날짜별 집중 기록. */
public class StatsFragment extends TabFragment {
    private static final int WEEK = 0, MONTH = 1, ALL = 2;
    private static final String[] WEEKDAYS = {"월", "화", "수", "목", "금", "토", "일"};
    private static final int MAX_RECORDS = 14;

    private int period = WEEK;
    private TextView focusLabel, focusTotal, focusCompare, rate, rateDetail;
    private BarChartView chart;
    private ProgressBar rateBar;
    private LinearLayout records;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_stats, container, false);
        focusLabel = v.findViewById(R.id.focus_label);
        focusTotal = v.findViewById(R.id.focus_total);
        focusCompare = v.findViewById(R.id.focus_compare);
        chart = v.findViewById(R.id.chart);
        rate = v.findViewById(R.id.rate);
        rateBar = v.findViewById(R.id.rate_bar);
        rateDetail = v.findViewById(R.id.rate_detail);
        records = v.findViewById(R.id.records);

        ChipGroup periods = v.findViewById(R.id.periods);
        periods.setOnCheckedStateChangeListener((group, ids) -> {
            int id = ids.isEmpty() ? R.id.chip_week : ids.get(0);
            period = id == R.id.chip_month ? MONTH : id == R.id.chip_all ? ALL : WEEK;
            refresh();
        });
        return v;
    }

    @Override
    public void refresh() {
        if (getView() == null) return;
        AppDb db = AppDb.get(requireContext());
        long now = System.currentTimeMillis();

        long from, to, prevFrom;
        float[] bars;
        String[] labels;
        int highlight;
        String name, prevName;

        if (period == WEEK) {
            from = Format.startOfWeek(now);
            to = Format.addDays(from, 7);
            prevFrom = Format.addDays(from, -7);
            bars = new float[7];
            labels = WEEKDAYS;
            highlight = Format.weekdayIndex(now);
            name = "주간";
            prevName = "지난주";
        } else if (period == MONTH) {
            from = Format.startOfMonth(now);
            to = Format.addMonths(from, 1);
            prevFrom = Format.addMonths(from, -1);
            int days = (int) Math.round((to - from) / (double) Format.DAY);
            int weeks = (days + 6) / 7;
            bars = new float[weeks];
            labels = new String[weeks];
            for (int i = 0; i < weeks; i++) labels[i] = (i + 1) + "주";
            highlight = (Format.dayOfMonth(now) - 1) / 7;
            name = "월간";
            prevName = "지난달";
        } else {
            from = 0;
            to = Long.MAX_VALUE;
            prevFrom = -1;
            bars = new float[7];
            labels = WEEKDAYS;
            highlight = -1;
            name = "전체";
            prevName = null;
        }

        // 막대 그래프: 주간·전체 = 요일별, 월간 = 주차별
        List<AppDb.Session> sessions = db.getSessions(from, to);
        TreeMap<Long, long[]> byDay = new TreeMap<>(); // 날짜 → {집중ms, 완료 횟수}
        long total = 0;
        int completedCount = 0;
        for (AppDb.Session s : sessions) {
            int idx = period == MONTH ? (Format.dayOfMonth(s.startAt) - 1) / 7 : Format.weekdayIndex(s.startAt);
            if (idx >= 0 && idx < bars.length) bars[idx] += s.durationMs / (float) Format.MINUTE;
            total += s.durationMs;
            if (s.completed) completedCount++;
            long[] day = byDay.get(Format.startOfDay(s.startAt));
            if (day == null) byDay.put(Format.startOfDay(s.startAt), day = new long[2]);
            day[0] += s.durationMs;
            if (s.completed) day[1]++;
        }

        focusLabel.setText("⏱ " + name + " 집중 시간");
        focusTotal.setText(Format.duration(total));
        if (prevName != null) {
            long prev = db.focusMs(prevFrom, from);
            long diff = total - prev;
            if (total == 0 && prev == 0) {
                focusCompare.setText("아직 기록이 없어요. 타이머로 집중을 시작해 보세요!");
            } else if (diff > 0) {
                focusCompare.setText(prevName + "보다 " + Format.duration(diff) + " 증가 ▲");
            } else if (diff < 0) {
                focusCompare.setText(prevName + "보다 " + Format.duration(-diff) + " 감소 ▼");
            } else {
                focusCompare.setText(prevName + "와 같아요");
            }
        } else {
            focusCompare.setText("지금까지 집중 완료 " + completedCount + "회 · 요일별 합계");
        }
        chart.setData(bars, labels, highlight);

        // 과제 완료율 (등록한 전체 과제 기준)
        List<Task> tasks = db.getTasks();
        int done = 0;
        for (Task t : tasks) if (t.completed) done++;
        int percent = tasks.isEmpty() ? 0 : Math.round(100f * done / tasks.size());
        rate.setText(percent + "%");
        rateBar.setProgress(percent);
        rateDetail.setText(tasks.isEmpty() ? "등록된 과제가 없습니다"
                : "전체 과제 " + tasks.size() + "개 중 " + done + "개 완료");

        // 날짜별 집중 기록 (최근 순)
        records.removeAllViews();
        LayoutInflater inf = LayoutInflater.from(requireContext());
        int n = 0;
        for (Map.Entry<Long, long[]> e : byDay.descendingMap().entrySet()) {
            if (n++ >= MAX_RECORDS) break;
            View row = inf.inflate(R.layout.item_record, records, false);
            ((TextView) row.findViewById(R.id.day)).setText(Format.shortDay(e.getKey()));
            ((TextView) row.findViewById(R.id.minutes)).setText(Format.duration(e.getValue()[0]));
            ((TextView) row.findViewById(R.id.count)).setText(
                    e.getValue()[1] > 0 ? "집중 완료 " + e.getValue()[1] + "회" : "");
            records.addView(row);
        }
        if (byDay.isEmpty()) {
            TextView none = new TextView(requireContext());
            none.setText(R.string.stats_records_empty);
            none.setTextColor(requireContext().getColor(R.color.text_sub));
            none.setPadding(0, 12, 0, 4);
            records.addView(none);
        }
    }
}
