package ru.orangesoftware.financisto.activity;

import androidx.fragment.app.Fragment;

public class TemplatesListActivity extends SingleFragmentActivity {

    @Override
    protected Fragment createFragment() {
        return new TemplatesListFragment();
    }

}
