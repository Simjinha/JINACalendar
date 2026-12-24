package kr.nago.calendar;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.Application;
import android.app.Service;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.BroadcastReceiver;
import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.RemoteViewsService;
import java.io.File;
import java.nio.file.Files;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/**
 * 매니페스트에 적힌 이름만으로 앱을 켜 본다. R8로 줄인 코드에 대고 돌린다(tools/smoke_offline.sh).
 * 코틀린 라이브러리도 줄어든 것만 쓰도록 자바로 적었다.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "ko-rKR-w400dp-h860dp-420dpi")
public class SmokeTest {
    private final String today = LocalDate.now().toString();

    private Application app() { return RuntimeEnvironment.getApplication(); }
    private String file() throws Exception { return new String(Files.readAllBytes(new File(app().getFilesDir(), "events.json").toPath())); }
    @SuppressWarnings("unchecked") private <T> Class<T> cls(String n) throws Exception { return (Class<T>) Class.forName("kr.nago.calendar." + n); }
    private void idle() { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(800)); }
    private Activity open(String n, Intent i) throws Exception { Activity a = Robolectric.buildActivity(this.<Activity>cls(n), i).setup().get(); idle(); return a; }
    private void collect(View v, List<View> out) { out.add(v); if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) collect(((ViewGroup) v).getChildAt(i), out); }
    private List<View> views(Activity a) { List<View> l = new ArrayList<>(); collect(a.getWindow().getDecorView(), l); return l; }
    private View find(Activity a, String s, boolean first) {
        View hit = null;
        for (View v : views(a)) if (s.contentEquals(v.getContentDescription() == null ? "" : v.getContentDescription()) && v.hasOnClickListeners()) { hit = v; if (first) break; }
        return hit;
    }
    private void press(Activity a, String s, boolean first) { View v = find(a, s, first); assertNotNull(s + " 단추가 없음", v); v.performClick(); idle(); }
    private void press(Activity a, String s) { press(a, s, false); }
    private void type(Activity a, String s) { EditText e = null; for (View v : views(a)) if (v instanceof EditText) e = (EditText) v; e.setText(s); }
    private void send(String n, Intent i) throws Exception { this.<BroadcastReceiver>cls(n).getDeclaredConstructor().newInstance().onReceive(app(), i); }

    /** 위젯 진하기 막대를 손가락처럼 끌고 놓는다 */
    private void slide(Activity a, float from, float to) {
        View v = null; for (View x : views(a)) if ("유리 진하기".contentEquals(x.getContentDescription() == null ? "" : x.getContentDescription())) v = x;
        assertNotNull(v); v.requestRectangleOnScreen(new android.graphics.Rect(0, 0, v.getWidth(), v.getHeight()), true); idle();
        int[] at = new int[2]; v.getLocationInWindow(at); float y = at[1] + v.getHeight() / 2f; long t = android.os.SystemClock.uptimeMillis(); View d = a.getWindow().getDecorView();
        float[] xs = {from, from, (from + to) / 2, to, to}; int[] acts = {0, 2, 2, 2, 1};
        for (int i = 0; i < xs.length; i++) { android.view.MotionEvent e = android.view.MotionEvent.obtain(t, t + 16 * i, acts[i], at[0] + v.getWidth() * xs[i], y, 0); d.dispatchTouchEvent(e); e.recycle(); }
        idle(); d.requestLayout(); idle(); d.draw(new android.graphics.Canvas(android.graphics.Bitmap.createBitmap(d.getWidth(), d.getHeight(), android.graphics.Bitmap.Config.ARGB_8888)));
    }

    @Test public void walk() throws Exception {
        assertEquals("kr.nago.calendar.App", app().getClass().getName());
        Activity a = open("ui.MainActivity", new Intent());
        for (String s : new String[]{"매주 월요일 회의 10시", "내일 병원 10시", "빨래", "매월 31일 월세"}) { press(a, "할일 추가"); type(a, s); press(a, "추가"); }
        assertEquals(5, file().split("\"title\"").length); assertTrue(file().contains("weekly"));
        press(a, "빨래 완료하기"); assertTrue(file().contains("\"once\":true"));
        press(a, "회의 열기", true); press(a, "매년"); press(a, "함께"); press(a, "저장"); assertTrue(file(), file().contains("yearly") && file().contains("shared"));
        for (String t : new String[]{"달력", "통계", "설정"}) press(a, t);
        for (String t : new String[]{"화이트", "소프트 뉴모피즘", "컬러 대시보드", "프로스트 클라우드", "스모크 글래스", "비전 글래스", "플래너 글래스"}) {
            Activity b = open("ui.MainActivity", new Intent().putExtra("tab", "SET")); View v = find(b, t + " 테마", true); assertNotNull(t, v); v.performClick(); idle(); b.finish();
            for (String tab : new String[]{"TODAY", "CAL", "STATS"}) open("ui.MainActivity", new Intent().putExtra("tab", tab)).finish();
        }
        open("ui.MainActivity", new Intent().putExtra("weather", true)).finish(); open("ui.MainActivity", new Intent().putExtra("day", today)).finish();
        open("ui.PopupActivity", new Intent().putExtra("list", true)).finish();
        Activity c = open("ui.WidgetConfigActivity", new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 7)); press(c, "바늘 시계"); press(c, "밝은 글자"); slide(c, .9f, .3f); slide(c, .2f, .6f); press(c, "완료"); assertEquals(Activity.RESULT_OK, shadowOf(c).getResultCode());
    }

    @Test public void widgets() throws Exception {
        AppWidgetManager m = AppWidgetManager.getInstance(app());
        for (String n : new String[]{"All", "Clock", "Month", "Todo", "Music", "Wheel", "Tape"}) {
            int id = shadowOf(m).createWidget(this.<AppWidgetProvider>cls("widget." + n + "Widget"), n.equals("All") ? R.layout.w_all : R.layout.w_solo);
            Thread.sleep(1200); idle();
            assertNotNull(n, shadowOf(m).getViewFor(id).findViewById(n.equals("Clock") ? R.id.s_clock : n.equals("Month") ? R.id.s_cal : n.equals("Todo") ? R.id.s_todo : R.id.s_music));
        }
        send("widget.WidgetActions", new Intent("month").putExtra("id", 1).putExtra("arg", "2027-02")); send("widget.WidgetActions", new Intent("music").putExtra("id", 1).putExtra("arg", "NEXT"));
        RemoteViewsService s = (RemoteViewsService) Robolectric.buildService(this.<Service>cls("widget.TodoService")).create().get();
        RemoteViewsService.RemoteViewsFactory f = s.onGetViewFactory(new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 1)); f.onDataSetChanged(); assertTrue(f.getCount() >= 0);
        for (String x : new String[]{Intent.ACTION_BOOT_COMPLETED, "kr.nago.calendar.ALARM"}) send("remind.AlarmReceiver", new Intent(x));
    }
}
