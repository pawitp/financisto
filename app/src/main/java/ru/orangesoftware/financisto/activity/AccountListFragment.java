/*******************************************************************************
 * Copyright (c) 2010 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 * <p/>
 * Contributors:
 * Denis Solonenko - initial API and implementation
 ******************************************************************************/
package ru.orangesoftware.financisto.activity;

import ru.orangesoftware.financisto.databinding.AccountListBinding;
import ru.orangesoftware.financisto.databinding.TotalTextBinding;
import androidx.annotation.Nullable;
import android.view.ViewGroup;
import androidx.annotation.NonNull;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageButton;
import android.widget.PopupMenu;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import ru.orangesoftware.financisto.view.ActionPopup;
import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.adapter.ItemListAdapter;
import ru.orangesoftware.financisto.adapter.AccountListAdapter2;
import ru.orangesoftware.financisto.blotter.BlotterFilter;
import ru.orangesoftware.financisto.blotter.TotalCalculationTask;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.dialog.AccountInfoDialog;
import ru.orangesoftware.financisto.filter.Criteria;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Total;
import ru.orangesoftware.financisto.utils.IntegrityCheckAutobackup;
import ru.orangesoftware.financisto.utils.IntegrityCheckSync;
import ru.orangesoftware.financisto.utils.MenuItemInfo;
import ru.orangesoftware.financisto.view.NodeInflater;

import static ru.orangesoftware.financisto.utils.MyPreferences.isQuickMenuEnabledForAccount;

public class AccountListFragment extends AbstractListFragment {

    private AccountListBinding binding;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = super.onCreateView(inflater, container, savedInstanceState);
        binding = AccountListBinding.bind(view);
        return view;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

    private static final int NEW_ACCOUNT_REQUEST = 1;

    public static final int EDIT_ACCOUNT_REQUEST = 2;
    private static final int VIEW_ACCOUNT_REQUEST = 3;
    private static final int PURGE_ACCOUNT_REQUEST = 4;

    private ActionPopup accountActions;

    public AccountListFragment() {
        super(R.layout.account_list);
    }

    @Override
    public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        setupUi();
        calculateTotals();
        integrityCheck();
    }

    private void setupUi() {
        binding.integrityError.setOnClickListener(v -> v.setVisibility(View.GONE));
        binding.bMore.setOnClickListener(this::showMoreMenu);
    }

    private static final String SHOW_ALL_CLOSED_ACCOUNTS = "showAllClosedAccounts";

    /**
     * Whether the list shows every closed account. Off, it leaves out closed accounts with
     * nothing left in them. Not kept in the settings: the app starts without them each time, but
     * the choice lasts while Android rebuilds the page (a far tab, a theme or font change).
     */
    private boolean showAllClosedAccounts;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            showAllClosedAccounts = savedInstanceState.getBoolean(SHOW_ALL_CLOSED_ACCOUNTS);
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(SHOW_ALL_CLOSED_ACCOUNTS, showAllClosedAccounts);
    }

    private void showMoreMenu(View anchor) {
        PopupMenu popup = new PopupMenu(requireContext(), anchor);
        MenuItem showClosed = popup.getMenu().add(R.string.show_all_closed_accounts);
        showClosed.setCheckable(true);
        showClosed.setChecked(showAllClosedAccounts);
        popup.setOnMenuItemClickListener(item -> {
            showAllClosedAccounts = !showAllClosedAccounts;
            recreateCursor();
            return true;
        });
        popup.show();
    }

    @Override
    protected boolean onListItemLongClick(View view, int position, long id) {
        selectedId = id;
        prepareAccountActions();
        accountActions.show(view);
        return true;
    }

    protected void prepareAccountActions() {
        Account a = db.getAccount(selectedId);
        accountActions = new ActionPopup(requireContext());
        accountActions.add(R.drawable.ic_action_info, R.string.info);
        accountActions.add(R.drawable.ic_action_list, R.string.blotter);
        accountActions.add(R.drawable.ic_action_edit, R.string.edit);
        accountActions.add(R.drawable.ic_action_add, R.string.transaction);
        accountActions.add(R.drawable.ic_action_transfer, R.string.transfer);
        accountActions.add(R.drawable.ic_action_tick, R.string.balance);
        accountActions.add(R.drawable.ic_action_flash, R.string.delete_old_transactions);
        if (a.isActive) {
            accountActions.add(R.drawable.ic_action_lock_closed, R.string.close_account);
        } else {
            accountActions.add(R.drawable.ic_action_lock_open, R.string.reopen_account);
        }
        accountActions.add(R.drawable.ic_action_trash, R.string.delete_account);
        accountActions.setOnActionClickListener(accountActionListener);
    }

    private final ActionPopup.OnActionClickListener accountActionListener = new ActionPopup.OnActionClickListener() {
        public void onActionClicked(int position) {
            switch (position) {
                case 0:
                    showAccountInfo(selectedId);
                    break;
                case 1:
                    showAccountTransactions(selectedId);
                    break;
                case 2:
                    editAccount(selectedId);
                    break;
                case 3:
                    addTransaction(selectedId, TransactionActivity.class);
                    break;
                case 4:
                    addTransaction(selectedId, TransferActivity.class);
                    break;
                case 5:
                    updateAccountBalance(selectedId);
                    break;
                case 6:
                    purgeAccount();
                    break;
                case 7:
                    closeOrOpenAccount();
                    break;
                case 8:
                    deleteAccount();
                    break;
            }
        }

    };

    private void addTransaction(long accountId, Class<? extends AbstractTransactionActivity> clazz) {
        Intent intent = new Intent(requireContext(), clazz);
        intent.putExtra(TransactionActivity.ACCOUNT_ID_EXTRA, accountId);
        startForResult(intent, VIEW_ACCOUNT_REQUEST);
    }

    @Override
    protected void requery() {
        super.requery();
        calculateTotals();
    }

    private AccountTotalsCalculationTask totalCalculationTask;

    private void calculateTotals() {
        if (totalCalculationTask != null) {
            totalCalculationTask.stop();
            totalCalculationTask.cancel(true);
        }
        TextView totalText = TotalTextBinding.bind(binding.getRoot()).total;
        totalText.setOnClickListener(view -> showTotals());
        totalCalculationTask = new AccountTotalsCalculationTask(requireContext(), db, totalText);
        totalCalculationTask.execute();
    }

    private void showTotals() {
        Intent intent = new Intent(requireContext(), AccountListTotalsDetailsActivity.class);
        startForResult(intent, -1);
    }

    public static class AccountTotalsCalculationTask extends TotalCalculationTask {

        private final DatabaseAdapter db;

        AccountTotalsCalculationTask(Context context, DatabaseAdapter db, TextView totalText) {
            super(context, totalText);
            this.db = db;
        }

        @Override
        public Total getTotalInHomeCurrency() {
            return db.getAccountsTotalInHomeCurrency();
        }

        @Override
        public Total[] getTotals() {
            return new Total[0];
        }

    }

    @Override
    protected ItemListAdapter<?> createAdapter(Cursor cursor) {
        return new AccountListAdapter2(requireContext(), cursor);
    }

    @Override
    protected Cursor createCursor() {
        if (showAllClosedAccounts) {
            return db.getAllAccounts();
        } else {
            return db.getAllAccountsExceptClosedEmpty();
        }
    }

    protected List<MenuItemInfo> createContextMenus(long id) {
        return new ArrayList<>();
    }

    @Override
    public boolean onPopupItemSelected(int itemId, View view, int position, long id) {
        // do nothing
        return true;
    }

    private boolean updateAccountBalance(long id) {
        Account a = db.getAccount(id);
        if (a != null) {
            Intent intent = new Intent(requireContext(), TransactionActivity.class);
            intent.putExtra(TransactionActivity.ACCOUNT_ID_EXTRA, a.id);
            intent.putExtra(TransactionActivity.CURRENT_BALANCE_EXTRA, a.totalAmount);
            startForResult(intent, 0);
            return true;
        }
        return false;
    }

    @Override
    protected void addItem() {
        Intent intent = new Intent(requireContext(), AccountActivity.class);
        startForResult(intent, NEW_ACCOUNT_REQUEST);
    }

    @Override
    protected void deleteItem(View v, int position, final long id) {
        new MaterialAlertDialogBuilder(requireContext())
                .setMessage(R.string.delete_account_confirm)
                .setPositiveButton(R.string.yes, (arg0, arg1) -> {
                    db.deleteAccount(id);
                    recreateCursor();
                })
                .setNegativeButton(R.string.no, null)
                .show();
    }

    @Override
    public void editItem(View v, int position, long id) {
        editAccount(id);
    }

    private void editAccount(long id) {
        Intent intent = new Intent(requireContext(), AccountActivity.class);
        intent.putExtra(AccountActivity.ACCOUNT_ID_EXTRA, id);
        startForResult(intent, EDIT_ACCOUNT_REQUEST);
    }

    private long selectedId = -1;

    private void showAccountInfo(long id) {
        LayoutInflater layoutInflater = (LayoutInflater) requireContext().getSystemService(Context.LAYOUT_INFLATER_SERVICE);
        NodeInflater inflater = new NodeInflater(layoutInflater);
        AccountInfoDialog accountInfoDialog = new AccountInfoDialog(this, id, db, inflater);
        accountInfoDialog.show();
    }


    @Override
    protected void onItemClick(View v, int position, long id) {
        if (isQuickMenuEnabledForAccount(requireContext())) {
            selectedId = id;
            prepareAccountActions();
            accountActions.show(v);
        } else {
            showAccountTransactions(id);
        }
    }

    @Override
    protected void viewItem(View v, int position, long id) {
        showAccountTransactions(id);
    }

    private void showAccountTransactions(long id) {
        Account account = db.getAccount(id);
        if (account != null) {
            Intent intent = new Intent(requireContext(), BlotterActivity.class);
            Criteria.eq(BlotterFilter.FROM_ACCOUNT_ID, String.valueOf(id))
                    .toIntent(account.title, intent);
            intent.putExtra(BlotterFilterActivity.IS_ACCOUNT_FILTER, true);
            startForResult(intent, VIEW_ACCOUNT_REQUEST);
        }
    }

    @Override
    protected void onResult(int requestCode, int resultCode, Intent data) {
        super.onResult(requestCode, resultCode, data);
        if (requestCode == VIEW_ACCOUNT_REQUEST || requestCode == PURGE_ACCOUNT_REQUEST) {
            recreateCursor();
        }
    }

    private void purgeAccount() {
        Intent intent = new Intent(requireContext(), PurgeAccountActivity.class);
        intent.putExtra(PurgeAccountActivity.ACCOUNT_ID, selectedId);
        startForResult(intent, PURGE_ACCOUNT_REQUEST);
    }

    private void closeOrOpenAccount() {
        Account a = db.getAccount(selectedId);
        if (a.isActive) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setMessage(R.string.close_account_confirm)
                    .setPositiveButton(R.string.yes, (arg0, arg1) -> flipAccountActive(a))
                    .setNegativeButton(R.string.no, null)
                    .show();
        } else {
            flipAccountActive(a);
        }
    }

    private void flipAccountActive(Account a) {
        a.isActive = !a.isActive;
        db.saveAccount(a);
        recreateCursor();
    }

    private void deleteAccount() {
        new MaterialAlertDialogBuilder(requireContext())
                .setMessage(R.string.delete_account_confirm)
                .setPositiveButton(R.string.yes, (arg0, arg1) -> {
                    db.deleteAccount(selectedId);
                    recreateCursor();
                })
                .setNegativeButton(R.string.no, null)
                .show();
    }

    @Override
    public void integrityCheck() {
        new IntegrityCheckTask(requireContext(), getView()).execute(
                new IntegrityCheckSync(requireContext()),
                new IntegrityCheckAutobackup(requireContext(), TimeUnit.DAYS.toMillis(7)));
    }

}
