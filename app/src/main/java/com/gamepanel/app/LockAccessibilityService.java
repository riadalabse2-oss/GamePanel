package com.gamepanel.app;

import android.accessibilityservice.AccessibilityService;
import android.os.Build;
import android.view.accessibility.AccessibilityEvent;

public class LockAccessibilityService extends AccessibilityService {
    private static volatile LockAccessibilityService instance;

    private static volatile LockAccessibilityService instance;

    public static LockAccessibilityService getInstance() {
        return instance;
    }

    @Override
    public void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // لا نحتاج لمعالجة أحداث هنا
    }

    @Override
    public void onInterrupt() {
        // إيقاف مؤقت من النظام
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (instance == this) {
            instance = null;
        }
    }

    
    public static boolean lockScreenNow() {
        LockAccessibilityService svc = instance;
        if (svc == null) return false;
        return svc.performLockScreen();
    }

    private boolean performLockScreen() {

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
        }
        return false;
    }
}
