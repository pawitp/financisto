package ru.orangesoftware.financisto.activity;

import androidx.annotation.NonNull;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.os.Bundle;

import androidx.activity.OnBackPressedCallback;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.MenuInflater;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

import ru.orangesoftware.financisto.view.ActionSheet;
import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.adapter.ItemListAdapter;
import ru.orangesoftware.financisto.adapter.BlotterListAdapter;
import ru.orangesoftware.financisto.adapter.TransactionsListAdapter;
import ru.orangesoftware.financisto.blotter.AccountTotalCalculationTask;
import ru.orangesoftware.financisto.blotter.BlotterFilter;
import ru.orangesoftware.financisto.blotter.BlotterTotalCalculationTask;
import ru.orangesoftware.financisto.blotter.TotalCalculationTask;
import ru.orangesoftware.financisto.dialog.TransactionInfoDialog;
import ru.orangesoftware.financisto.filter.WhereFilter;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.AccountType;
import ru.orangesoftware.financisto.model.Transaction;
import ru.orangesoftware.financisto.utils.IntegrityCheckRunningBalance;
import ru.orangesoftware.financisto.utils.MenuItemInfo;
import ru.orangesoftware.financisto.utils.MyPreferences;
import ru.orangesoftware.financisto.view.NodeInflater;

import static ru.orangesoftware.financisto.utils.MyPreferences.isQuickMenuEnabledForTransaction;

public class BlotterFragment extends AbstractListFragment {

    public static final String SAVE_FILTER = "saveFilter";
    public static final String EXTRA_FILTER_ACCOUNTS = "filterAccounts";

    private static final int NEW_TRANSACTION_REQUEST = 1;
    private static final int NEW_TRANSFER_REQUEST = 3;
    private static final int NEW_TRANSACTION_FROM_TEMPLATE_REQUEST = 5;

    protected static final int FILTER_REQUEST = 6;
    private static final int MENU_DUPLICATE = MENU_ADD + 1;
    private static final int MENU_SAVE_AS_TEMPLATE = MENU_ADD + 2;

    protected TextView totalText;
    protected ImageButton bFilter;
    protected ImageButton bTransfer;
    protected ImageButton bTemplate;
    protected ImageButton bSearch;

    protected ActionSheet transactionActions;
    protected ActionSheet addButtonActions;

    private TotalCalculationTask calculationTask;

    protected boolean saveFilter;
    protected WhereFilter blotterFilter = WhereFilter.empty();

    protected boolean isAccountBlotter = false;
    protected boolean showAllBlotterButtons = true;

    public BlotterFragment(int layoutId) {
        super(layoutId);
    }

    public BlotterFragment() {
        super(R.layout.blotter);
    }

    protected void calculateTotals() {
        if (calculationTask != null) {
            calculationTask.stop();
            calculationTask.cancel(true);
        }
        calculationTask = createTotalCalculationTask();
        calculationTask.execute();
    }

    protected TotalCalculationTask createTotalCalculationTask() {
        WhereFilter filter = WhereFilter.copyOf(blotterFilter);
        if (filter.getAccountId() > 0) {
            return new AccountTotalCalculationTask(requireContext(), db, filter, totalText);
        } else {
            return new BlotterTotalCalculationTask(requireContext(), db, filter, totalText);
        }
    }

    @Override
    public void recreateCursor() {
        super.recreateCursor();
        calculateTotals();
    }

    @Override
    public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        inflater = new NodeInflater(getLayoutInflater());
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), closeSearchOnBack);
        integrityCheck();
    }

    @Override
    protected void internalOnCreate(Bundle savedInstanceState) {
        super.internalOnCreate(savedInstanceState);

        bFilter = findViewById(R.id.bFilter);
        bFilter.setOnClickListener(v -> {
            Intent intent = new Intent(requireContext(), BlotterFilterActivity.class);
            blotterFilter.toIntent(intent);
            intent.putExtra(BlotterFilterActivity.IS_ACCOUNT_FILTER, isAccountBlotter && blotterFilter.getAccountId() > 0);
            startForResult(intent, FILTER_REQUEST);
        });

        totalText = findViewById(R.id.total);
        totalText.setOnClickListener(view -> showTotals());

        Intent intent = getIntent();
        if (intent != null) {
            blotterFilter = WhereFilter.fromIntent(intent);
            saveFilter = intent.getBooleanExtra(SAVE_FILTER, false);
            isAccountBlotter = intent.getBooleanExtra(BlotterFilterActivity.IS_ACCOUNT_FILTER, false);
        }
        if (savedInstanceState != null) {
            blotterFilter = WhereFilter.fromBundle(savedInstanceState);
        }
        if (saveFilter && blotterFilter.isEmpty()) {
            blotterFilter = WhereFilter.fromSharedPreferences(getFilterPreferences());
        }

        showAllBlotterButtons = !isAccountBlotter && !MyPreferences.isCollapseBlotterButtons(requireContext());

        if (showAllBlotterButtons) {
            bTransfer = findViewById(R.id.bTransfer);
            bTransfer.setVisibility(View.VISIBLE);
            bTransfer.setOnClickListener(arg0 -> addItem(NEW_TRANSFER_REQUEST, TransferActivity.class));

            bTemplate = findViewById(R.id.bTemplate);
            bTemplate.setVisibility(View.VISIBLE);
            bTemplate.setOnClickListener(v -> createFromTemplate());
        }

        bSearch = findViewById(R.id.bSearch);
        bSearch.setOnClickListener(method -> {
            EditText searchText = findViewById(R.id.search_text);
            FrameLayout searchLayout = findViewById(R.id.search_text_frame);
            ImageButton searchTextClearButton = findViewById(R.id.search_text_clear);
            InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);

            searchText.setOnFocusChangeListener((view, b) -> {
                if (!view.hasFocus()) {
                    imm.hideSoftInputFromWindow(searchLayout.getWindowToken(), 0);
                }
            });

            searchTextClearButton.setOnClickListener(view -> {
                searchText.setText("");
            });

            if (searchLayout.getVisibility() == View.VISIBLE) {
                imm.hideSoftInputFromWindow(searchLayout.getWindowToken(), 0);
                searchLayout.setVisibility(View.GONE);
                return;
            }

            searchLayout.setVisibility(View.VISIBLE);
            searchText.requestFocusFromTouch();
            imm.showSoftInput(searchText, InputMethodManager.SHOW_IMPLICIT);

            searchText.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence charSequence, int i, int i1, int i2) {}

                @Override
                public void onTextChanged(CharSequence charSequence, int i, int i1, int i2) {}

                @Override
                public void afterTextChanged(Editable editable) {
                    ImageButton clearButton = findViewById(R.id.search_text_clear);
                    String text = editable.toString();
                    blotterFilter.remove(BlotterFilter.NOTE);

                    if (!text.isEmpty()) {
                        blotterFilter.contains(BlotterFilter.NOTE, text);
                        clearButton.setVisibility(View.VISIBLE);
                    } else {
                        clearButton.setVisibility(View.GONE);
                    }

                    recreateCursor();
                    applyFilter();
                    saveFilter();
                }
            });

            if (blotterFilter.get(BlotterFilter.NOTE) != null) {
                String searchFilterText = blotterFilter.get(BlotterFilter.NOTE).getStringValue();
                if (!searchFilterText.isEmpty()) {
                    searchFilterText = searchFilterText.substring(1, searchFilterText.length() - 1);
                    searchText.setText(searchFilterText);
                }
            }
        });

        applyFilter();
        calculateTotals();
        prepareTransactionActions();
        prepareAddButtonActions();
    }

    private void showTotals() {
        Intent intent = new Intent(requireContext(), BlotterTotalsDetailsActivity.class);
        blotterFilter.toIntent(intent);
        startForResult(intent, -1);
    }

    protected void prepareTransactionActions() {
        transactionActions = new ActionSheet(requireContext());
        transactionActions.add(R.drawable.ic_action_info, R.string.info);
        transactionActions.add(R.drawable.ic_action_edit, R.string.edit);
        transactionActions.add(R.drawable.ic_action_copy, R.string.duplicate);
        transactionActions.add(R.drawable.ic_action_tick, R.string.unreconcile);
        transactionActions.add(R.drawable.ic_action_double_tick, R.string.reconcile);
        transactionActions.addDestructive(R.drawable.ic_action_trash, R.string.delete);
        transactionActions.setOnActionClickListener(transactionActionListener);
    }

    /** The sheet title for a blotter row: its payee, note or category, then its amount. */
    static CharSequence transactionTitle(View row) {
        String name = textOf(row, R.id.center);
        if (name.isEmpty()) {
            name = textOf(row, R.id.top);
        }
        String amount = textOf(row, R.id.right_center);
        if (name.isEmpty()) {
            return amount.isEmpty() ? null : amount;
        }
        return amount.isEmpty() ? name : name + " \u00b7 " + amount;
    }

    private static String textOf(View row, int id) {
        View v = row.findViewById(id);
        if (v instanceof TextView && v.getVisibility() == View.VISIBLE) {
            return ((TextView) v).getText().toString().trim();
        }
        return "";
    }

    private final ActionSheet.OnActionClickListener transactionActionListener = new ActionSheet.OnActionClickListener() {
        public void onActionClicked(int position) {
            switch (position) {
                case 0:
                    showTransactionInfo(selectedId);
                    break;
                case 1:
                    editTransaction(selectedId);
                    break;
                case 2:
                    duplicateTransaction(selectedId, 1);
                    break;
                case 3:
                    unreconcileTransaction(selectedId);
                    break;
                case 4:
                    reconcileTransaction(selectedId);
                    break;
                case 5:
                    deleteTransaction(selectedId);
                    break;
            }
        }

    };

    private void prepareAddButtonActions() {
        addButtonActions = new ActionSheet(requireContext());
        addButtonActions.add(R.drawable.ic_action_add, R.string.transaction);
        addButtonActions.add(R.drawable.ic_action_transfer, R.string.transfer);
        if (addTemplateToAddButton()) {
            addButtonActions.add(R.drawable.ic_action_template, R.string.template);
        }
        addButtonActions.setOnActionClickListener(addButtonActionListener);
    }

    protected boolean addTemplateToAddButton() {
        return true;
    }

    private final ActionSheet.OnActionClickListener addButtonActionListener = position -> {
        switch (position) {
            case 0:
                addItem(NEW_TRANSACTION_REQUEST, TransactionActivity.class);
                break;
            case 1:
                addItem(NEW_TRANSFER_REQUEST, TransferActivity.class);
                break;
            case 2:
                createFromTemplate();
                break;
        }
    };


    private void unreconcileTransaction(long selectedId) {
        new BlotterOperations(this, db, selectedId).unreconcileTransaction();
        recreateCursor();
    }

    private void reconcileTransaction(long selectedId) {
        new BlotterOperations(this, db, selectedId).reconcileTransaction();
        recreateCursor();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        blotterFilter.toBundle(outState);
    }

    protected void createFromTemplate() {
        Intent intent = new Intent(requireContext(), SelectTemplateActivity.class);
        startForResult(intent, NEW_TRANSACTION_FROM_TEMPLATE_REQUEST);
    }

    @Override
    protected List<MenuItemInfo> createContextMenus(long id) {
        if (blotterFilter.isTemplate() || blotterFilter.isSchedule()) {
            return super.createContextMenus(id);
        } else {
            List<MenuItemInfo> menus = super.createContextMenus(id);
            menus.add(new MenuItemInfo(MENU_DUPLICATE, R.string.duplicate));
            menus.add(new MenuItemInfo(MENU_SAVE_AS_TEMPLATE, R.string.save_as_template));
            return menus;
        }
    }

    @Override
    public boolean onPopupItemSelected(int itemId, View view, int position, long id) {
        if (!super.onPopupItemSelected(itemId, view, position, id)) {
            switch (itemId) {
                case MENU_DUPLICATE:
                    duplicateTransaction(id, 1);
                    return true;
                case MENU_SAVE_AS_TEMPLATE:
                    new BlotterOperations(this, db, id).duplicateAsTemplate();
                    Toast.makeText(requireContext(), R.string.save_as_template_success, Toast.LENGTH_SHORT).show();
                    return true;
            }
        }
        return false;
    }

    private long duplicateTransaction(long id, int multiplier) {
        long newId = new BlotterOperations(this, db, id).duplicateTransaction(multiplier);
        String toastText;
        if (multiplier > 1) {
            toastText = getString(R.string.duplicate_success_with_multiplier, multiplier);
        } else {
            toastText = getString(R.string.duplicate_success);
        }
        Toast.makeText(requireContext(), toastText, Toast.LENGTH_LONG).show();
        recreateCursor();
        return newId;
    }

    @Override
    protected void addItem() {
        if (showAllBlotterButtons) {
            addItem(NEW_TRANSACTION_REQUEST, TransactionActivity.class);
        } else {
            addButtonActions.show();
        }
    }

    protected void addItem(int requestId, Class<? extends AbstractTransactionActivity> clazz) {
        Intent intent = new Intent(requireContext(), clazz);
        long accountId = blotterFilter.getAccountId();
        if (accountId != -1) {
            intent.putExtra(TransactionActivity.ACCOUNT_ID_EXTRA, accountId);
        }
        intent.putExtra(TransactionActivity.TEMPLATE_EXTRA, blotterFilter.getIsTemplate());
        startForResult(intent, requestId);
    }

    @Override
    protected Cursor createCursor() {
        if (isAccountBlotter) {
            return db.getBlotterForAccount(blotterFilter);
        } else {
            return db.getBlotter(blotterFilter);
        }
    }

    @Override
    protected ItemListAdapter<?> createAdapter(Cursor cursor) {
        if (isAccountBlotter) {
            return new TransactionsListAdapter(requireContext(), db, cursor);
        } else {
            return new BlotterListAdapter(requireContext(), db, cursor);
        }
    }

    @Override
    protected void deleteItem(View v, int position, final long id) {
        deleteTransaction(id);
    }

    private void deleteTransaction(long id) {
        new BlotterOperations(this, db, id).deleteTransaction();
    }

    protected void afterDeletingTransaction(long id) {
        recreateCursor();
    }

    @Override
    public void editItem(View v, int position, long id) {
        editTransaction(id);
    }

    private void editTransaction(long id) {
        new BlotterOperations(this, db, id).editTransaction();
    }

    @Override
    protected void onResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == FILTER_REQUEST) {
            if (resultCode == RESULT_FIRST_USER) {
                blotterFilter.clear();
            } else if (resultCode == RESULT_OK) {
                blotterFilter = WhereFilter.fromIntent(data);
            }
            if (saveFilter) {
                saveFilter();
            }
            applyFilter();
            recreateCursor();
        } else if (resultCode == RESULT_OK && requestCode == NEW_TRANSACTION_FROM_TEMPLATE_REQUEST) {
            createTransactionFromTemplate(data);
        }
        if (resultCode == RESULT_OK || resultCode == RESULT_FIRST_USER) {
            calculateTotals();
        }
    }

    private void createTransactionFromTemplate(Intent data) {
        long templateId = data.getLongExtra(SelectTemplateFragment.TEMPATE_ID, -1);
        int multiplier = data.getIntExtra(SelectTemplateFragment.MULTIPLIER, 1);
        boolean edit = data.getBooleanExtra(SelectTemplateFragment.EDIT_AFTER_CREATION, false);
        if (templateId > 0) {
            long id = duplicateTransaction(templateId, multiplier);
            Transaction t = db.getTransaction(id);
            if (t.fromAmount == 0 || edit) {
                new BlotterOperations(this, db, id).asNewFromTemplate().editTransaction();
            }
        }
    }

    private void saveFilter() {
        SharedPreferences preferences = getFilterPreferences();
        blotterFilter.toSharedPreferences(preferences);
    }

    protected void applyFilter() {
        long accountId = blotterFilter.getAccountId();
        if (accountId != -1) {
            Account a = db.getAccount(accountId);
            bAdd.setVisibility(a != null && a.isActive ? View.VISIBLE : View.GONE);
            if (showAllBlotterButtons) {
                bTransfer.setVisibility(a != null && a.isActive ? View.VISIBLE : View.GONE);
            }
        }
        String title = blotterFilter.getTitle();
        if (title != null) {
            setTitle(getString(R.string.blotter) + " : " + title);
        }
        updateFilterImage();
    }

    protected void updateFilterImage() {
        FilterState.updateFilterColor(requireContext(), blotterFilter, bFilter);
    }

    private NodeInflater inflater;
    private long selectedId = -1;

    @Override
    protected void onItemClick(View v, int position, long id) {
        if (isQuickMenuEnabledForTransaction(requireContext())) {
            selectedId = id;
            transactionActions.setTitle(transactionTitle(v));
            transactionActions.show();
        } else {
            showTransactionInfo(id);
        }
    }

    @Override
    protected void viewItem(View v, int position, long id) {
        showTransactionInfo(id);
    }

    private void showTransactionInfo(long id) {
        TransactionInfoDialog transactionInfoView = new TransactionInfoDialog(requireContext(), db, inflater);
        transactionInfoView.show(this, id);
    }

    @Override
    public void integrityCheck() {
        new IntegrityCheckTask(requireContext(), getView()).execute(new IntegrityCheckRunningBalance(requireContext(), db));
    }

    /**
     * Preferences that keep the saved blotter filter. The name is the one {@code Activity.getPreferences}
     * used when the blotter was an activity, so saved filters survive the move to a fragment.
     */
    private SharedPreferences getFilterPreferences() {
        return requireContext().getSharedPreferences("activity.BlotterActivity", Context.MODE_PRIVATE);
    }

    private final OnBackPressedCallback closeSearchOnBack = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            FrameLayout searchLayout = findViewById(R.id.search_text_frame);
            if (searchLayout != null) {
                searchLayout.setVisibility(View.GONE);
            }
            updateBackCallback();
        }
    };

    private void updateBackCallback() {
        View view = getView();
        FrameLayout searchLayout = view != null ? view.findViewById(R.id.search_text_frame) : null;
        closeSearchOnBack.setEnabled(!isHidden() && searchLayout != null && searchLayout.getVisibility() == View.VISIBLE);
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        updateBackCallback();
    }
}
