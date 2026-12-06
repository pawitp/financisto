package ru.orangesoftware.financisto.activity;

import androidx.fragment.app.Fragment;

public class ProjectListActivity extends SingleFragmentActivity {

    @Override
    protected Fragment createFragment() {
        return new ProjectListFragment();
    }

}
