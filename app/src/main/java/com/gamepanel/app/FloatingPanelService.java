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
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.Toast;

public class FloatingPanelService extends Service {

    private static final String CHANNEL_ID = "game_panel_channel";
    private WindowManager windowManager;
    private View handleView;
    private View panelView;
    private WindowManager.LayoutParams handleParams;
    private WindowManager.LayoutParams panelParams;
    private boolean isPanelOpen = false;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        startForegroundNotification();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        setupHandle();
    }

    private void startForegroundNotification() {
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Game Smart Panel",
                    NotificationManager.IMPORTANCE_LOW
            );
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        Notification notification = builder
                .setContentTitle("Smart Panel")
                .setContentText("Active over games")
                .setSmallIcon(android.R.drawable.ic_menu_manage)
                .build();

        startForeground(101, notification);
    }

    private int getOverlayType() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
    }

    private void setupHandle() {
        handleView = LayoutInflater.from(this).inflate(R.layout.layout_edge_handle, null);

        handleParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                getOverlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
        );
        handleParams.gravity = Gravity.END | Gravity.CENTER_VERTICAL;

        handleView.setOnTouchListener(new View.OnTouchListener() {
            private float initialTouchX;
            private float initialTouchY;
            private int initialY;
            private boolean openedBySwipe = false;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        initialY = handleParams.y;
                        openedBySwipe = false;
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        float dx = initialTouchX - event.getRawX();
                        float dy = event.getRawY() - initialTouchY;

                        if (!openedBySwipe && dx > 65) {
                            openedBySwipe = true;
                            showPanel();
                            return true;
                        }

                        if (Math.abs(dy) > 10) {
                            handleParams.y = initialY + (int) dy;
                            windowManager.updateViewLayout(handleView, handleParams);
                        }
                        return true;

                    case MotionEvent.ACTION_UP:
                        if (!openedBySwipe
                                && Math.abs(event.getRawX() - initialTouchX) < 15
                                && Math.abs(event.getRawY() - initialTouchY) < 15) {
                            showPanel();
                        }
                        return true;
                }
                return false;
            }
        });

        windowManager.addView(handleView, handleParams);
    }

    private void showPanel() {
        if (isPanelOpen) return;

        panelView = LayoutInflater.from(this).inflate(R.layout.layout_floating_panel, null);
        panelParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                getOverlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );
        panelParams.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        panelParams.x = 24;

        AudioManager audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);

        Button btnVolDown = panelView.findViewById(R.id.btn_vol_down);
        Button btnVolUp = panelView.findViewById(R.id.btn_vol_up);
        Button btnLock = panelView.findViewById(R.id.btn_lock_screen);
        Button btnClose = panelView.findViewById(R.id.btn_close_panel);
        SeekBar seekBrightness = panelView.findViewById(R.id.seek_brightness);

        btnVolDown.setOnClickListener(v -> {
            if (audioManager != null) {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
            }
        });

        btnVolUp.setOnClickListener(v -> {
            if (audioManager != null) {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
            }
        });

        btnLock.setOnClickListener(v -> {
            LockAccessibilityService lockService = LockAccessibilityService.getInstance();
            if (lockService != null) {
                hidePanel();
                lockService.lockScreenNow();
            } else {
                Toast.makeText(this, "Enable Accessibility Service first", Toast.LENGTH_SHORT).show();
            }
        });

        btnClose.setOnClickListener(v -> hidePanel());

        try {
            int currentBrightness = Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS);
            seekBrightness.setProgress(currentBrightness);
        } catch (Settings.SettingNotFoundException ignored) {
        }

        seekBrightness.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.System.canWrite(FloatingPanelService.this)) {
                    Toast.makeText(FloatingPanelService.this, "Allow Modify System Settings", Toast.LENGTH_SHORT).show();
                    return;
                }
                Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, progress);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        windowManager.addView(panelView, panelParams);
        isPanelOpen = true;
    }

    private void hidePanel() {
        if (isPanelOpen && panelView != null) {
            windowManager.removeView(panelView);
            panelView = null;
            isPanelOpen = false;
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        hidePanel();
        if (handleView != null) {
            windowManager.removeView(handleView);
            handleView = null;
        }
    }
}
