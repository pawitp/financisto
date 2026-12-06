package ru.orangesoftware.financisto.activity;

import androidx.fragment.app.Fragment;

public class BudgetBlotterActivity extends SingleFragmentActivity {

    @Override
    protected Fragment createFragment() {
        return new BudgetBlotterFragment();
    }

}
