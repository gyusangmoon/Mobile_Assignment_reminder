package com.knu.deadline;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 타이머가 끝나는 시각에 AlarmManager가 깨우면 기록하고 종료 알림을 띄운다. */
public class TimerReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        TimerState.checkFinished(context.getApplicationContext());
    }
}
