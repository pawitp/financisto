package ru.orangesoftware.financisto.activity;

import androidx.fragment.app.Fragment;

public class CategorySelectorActivity extends SingleFragmentActivity {

    @Override
    protected Fragment createFragment() {
        return new CategorySelectorFragment();
    }

}
