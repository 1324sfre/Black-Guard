package com.example.blackguard;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.Toast;

public class MainActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "请打开\"显示在其他应用上层\"开关，然后返回", Toast.LENGTH_LONG).show();
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
            startActivity(i);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Settings.canDrawOverlays(this)) {
            Intent i = new Intent(this, GuardService.class);
            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(i);
            } else {
                startService(i);
            }
            moveTaskToBack(true);
        }
    }

    public static class GuardService extends Service {
        private WindowManager wm;
        private View block;
        private boolean shown = false;

        @Override
        public void onCreate() {
            super.onCreate();
            wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        }

        @Override
        public int onStartCommand(Intent intent, int flags, int startId) {
            if (shown) return START_STICKY;
            NotificationChannel ch = new NotificationChannel("guard", "黑幕运行中", NotificationManager.IMPORTANCE_MIN);
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.createNotificationChannel(ch);
            Notification n = new Notification.Builder(this, "guard")
                    .setSmallIcon(android.R.drawable.ic_menu_view)
                    .setContentTitle("黑幕运行中")
                    .setContentText("长按黑幕约1秒可关闭")
                    .setOngoing(true)
                    .build();
            startForeground(1, n);
            addBlock();
            shown = true;
            return START_STICKY;
        }

        private void addBlock() {
            DisplayMetrics dm = new DisplayMetrics();
            wm.getDefaultDisplay().getRealMetrics(dm);
            // ★★★ 闯关任务：改下面这一行里的 0.90 ★★★
            int w = (int) (dm.widthPixels * 0.90);
            int h = w;
            final int centerX = (dm.widthPixels - w) / 2;
            final int centerY = (dm.heightPixels - h) / 2;
            block = new View(this);
            block.setBackgroundColor(0xFF000000);
            final WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                    w, h,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                    PixelFormat.OPAQUE);
            p.gravity = Gravity.TOP | Gravity.START;
            p.x = centerX;
            p.y = centerY;
            final int slop = ViewConfiguration.get(this).getScaledTouchSlop();
            final Handler h2 = new Handler(Looper.getMainLooper());
            block.setOnTouchListener(new View.OnTouchListener() {
                float downX, downY;
                int startX, startY;
                long downTime, lastTap = 0;
                int taps = 0;
                boolean moved = false;
                final Runnable longPress = new Runnable() {
                    @Override public void run() { close(); }
                };
                @Override
                public boolean onTouch(View v, MotionEvent e) {
                    switch (e.getActionMasked()) {
                        case MotionEvent.ACTION_DOWN:
                            downX = e.getRawX(); downY = e.getRawY();
                            startX = p.x; startY = p.y;
                            downTime = System.currentTimeMillis();
                            moved = false;
                            h2.postDelayed(longPress, 650);
                            return true;
                        case MotionEvent.ACTION_MOVE:
                            float dx = e.getRawX() - downX;
                            float dy = e.getRawY() - downY;
                            if (Math.abs(dx) > slop || Math.abs(dy) > slop) {
                                moved = true;
                                h2.removeCallbacks(longPress);
                            }
                            if (moved) {
                                p.x = startX + (int) dx;
                                p.y = startY + (int) dy;
                                wm.updateViewLayout(block, p);
                            }
                            return true;
                        case MotionEvent.ACTION_UP:
                            h2.removeCallbacks(longPress);
                            if (!moved && System.currentTimeMillis() - downTime < 300) {
                                long now = System.currentTimeMillis();
                                taps = (now - lastTap < 450) ? taps + 1 : 1;
                                lastTap = now;
                                if (taps >= 3) {
                                    taps = 0;
                                    p.x = centerX; p.y = centerY;
                                    wm.updateViewLayout(block, p);
                                }
                            }
                            return true;
                        case MotionEvent.ACTION_CANCEL:
                            h2.removeCallbacks(longPress);
                            return true;
                    }
                    return false;
                }
            });
            wm.addView(block, p);
        }

        private void close() {
            if (shown) {
                shown = false;
                wm.removeView(block);
                Toast.makeText(this, "黑幕已关闭", Toast.LENGTH_SHORT).show();
                stopForeground(true);
                stopSelf();
            }
        }

        @Override
        public void onDestroy() {
            if (shown) { wm.removeView(block); shown = false; }
            super.onDestroy();
        }

        @Override
        public IBinder onBind(Intent intent) { return null; }
    }
}
