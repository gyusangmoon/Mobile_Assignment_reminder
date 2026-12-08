package com.knu.deadline;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** (선택 기능) Canvas 개인 액세스 토큰을 입력받아 검증·저장하고 과제를 가져온다. */
public class TokenActivity extends AppCompatActivity {
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private TextView status, lmsStatus;
    private Button disconnect;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_token);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        EditText input = findViewById(R.id.token);
        Button save = findViewById(R.id.save);
        ProgressBar progress = findViewById(R.id.progress);
        status = findViewById(R.id.status);
        disconnect = findViewById(R.id.disconnect);
        lmsStatus = findViewById(R.id.lms_status);
        findViewById(R.id.lms_login).setOnClickListener(v ->
                startActivity(new android.content.Intent(this, LmsLoginActivity.class)));
        showStatus();

        disconnect.setOnClickListener(v -> {
            Store.setToken(this, null);
            Store.setLearningxToken(this, null);
            android.webkit.CookieManager.getInstance().removeAllCookies(null); // 앱 안 LMS 로그인도 해제
            ReminderScheduler.updatePeriodicSync(this);
            Toast.makeText(this, "연동을 해제했습니다. 가져온 과제는 목록에 남아 있습니다.",
                    Toast.LENGTH_LONG).show();
            showStatus();
        });

        save.setOnClickListener(v -> {
            String token = input.getText().toString().trim();
            if (token.isEmpty()) {
                input.setError("토큰을 입력하세요");
                return;
            }
            save.setEnabled(false);
            progress.setVisibility(View.VISIBLE);
            android.content.Context app = getApplicationContext();
            io.execute(() -> {
                String name = null, error = null;
                int added = 0;
                try {
                    name = new CanvasClient(token).fetchUserName();
                    Store.setToken(app, token);
                    added = SyncWorker.sync(app);
                } catch (CanvasClient.AuthException e) {
                    error = "토큰이 올바르지 않습니다";
                } catch (Exception e) {
                    error = name == null ? "연결 실패: " + e.getMessage()
                            : "연동은 되었지만 과제를 가져오지 못했습니다: " + e.getMessage();
                }
                final String n = name, err = error;
                final int count = added;
                main.post(() -> {
                    if (isFinishing()) return;
                    save.setEnabled(true);
                    progress.setVisibility(View.GONE);
                    ReminderScheduler.updatePeriodicSync(app);
                    if (err != null) {
                        Toast.makeText(this, err, Toast.LENGTH_LONG).show();
                        showStatus();
                    } else {
                        Toast.makeText(this, n + "님으로 연결되었습니다. 과제 " + count + "개를 가져왔습니다.",
                                Toast.LENGTH_LONG).show();
                        finish();
                    }
                });
            });
        });
    }

    private void showStatus() {
        boolean connected = Store.getToken(this) != null;
        disconnect.setVisibility(connected ? View.VISIBLE : View.GONE);
        if (connected) {
            long synced = Store.lastSync(this);
            String err = Store.lastError(this);
            String s = "● 연동됨" + (synced == 0 ? "" : " · 마지막 동기화 " + Format.dateTime(synced));
            if (err != null) s += "\n오류: " + err;
            status.setText(s);
            status.setVisibility(View.VISIBLE);
        } else {
            status.setVisibility(View.GONE);
        }
        if (Store.getLearningxToken(this) != null) {
            lmsStatus.setText("● 영상 학습 진행 상태 연동됨");
        } else if (Store.learningxExpired(this)) {
            lmsStatus.setText("로그인이 만료되었어요. 다시 로그인해 주세요.");
        } else {
            lmsStatus.setText("아직 로그인하지 않았어요.");
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        showStatus(); // LMS 로그인 화면에서 돌아왔을 때
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdown();
    }
}
