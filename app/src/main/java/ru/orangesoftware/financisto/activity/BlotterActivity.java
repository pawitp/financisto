package ru.orangesoftware.financisto.activity;

import androidx.fragment.app.Fragment;

public class BlotterActivity extends SingleFragmentActivity {

    @Override
    protected Fragment createFragment() {
        return new BlotterFragment();
    }

}
