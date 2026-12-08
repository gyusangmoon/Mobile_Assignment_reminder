package com.knu.deadline;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import com.google.android.material.appbar.MaterialToolbar;

/**
 * 앱 안에서 공주대 LMS에 직접 로그인하는 화면 (영상 '학습 진행 상태' 확인용).
 * 사용자가 학교 로그인 화면에서 직접 로그인하면, LMS가 '주차학습'용으로 발급하는
 * 접속 토큰(xn_api_token 쿠키)을 기기 안에 암호화해 저장한다. 비밀번호는 앱이 보거나 저장하지 않는다.
 */
public class LmsLoginActivity extends AppCompatActivity {
    private static final String COOKIE = "xn_api_token";
    private static final int MAX_CHECKS = 8;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WebView web;
    private boolean triedWeeklyPage = false;
    private boolean done = false;
    private int checks = 0;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 레이아웃 파일 없이 코드로: 툴바 + 안내 + 웹뷰
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        MaterialToolbar toolbar = new MaterialToolbar(this);
        toolbar.setTitle("LMS 로그인");
        root.addView(toolbar);
        TextView help = new TextView(this);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        help.setPadding(pad, pad / 2, pad, pad / 2);
        help.setText("학교 통합 로그인으로 직접 로그인하세요. 로그인되면 자동으로 닫히고, "
                + "영상강의의 학습 진행 상태(완료 여부)를 가져옵니다. 비밀번호는 앱에 저장되지 않아요.");
        help.setTextColor(getColor(R.color.text_sub));
        root.addView(help);
        web = new WebView(this);
        root.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);

        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true); // 통합 로그인(다른 주소)을 거쳐 돌아오므로

        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return false; // 학교 로그인 흐름은 앱 안에서 그대로
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                if (url != null && url.startsWith(CanvasClient.BASE) && !url.contains("/login")) {
                    checks = 0;
                    checkToken();
                }
            }
        });
        web.loadUrl(CanvasClient.BASE + "/");
    }

    /** 로그인 후 토큰 쿠키가 생겼는지 1초 간격으로 확인. 없으면 주차학습 화면을 한 번 열어 발급받는다. */
    private void checkToken() {
        if (done || isFinishing()) return;
        String token = readCookie(CookieManager.getInstance().getCookie(CanvasClient.BASE));
        if (token != null) {
            done = true;
            Store.setLearningxToken(this, token);
            WorkManager.getInstance(this).enqueue(new OneTimeWorkRequest.Builder(SyncWorker.class).build());
            Toast.makeText(this, "로그인되었습니다. 영상 학습 상태를 가져옵니다.", Toast.LENGTH_LONG).show();
            setResult(RESULT_OK);
            finish();
            return;
        }
        if (++checks < MAX_CHECKS) {
            handler.postDelayed(this::checkToken, 1000);
        } else if (!triedWeeklyPage) {
            triedWeeklyPage = true;
            openWeeklyPage();
        }
    }

    /** 수강 과목 하나의 '주차학습' 메뉴를 열면 LMS가 토큰을 발급한다. */
    private void openWeeklyPage() {
        String js = "(async()=>{try{"
                + "const j=async u=>JSON.parse((await (await fetch(u,{headers:{Accept:'application/json'}})).text()).replace(/^while\\(1\\);/,''));"
                + "const cs=await j('/api/v1/courses?enrollment_state=active&per_page=50');"
                + "for(const c of cs){const tabs=await j('/api/v1/courses/'+c.id+'/tabs');"
                + "const t=tabs.find(x=>(x.label||'').indexOf('주차학습')>=0);"
                + "if(t){location.href=t.html_url;return;}}"
                + "}catch(e){}})()";
        web.evaluateJavascript(js, null);
    }

    private static String readCookie(String cookies) {
        if (cookies == null) return null;
        for (String part : cookies.split(";")) {
            String p = part.trim();
            if (p.startsWith(COOKIE + "=")) {
                String v = p.substring(COOKIE.length() + 1);
                return v.isEmpty() ? null : v;
            }
        }
        return null;
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
