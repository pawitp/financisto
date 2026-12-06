package ru.orangesoftware.financisto.activity;

import androidx.fragment.app.Fragment;

public class AttributeListActivity extends SingleFragmentActivity {

    @Override
    protected Fragment createFragment() {
        return new AttributeListFragment();
    }

}
