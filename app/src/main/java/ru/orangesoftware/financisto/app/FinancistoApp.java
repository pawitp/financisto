package ru.orangesoftware.financisto.app;

import android.app.Activity;
import android.app.Application;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.os.Bundle;

import androidx.activity.ComponentActivity;
import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;

import ru.orangesoftware.financisto.utils.MyPreferences;

public class FinancistoApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        AppCompatDelegate.setDefaultNightMode(MyPreferences.getNightMode(this));
        MyPreferences.migrateUiLanguage(this);
        registerActivityLifecycleCallbacks(new EdgeToEdgeCallbacks());
    }

    /**
     * Draws full-screen activities behind transparent system bars on every supported
     * Android version, as Android 15+ does for apps targeting SDK 35+. The AppCompat
     * window decor (fitsSystemWindows) keeps the content clear of the bars and the IME.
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
