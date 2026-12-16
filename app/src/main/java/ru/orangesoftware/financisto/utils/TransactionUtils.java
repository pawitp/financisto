package ru.orangesoftware.financisto.utils;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ListAdapter;
import android.widget.TextView;

import androidx.annotation.NonNull;

import java.util.List;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.adapter.MyEntityAdapter;
import ru.orangesoftware.financisto.db.MyEntityManager;
import ru.orangesoftware.financisto.icons.EntityIcon;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.model.Project;

public class TransactionUtils {

    /** Accounts to pick from, each with its icon. The item id is the account's id. */
    public static ListAdapter createAccountAdapter(Context context, List<Account> accounts) {
        return new AccountAdapter(context, accounts);
    }

    public static ListAdapter createProjectAdapter(Context context, List<Project> projects) {
        return new ProjectAdapter(context, R.layout.select_dialog_singlechoice_item, projects);
    }

    /** Currencies to pick from, by name. The item id is the currency's id. */
    public static MyEntityAdapter<Currency> createCurrencyAdapter(Context context, List<Currency> currencies) {
        return new MyEntityAdapter<>(context, R.layout.select_dialog_singlechoice_item, android.R.id.text1, currencies);
    }

    public static ProjectAdapter projectFilterAdapter(Context context, MyEntityManager em) {
        return new ProjectAdapter(context, android.R.layout.simple_dropdown_item_1line, em.getAllActiveProjectsList());
    }

    private static class AccountAdapter extends MyEntityAdapter<Account> {
        AccountAdapter(Context context, List<Account> accounts) {
            super(context, R.layout.select_dialog_singlechoice_item, android.R.id.text1, accounts);
        }

        @NonNull
        @Override
        public View getView(int position, View convertView, @NonNull ViewGroup parent) {
            View row = super.getView(position, convertView, parent);
            TextView title = row.findViewById(android.R.id.text1);
            Account account = getItem(position);
            title.setText(EntityIcon.label(getContext(), EntityIcon.account(account), account.title));
            return row;
        }
    }

    public static class ProjectAdapter extends MyEntityAdapter<Project> {
        ProjectAdapter(Context context, int resource, List<Project> projects) {
            super(context, resource, android.R.id.text1, projects);
        }

        @NonNull
        @Override
        public View getView(int position, View convertView, @NonNull ViewGroup parent) {
            View row = super.getView(position, convertView, parent);
            TextView title = row.findViewById(android.R.id.text1);
            title.setText(EntityIcon.label(getContext(), EntityIcon.project(getItem(position)), title.getText()));
            return row;
        }
    }
}
