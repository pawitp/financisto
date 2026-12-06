package ru.orangesoftware.financisto.activity;

import androidx.fragment.app.Fragment;

public class CurrencyListActivity extends SingleFragmentActivity {

    @Override
    protected Fragment createFragment() {
        return new CurrencyListFragment();
    }

}
