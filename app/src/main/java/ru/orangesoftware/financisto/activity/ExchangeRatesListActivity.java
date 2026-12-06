package ru.orangesoftware.financisto.activity;

import androidx.fragment.app.Fragment;

public class ExchangeRatesListActivity extends SingleFragmentActivity {

    @Override
    protected Fragment createFragment() {
        return new ExchangeRatesListFragment();
    }

}
