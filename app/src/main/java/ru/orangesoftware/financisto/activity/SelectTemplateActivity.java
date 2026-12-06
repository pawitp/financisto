package ru.orangesoftware.financisto.activity;

import androidx.fragment.app.Fragment;

public class SelectTemplateActivity extends SingleFragmentActivity {

    @Override
    protected Fragment createFragment() {
        return new SelectTemplateFragment();
    }

}
