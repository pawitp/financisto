package ru.orangesoftware.financisto.activity;

import androidx.fragment.app.Fragment;

public class PayeeListActivity extends SingleFragmentActivity {

    @Override
    protected Fragment createFragment() {
        return new PayeeListFragment();
    }

}
