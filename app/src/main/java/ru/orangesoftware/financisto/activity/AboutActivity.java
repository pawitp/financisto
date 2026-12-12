/*
 * Copyright (c) 2011 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 */

package ru.orangesoftware.financisto.activity;

import ru.orangesoftware.financisto.databinding.AboutBinding;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.webkit.WebView;

import com.google.android.material.tabs.TabLayout;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.utils.Utils;

public class AboutActivity extends BaseActivity {

    private AboutBinding binding;

    private static final String[] PAGES = {
            "file:///android_asset/whatsnew.htm",
            "http://financisto.com/privacy.html",
            "file:///android_asset/gpl-2.0-standalone.htm",
            "file:///android_asset/about.htm",
    };
    private static final int[] TITLES = {R.string.whats_new, R.string.privacy_policy, R.string.license, R.string.about};
    private static final int[] ICONS = {R.drawable.ic_about_whats_new, R.drawable.ic_about_privacy, R.drawable.ic_about_license, R.drawable.ic_about_info};

    private WebView webView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("Financisto (" + getAppVersion(this) + ")");

        binding = AboutBinding.inflate(getLayoutInflater(), findViewById(android.R.id.content), false);
        setContentView(binding.getRoot());
        TabLayout tabs = binding.tabs;
        for (int i = 0; i < TITLES.length; i++) {
            tabs.addTab(tabs.newTab().setText(TITLES[i]).setIcon(ICONS[i]));
        }
        webView = binding.webView;
        webView.setBackgroundColor(getColor(R.color.ui_background));

        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                showPage(tab.getPosition());
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });
        showPage(0);
    }

    private void showPage(int index) {
        webView.loadUrl(PAGES[index]);
    }

    public static String getAppVersion(Context context) {
        try {
            PackageInfo info = Utils.getPackageInfo(context);
            return "v. " + info.versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

}
