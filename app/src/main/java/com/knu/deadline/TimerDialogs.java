package com.knu.deadline;

import android.content.Context;
import android.text.InputType;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** 집중 시간 / 휴식 시간 선택 대화상자 (홈·타이머 화면에서 같이 사용). */
public final class TimerDialogs {
    private static final int[] FOCUS_OPTIONS = {15, 25, 30, 45, 50, 60};
    private static final int[] BREAK_OPTIONS = {3, 5, 10, 15};

    private TimerDialogs() {}

    public static void chooseFocus(Context ctx, Runnable onChanged) {
        choose(ctx, "집중 시간 설정", FOCUS_OPTIONS, Store.focusMinutes(ctx), 180, minutes -> {
            Store.setFocusMinutes(ctx, minutes);
            TimerState.onDurationChanged(ctx);
            onChanged.run();
        });
    }

    public static void chooseBreak(Context ctx, Runnable onChanged) {
        choose(ctx, "휴식 시간 설정", BREAK_OPTIONS, Store.breakMinutes(ctx), 60, minutes -> {
            Store.setBreakMinutes(ctx, minutes);
            TimerState.onDurationChanged(ctx);
            onChanged.run();
        });
    }

    private interface OnMinutes {
        void picked(int minutes);
    }

    private static void choose(Context ctx, String title, int[] options, int current, int max,
                               OnMinutes cb) {
        String[] labels = new String[options.length + 1];
        int checked = options.length; // 목록에 없으면 '직접 입력'에 체크
        for (int i = 0; i < options.length; i++) {
            labels[i] = options[i] + "분";
            if (options[i] == current) checked = i;
        }
        labels[options.length] = checked == options.length ? "직접 입력 (" + current + "분)" : "직접 입력";

        new MaterialAlertDialogBuilder(ctx)
                .setTitle(title)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    d.dismiss();
                    if (which < options.length) cb.picked(options[which]);
                    else askCustom(ctx, title, current, max, cb);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private static void askCustom(Context ctx, String title, int current, int max, OnMinutes cb) {
        EditText input = new EditText(ctx);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint("1 ~ " + max + "분");
        input.setText(String.valueOf(current));
        input.setSelectAllOnFocus(true);
        FrameLayout box = new FrameLayout(ctx);
        int pad = (int) (24 * ctx.getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input);

        new MaterialAlertDialogBuilder(ctx)
                .setTitle(title + " (분)")
                .setView(box)
                .setPositiveButton(R.string.ok, (d, w) -> {
                    int m;
                    try {
                        m = Integer.parseInt(input.getText().toString().trim());
                    } catch (NumberFormatException e) {
                        m = 0;
                    }
                    if (m < 1 || m > max) {
                        Toast.makeText(ctx, "1에서 " + max + " 사이로 입력하세요", Toast.LENGTH_SHORT).show();
                    } else {
                        cb.picked(m);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
