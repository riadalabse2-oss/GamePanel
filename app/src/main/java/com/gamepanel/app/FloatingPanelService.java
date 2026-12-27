package com.gamepanel.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.os.Build;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

public class FloatingPanelService extends Service {

    private static final String CHANNEL_ID = "gamepanel_overlay_channel";
    private static final int NOTIFICATION_ID = 1001;
    private static final long TIMER_DURATION_MS = 15L * 60L * 1000L;

    private WindowManager windowManager;
    private AudioManager audioManager;
    private View handleView;
    private View panelView;
    private WindowManager.LayoutParams handleParams;
    private WindowManager.LayoutParams panelParams;

    private boolean isPanelOpen = false;
    private boolean isTouchGuardActive = false;
    private int savedVolumeBeforeMute = -1;
    private CountDownTimer countDownTimer;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    public void onCreate() {
        super.onCreate();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);

        startForegroundSafe();

        if (!canDrawOverlaysSafe()) {
            showToast("يلزم تفعيل إذن الظهور فوق التطبيقات");
            stopSelf();
            return;
        }

        setupEdgeHandle();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!canDrawOverlaysSafe()) {
            showToast("إذن الظهور فوق التطبيقات غير مفعّل");
            stopSelf();
            return START_NOT_STICKY;
        }
        if (handleView == null) {
            setupEdgeHandle();
        }
        return START_STICKY;
    }

    private void startForegroundSafe() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID,
                        getString(R.string.app_name),
                        NotificationManager.IMPORTANCE_LOW
                );
                nm.createNotificationChannel(channel);
            }
            Notification notification = new Notification.Builder(this, CHANNEL_ID)
                    .setContentTitle(getString(R.string.app_name))
                    .setContentText("الخدمة العائمة نشطة")
                    .setSmallIcon(android.R.drawable.ic_menu_manage)
                    .build();
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private boolean canDrawOverlaysSafe() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return Settings.canDrawOverlays(this);
        }
        return true;
    }

    private int getOverlayWindowType() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        }
        return WindowManager.LayoutParams.TYPE_PHONE;
    }

    private void setupEdgeHandle() {
        if (windowManager == null) return;
        try {
            LayoutInflater inflater = LayoutInflater.from(this);
            handleView = inflater.inflate(R.layout.layout_edge_handle, null);

            handleParams = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    getOverlayWindowType(),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
            );
            handleParams.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
            handleParams.x = 0;
            handleParams.y = 0;

            attachEdgeGestureListener(handleView);
            windowManager.addView(handleView, handleParams);
        } catch (Exception e) {
            handleView = null;
            showToast("تعذر إظهار مقبض الحافة: " + e.getMessage());
        }
    }

    private void attachEdgeGestureListener(View target) {
        target.setOnTouchListener(new View.OnTouchListener() {
            private float initialTouchX = 0f;
            private float initialTouchY = 0f;
            private int initialParamY = 0;
            private boolean swipeTriggered = false;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (handleParams == null || windowManager == null) return false;

                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        initialParamY = handleParams.y;
                        swipeTriggered = false;
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        float dxFromEdge = initialTouchX - event.getRawX();
                        float dy = event.getRawY() - initialTouchY;

                        // سحب واضح من الجنب نحو الداخل لفتح اللوحة
                        if (!swipeTriggered && dxFromEdge > 65f && Math.abs(dy) < 90f) {
                            swipeTriggered = true;
                            togglePanel(true);
                            return true;
                        }

                        // تحريك عمودي للمقبض على الحافة فقط
                        if (Math.abs(dy) > 12f) {
                            handleParams.y = initialParamY + (int) dy;
                            try {
                                windowManager.updateViewLayout(handleView, handleParams);
                            } catch (Exception ignored) {
                            }
                        }
                        return true;

                    case MotionEvent.ACTION_UP:
                        float totalDx = Math.abs(event.getRawX() - initialTouchX);
                        float totalDy = Math.abs(event.getRawY() - initialTouchY);
                        if (!swipeTriggered && totalDx < 18f && totalDy < 18f) {
                            togglePanel(!isPanelOpen);
                        }
                        return true;
                }
                return false;
            }
        });
    }

    private void togglePanel(boolean open) {
        if (open) {
            showPanel();
        } else {
            hidePanel();
        }
    }

    private void showPanel() {
        if (isPanelOpen || panelView != null || windowManager == null) return;
        try {
            LayoutInflater inflater = LayoutInflater.from(this);
            panelView = inflater.inflate(R.layout.layout_floating_panel, null);

            panelParams = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    getOverlayWindowType(),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
            );
            panelParams.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
            panelParams.x = 24;
            panelParams.y = 0;

            bindPanelControls(panelView);
            windowManager.addView(panelView, panelParams);
            isPanelOpen = true;
        } catch (Exception e) {
            panelView = null;
            isPanelOpen = false;
            showToast("تعذر فتح اللوحة: " + e.getMessage());
        }
    }

    private void hidePanel() {
        if (panelView != null && windowManager != null) {
            try {
                windowManager.removeView(panelView);
            } catch (Exception ignored) {
            }
        }
        panelView = null;
        isPanelOpen = false;
    }

    private void bindPanelControls(View root) {
        Button btnVolDown = root.findViewById(R.id.btn_vol_down);
        Button btnVolUp = root.findViewById(R.id.btn_vol_up);
        Button btnMute = root.findViewById(R.id.btn_mute);
        SeekBar seekBrightness = root.findViewById(R.id.seek_brightness);
        Button btnTimer = root.findViewById(R.id.btn_timer);
        Button btnTouchGuard = root.findViewById(R.id.btn_touch_guard);
        Button btnLock = root.findViewById(R.id.btn_lock_screen);
        Button btnClose = root.findViewById(R.id.btn_close_panel);

        if (btnVolDown != null) {
            btnVolDown.setOnClickListener(v -> adjustMediaVolume(-1));
        }
        if (btnVolUp != null) {
            btnVolUp.setOnClickListener(v -> adjustMediaVolume(1));
        }
        if (btnMute != null) {
            btnMute.setOnClickListener(v -> toggleMute(btnMute));
        }
        if (seekBrightness != null) {
            seekBrightness.setProgress(getCurrentBrightnessSafe());
            seekBrightness.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (fromUser) {
                        setBrightnessSafe(progress);
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                }
            });
        }
        if (btnTimer != null) {
            btnTimer.setOnClickListener(v -> toggleTimer(btnTimer));
        }
        if (btnTouchGuard != null) {
            btnTouchGuard.setOnClickListener(v -> {
                isTouchGuardActive = !isTouchGuardActive;
                btnTouchGuard.setText(isTouchGuardActive ? "حظر مفعل" : getString(R.string.touch_guard));
                showToast(isTouchGuardActive
                        ? "وضع الحذر مفعّل (أندرويد يمنع حظر لمس التطبيقات الأخرى بالكامل)"
                        : "تم إيقاف وضع الحذر");
            });
        }
        if (btnLock != null) {
            btnLock.setOnClickListener(v -> {
                if (!LockAccessibilityService.lockScreenNow()) {
                    showToast("فعّل خدمة قفل الشاشة من إعدادات إمكانية الوصول");
                }
            });
        }
        if (btnClose != null) {
            btnClose.setOnClickListener(v -> hidePanel());
        }
    }

    private void adjustMediaVolume(int direction) {
        if (audioManager == null) return;
        try {
            audioManager.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    direction > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER,
                    AudioManager.FLAG_SHOW_UI
            );
        } catch (Exception e) {
            showToast("تعذر تعديل الصوت");
        }
    }

    private void toggleMute(Button btnMute) {
        if (audioManager == null) return;
        try {
            int current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
            if (current > 0) {
                savedVolumeBeforeMute = current;
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_SHOW_UI);
                btnMute.setText("إلغاء");
            } else {
                int target = savedVolumeBeforeMute > 0 ? savedVolumeBeforeMute : 5;
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI);
                btnMute.setText(getString(R.string.mute_toggle));
            }
        } catch (Exception e) {
            showToast("تعذر تبديل الكتم");
        }
    }

    private int getCurrentBrightnessSafe() {
        try {
            return Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
        } catch (Exception e) {
            return 128;
        }
    }

    private void setBrightnessSafe(int value) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.System.canWrite(this)) {
            showToast("فعّل إذن تعديل الإعدادات للتحكم بالسطوع");
            return;
        }
        try {
            int clamped = Math.max(5, Math.min(255, value));
            Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, clamped);
        } catch (Exception e) {
            showToast("تعذر تغيير السطوع");
        }
    }

    private void toggleTimer(Button btnTimer) {
        if (countDownTimer != null) {
            countDownTimer.cancel();
            countDownTimer = null;
            btnTimer.setText(getString(R.string.timer_toggle));
            showToast("تم إيقاف المؤقت");
            return;
        }

        countDownTimer = new CountDownTimer(TIMER_DURATION_MS, 60_000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                long mins = Math.max(1L, millisUntilFinished / 60_000L);
                btnTimer.setText(mins + "د");
            }

            @Override
            public void onFinish() {
                countDownTimer = null;
                btnTimer.setText(getString(R.string.timer_toggle));
                showToast("انتهى مؤقت 15 دقيقة");
                if (!LockAccessibilityService.lockScreenNow()) {
                    showToast("لم يتم القفل تلقائياً؛ فعّل خدمة إمكانية الوصول");
                }
            }
        }.start();
        showToast("بدأ مؤقت 15 دقيقة");
    }

    private void showToast(String msg) {
        mainHandler.post(() -> Toast.makeText(getApplicationContext(), msg, Toast.LENGTH_SHORT).show());
    }

    @Override
    public void onDestroy() {
        if (countDownTimer != null) {
            countDownTimer.cancel();
            countDownTimer = null;
        }
        hidePanel();
        if (handleView != null && windowManager != null) {
            try {
                windowManager.removeView(handleView);
            } catch (Exception ignored) {
            }
            handleView = null;
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
