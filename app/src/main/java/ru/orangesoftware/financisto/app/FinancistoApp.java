package ru.orangesoftware.financisto.app;

import android.app.Activity;
import android.app.Application;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;

import androidx.activity.ComponentActivity;
import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import ru.orangesoftware.financisto.sync.SyncMonitor;
import ru.orangesoftware.financisto.utils.MyPreferences;

public class FinancistoApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        AppCompatDelegate.setDefaultNightMode(MyPreferences.getNightMode(this));
        MyPreferences.migrateUiLanguage(this);
        registerActivityLifecycleCallbacks(new EdgeToEdgeCallbacks());
        SyncMonitor.register(this);
    }

    /**
     * Draws full-screen activities behind transparent system bars on every supported
     * Android version, as Android 15+ does for apps targeting SDK 35+, and pads the AppCompat
     * window decor (action bar and content) so it stays clear of the bars, the display cutout
     * and, unless the activity pans, the IME.
     */
    private static class EdgeToEdgeCallbacks implements ActivityLifecycleCallbacks {

        @Override
        public void onActivityPreCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) {
            if (activity instanceof ComponentActivity && !isFloating(activity)) {
                // bar icons follow the activity's light/dark theme
                SystemBarStyle bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT);
                EdgeToEdge.enable((ComponentActivity) activity, bars, bars);
            }
        }

        @Override
        public void onActivityPostCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) {
            if (activity instanceof ComponentActivity && !isFloating(activity)) {
                // AppCompat's sub-decor places the action bar below the status bar itself, but when
                // the window is edge to edge it only passes the action bar height on to the content
                // as an inset. So the content view takes its top from the insets it receives, and
                // the other sides from the window's.
                View content = activity.findViewById(android.R.id.content);
                boolean pans = (activity.getWindow().getAttributes().softInputMode
                        & WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST) == WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN;
                int types = WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout();
                ViewCompat.setOnApplyWindowInsetsListener(content, (v, insets) -> {
                    WindowInsetsCompat window = ViewCompat.getRootWindowInsets(v);
                    Insets sides = (window != null ? window : insets)
                            .getInsets(pans ? types : types | WindowInsetsCompat.Type.ime());
                    v.setPadding(sides.left, insets.getInsets(types).top, sides.right, sides.bottom);
                    return WindowInsetsCompat.CONSUMED;
                });
                ViewCompat.requestApplyInsets(content);
            }
        }

        private static boolean isFloating(Activity activity) {
            TypedArray a = activity.getTheme().obtainStyledAttributes(new int[]{android.R.attr.windowIsFloating});
            try {
                return a.getBoolean(0, false);
            } finally {
                a.recycle();
            }
        }

        @Override
        public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) {
        }

        @Override
        public void onActivityStarted(@NonNull Activity activity) {
        }

        @Override
        public void onActivityResumed(@NonNull Activity activity) {
        }

        @Override
        public void onActivityPaused(@NonNull Activity activity) {
        }

        @Override
        public void onActivityStopped(@NonNull Activity activity) {
        }

        @Override
        public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle outState) {
        }

        @Override
        public void onActivityDestroyed(@NonNull Activity activity) {
        }
    }
}
