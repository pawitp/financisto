package ru.orangesoftware.financisto.activity;

import androidx.fragment.app.Fragment;

public class CategoryListActivity2 extends SingleFragmentActivity {

    @Override
    protected Fragment createFragment() {
        return new CategoryListFragment();
    }

}
