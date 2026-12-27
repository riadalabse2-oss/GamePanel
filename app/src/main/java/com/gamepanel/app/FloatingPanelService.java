package com.gamepanel.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.net.Uri;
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
    private static final int NOTIFICATION_ID = 101;

    private WindowManager windowManager;
    private View handleView;
    private View panelView;
    private WindowManager.LayoutParams handleParams;
    private WindowManager.LayoutParams panelParams;
    private boolean isPanelOpen = false;
    private boolean isHandleAdded = false;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        startForegroundNotification();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "فعّل إذن الظهور فوق التطبيقات أولاً", Toast.LENGTH_SHORT).show();
            stopSelf();
            return;
        }

        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (windowManager == null) {
            stopSelf();
            return;
        }

        setupHandle();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!isHandleAdded && windowManager != null) {
            setupHandle();
        }
        return START_STICKY;
    }

    private void startForegroundNotification() {
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager != null) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Game Smart Panel",
                    NotificationManager.IMPORTANCE_LOW
            );
            manager.createNotificationChannel(channel);
        }

        Notification.Builder builder = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        Notification notification = builder
                .setContentTitle("Smart Panel")
                .setContentText("Active over games")
                .setSmallIcon(android.R.drawable.ic_menu_manage)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private int getOverlayType() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        }
        return WindowManager.LayoutParams.TYPE_PHONE;
    }

    private void setupHandle() {
        if (isHandleAdded || windowManager == null) return;

        try {
            handleView = LayoutInflater.from(this).inflate(R.layout.layout_edge_handle, null);
            if (handleView == null) return;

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
                private boolean moved = false;

                @Override
                public boolean onTouch(View v, MotionEvent event) {
                    switch (event.getActionMasked()) {
                        case MotionEvent.ACTION_DOWN:
                            initialTouchX = event.getRawX();
                            initialTouchY = event.getRawY();
                            initialY = handleParams.y;
                            openedBySwipe = false;
                            moved = false;
                            return true;

                        case MotionEvent.ACTION_MOVE:
                            float dx = event.getRawX() - initialTouchX;
                            float dy = event.getRawY() - initialTouchY;

                            if (Math.abs(dx) > 15 || Math.abs(dy) > 15) {
                                moved = true;
                            }

                            if (!openedBySwipe && dx < -65) {
                                openedBySwipe = true;
                                showPanel();
                                return true;
                            }

                            if (Math.abs(dy) > 10 && windowManager != null && handleView != null) {
                                handleParams.y = initialY + (int) dy;
                                try {
                                    windowManager.updateViewLayout(handleView, handleParams);
                                } catch (Exception ignored) {
                                }
                            }
                            return true;

                        case MotionEvent.ACTION_UP:
                            if (!openedBySwipe && !moved) {
                                togglePanel();
                            }
                            return true;

                        default:
                            return false;
                    }
                }
            });

            windowManager.addView(handleView, handleParams);
            isHandleAdded = true;
        } catch (Exception e) {
            isHandleAdded = false;
            Toast.makeText(this, "تعذر إظهار أيقونة اللوحة", Toast.LENGTH_SHORT).show();
        }
    }

    private void togglePanel() {
        if (isPanelOpen) {
            hidePanel();
        } else {
            showPanel();
        }
    }

    private void showPanel() {
        if (isPanelOpen || windowManager == null) return;

        try {
            panelView = LayoutInflater.from(this).inflate(R.layout.layout_floating_panel, null);
            if (panelView == null) return;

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

            if (btnVolDown != null) {
                btnVolDown.setOnClickListener(v -> {
                    if (audioManager != null) {
                        audioManager.adjustStreamVolume(
                                AudioManager.STREAM_MUSIC,
                                AudioManager.ADJUST_LOWER,
                                AudioManager.FLAG_SHOW_UI
                        );
                    }
                });
            }

            if (btnVolUp != null) {
                btnVolUp.setOnClickListener(v -> {
                    if (audioManager != null) {
                        audioManager.adjustStreamVolume(
                                AudioManager.STREAM_MUSIC,
                                AudioManager.ADJUST_RAISE,
                                AudioManager.FLAG_SHOW_UI
                        );
                    }
                });
            }

            if (btnLock != null) {
                btnLock.setOnClickListener(v -> {
                    LockAccessibilityService lockService = LockAccessibilityService.getInstance();
                    if (lockService != null) {
                        hidePanel();
                        boolean ok = lockService.lockScreenNow();
                        if (!ok) {
                            Toast.makeText(this, "قفل الشاشة يتطلب أندرويد 9 فأحدث", Toast.LENGTH_SHORT).show();
                        }
                    } else {
                        Toast.makeText(this, "فعّل خدمة إمكانية الوصول أولاً", Toast.LENGTH_SHORT).show();
                    }
                });
            }

            if (btnClose != null) {
                btnClose.setOnClickListener(v -> hidePanel());
            }

            if (seekBrightness != null) {
                seekBrightness.setMax(255);
                try {
                    int currentBrightness = Settings.System.getInt(
                            getContentResolver(),
                            Settings.System.SCREEN_BRIGHTNESS
                    );
                    seekBrightness.setProgress(currentBrightness);
                } catch (Settings.SettingNotFoundException ignored) {
                }

                seekBrightness.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                        if (!fromUser) return;
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.System.canWrite(FloatingPanelService.this)) {
                            Toast.makeText(FloatingPanelService.this, "فعّل إذن تعديل إعدادات النظام", Toast.LENGTH_SHORT).show();
                            openWriteSettingsPage();
                            return;
                        }
                        try {
                            Settings.System.putInt(
                                    getContentResolver(),
                                    Settings.System.SCREEN_BRIGHTNESS,
                                    progress
                            );
                        } catch (Exception ignored) {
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

            windowManager.addView(panelView, panelParams);
            isPanelOpen = true;
        } catch (Exception e) {
            panelView = null;
            isPanelOpen = false;
            Toast.makeText(this, "تعذر فتح اللوحة العائمة", Toast.LENGTH_SHORT).show();
        }
    }

    private void openWriteSettingsPage() {
        try {
            Intent intent = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS);
            intent.setData(Uri.parse("package:" + getPackageName()));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception ignored) {
        }
    }

    private void hidePanel() {
        if (isPanelOpen && panelView != null && windowManager != null) {
            try {
                windowManager.removeView(panelView);
            } catch (Exception ignored) {
            }
        }
        panelView = null;
        isPanelOpen = false;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        hidePanel();
        if (isHandleAdded && handleView != null && windowManager != null) {
            try {
                windowManager.removeView(handleView);
            } catch (Exception ignored) {
            }
        }
        handleView = null;
        isHandleAdded = false;
    }
}
