package ru.orangesoftware.financisto.activity;

import androidx.fragment.app.Fragment;

public class SplitsBlotterActivity extends SingleFragmentActivity {

    @Override
    protected Fragment createFragment() {
        return new SplitsBlotterFragment();
    }

}
