package ru.orangesoftware.financisto.activity;

import ru.orangesoftware.financisto.icons.EntityIcon;

import android.content.Intent;
import android.database.Cursor;
import android.os.Bundle;
import android.text.InputType;
import android.util.Log;
import android.view.View;
import android.widget.Toast;
import android.widget.*;

import com.wdullaer.materialdatetimepicker.date.DatePickerDialog;
import com.wdullaer.materialdatetimepicker.time.TimePickerDialog;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.datetime.DateUtils;
import ru.orangesoftware.financisto.db.DatabaseHelper.AccountColumns;
import ru.orangesoftware.financisto.db.DatabaseHelper.TransactionColumns;
import ru.orangesoftware.financisto.model.*;
import ru.orangesoftware.financisto.suggest.Checker;
import ru.orangesoftware.financisto.suggest.SuggestionDrafts;
import ru.orangesoftware.financisto.utils.EnumUtils;
import ru.orangesoftware.financisto.utils.MyPreferences;
import ru.orangesoftware.financisto.utils.TransactionUtils;
import ru.orangesoftware.financisto.widget.RateLayoutView;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static ru.orangesoftware.financisto.activity.UiUtils.applyTheme;
import static ru.orangesoftware.financisto.model.Category.NO_CATEGORY_ID;
import static ru.orangesoftware.financisto.model.Project.NO_PROJECT_ID;
import static ru.orangesoftware.financisto.utils.Utils.text;

public abstract class AbstractTransactionActivity extends AbstractActivity implements CategorySelector.CategorySelectorListener {

    public static final String TRAN_ID_EXTRA = "tranId";
    public static final String ACCOUNT_ID_EXTRA = "accountId";
    public static final String DUPLICATE_EXTRA = "isDuplicate";
    public static final String DATETIME_EXTRA = "dateTimeExtra";
    /** The key of a {@link SuggestionDrafts} draft: the form opens with a suggested change filled in. */
    public static final String SUGGESTION_DRAFT_EXTRA = "suggestionDraft";
    /** Set by the home screen shortcuts (res/xml/shortcuts.xml): Save goes on to the Blotter. */
    public static final String FROM_SHORTCUT_EXTRA = "fromShortcut";

    private static final TransactionStatus[] statuses = TransactionStatus.values();

    protected RateLayoutView rateView;

    protected TextView accountText;
    protected Cursor accountCursor;
    protected ListAdapter accountAdapter;

    /** Zoned, so an unchanged time keeps its offset when the clocks go back. */
    protected ZonedDateTime dateTime;
    protected ImageButton status;
    protected Button dateText;
    protected Button timeText;

    protected EditText noteText;

    protected Account selectedAccount;

    protected boolean isDuplicate = false;

    protected ProjectSelector<AbstractTransactionActivity> projectSelector;
    protected CategorySelector<AbstractTransactionActivity> categorySelector;

    protected boolean isRememberLastAccount;
    protected boolean isRememberLastCategory;
    protected boolean isRememberLastProject;
    protected boolean isShowNote;

    protected DateTimeFormatter df;
    protected DateTimeFormatter tf;

    protected Transaction transaction = new Transaction();

    /** The suggested change being reviewed in the form, or null. */
    private String draftKey;
    private Transaction draftBaseline;

    public AbstractTransactionActivity() {
    }

    protected abstract int getLayoutId();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        df = DateUtils.getLongDateFormat(this);
        tf = DateUtils.getTimeFormat(this);

        long t0 = System.currentTimeMillis();


        setContentView(getLayoutId());

        isRememberLastAccount = MyPreferences.isRememberAccount(this);
        isRememberLastCategory = isRememberLastAccount && MyPreferences.isRememberCategory(this);
        isRememberLastProject = isRememberLastCategory && MyPreferences.isRememberProject(this);
        isShowNote = MyPreferences.isShowNote(this);

        categorySelector = new CategorySelector<>(this, db, x);
        categorySelector.setListener(this);
        fetchCategories();

        long accountId = -1;
        long transactionId = -1;
        final Intent intent = getIntent();
        if (intent != null) {
            accountId = intent.getLongExtra(ACCOUNT_ID_EXTRA, -1);
            transactionId = intent.getLongExtra(TRAN_ID_EXTRA, -1);
            transaction.dateTime = intent.getLongExtra(DATETIME_EXTRA, System.currentTimeMillis());
            if (transactionId != -1) {
                transaction = db.getTransaction(transactionId);
                transaction.categoryAttributes = db.getAllAttributesForTransaction(transactionId);
                isDuplicate = intent.getBooleanExtra(DUPLICATE_EXTRA, false);
                if (isDuplicate) {
                    transaction.id = -1;
                    transaction.dateTime = System.currentTimeMillis();
                }
            }
            draftKey = intent.getStringExtra(SUGGESTION_DRAFT_EXTRA);
            if (draftKey != null) {
                SuggestionDrafts.Draft draft = SuggestionDrafts.get(draftKey);
                if (draft == null) {
                    // Lost with the process: the change stays unapplied on the review screen.
                    setResult(RESULT_CANCELED);
                    finish();
                    return;
                }
                transaction = draft.transaction;
                transactionId = transaction.id;
                draftBaseline = draft.baseline;
                if (transaction.id > 0) {
                    transaction.categoryAttributes = db.getAllAttributesForTransaction(transaction.id);
                }
            }
        }

        if (transaction.id == -1) {
            accountCursor = db.getAllActiveAccounts();
        } else {
            accountCursor = db.getAccountsForTransaction(transaction);
        }
        manageCursor(accountCursor);
        accountAdapter = TransactionUtils.createAccountAdapter(this, accountCursor);

        dateTime = ZonedDateTime.now(DateUtils.zone());

        status = findViewById(R.id.status);
        status.setOnClickListener(v -> {
            ArrayAdapter<String> adapter = EnumUtils.createDropDownAdapter(AbstractTransactionActivity.this, statuses);
            x.selectPosition(AbstractTransactionActivity.this, R.id.status, R.string.transaction_status, adapter, transaction.status.ordinal());
        });

        dateText = findViewById(R.id.date);
        dateText.setText(df.format(dateTime));
        dateText.setOnClickListener(arg0 -> {
            DatePickerDialog dialog = DatePickerDialog.newInstance(
                    (view, year, monthOfYear, dayOfMonth) -> {
                        dateTime = dateTime.with(LocalDate.of(year, monthOfYear + 1, dayOfMonth));
                        dateText.setText(df.format(dateTime));
                    },
                    dateTime.getYear(),
                    dateTime.getMonthValue() - 1,
                    dateTime.getDayOfMonth()
            );
            applyTheme(this, dialog);
            dialog.show(getSupportFragmentManager(), "DatePickerDialog");
        });

        timeText = findViewById(R.id.time);
        timeText.setText(tf.format(dateTime));
        timeText.setOnClickListener(arg0 -> {
            boolean is24Format = DateUtils.is24HourFormat(AbstractTransactionActivity.this);
            TimePickerDialog dialog = TimePickerDialog.newInstance(
                    (view, hourOfDay, minute, second) -> {
                        dateTime = dateTime.withHour(hourOfDay).withMinute(minute);
                        timeText.setText(tf.format(dateTime));
                    },
                    dateTime.getHour(), dateTime.getMinute(), is24Format
            );
            applyTheme(this, dialog);
            dialog.show(getSupportFragmentManager(), "TimePickerDialog");
        });

        internalOnCreate();

        LinearLayout layout = findViewById(R.id.list);

        rateView = new RateLayoutView(this, x, layout);


        projectSelector = new ProjectSelector<>(this, db, x);
        projectSelector.fetchEntities();

        createListNodes(layout);
        createCommonNodes(layout);

        Button bSave = findViewById(R.id.bSave);
        bSave.setOnClickListener(arg0 -> {
            if (saveAndFinish() && intent != null && intent.getBooleanExtra(FROM_SHORTCUT_EXTRA, false)
                    && !MainActivity.showBlotter(this)) {
                // the screen that came back instead doesn't show the new transaction
                Toast.makeText(getApplicationContext(), this instanceof TransferActivity ? R.string.transfer_saved : R.string.transaction_saved,
                        Toast.LENGTH_SHORT).show();
            }
        });

        findViewById(R.id.bCancel).setOnClickListener(arg0 -> {
            setResult(RESULT_CANCELED);
            finish();
        });

        if (draftKey != null || transactionId != -1) {
            editTransaction(transaction);
        } else {
            setDateTime(transaction.dateTime);
            categorySelector.selectCategory(NO_CATEGORY_ID);
            if (accountId != -1) {
                selectAccount(accountId);
            } else {
                long lastAccountId = MyPreferences.getLastAccount(this);
                if (isRememberLastAccount && lastAccountId != -1) {
                    selectAccount(lastAccountId);
                }
            }
            if (!isRememberLastProject) {
                projectSelector.selectEntity(NO_PROJECT_ID);
            }
        }

        long t1 = System.currentTimeMillis();
        Log.i("TransactionActivity", "onCreate " + (t1 - t0) + "ms");
    }

    protected abstract void fetchCategories();

    private boolean saveAndFinish() {
        long id = save();
        if (id > 0) {
            Intent data = new Intent();
            data.putExtra(TransactionColumns._id.name(), id);
            setResult(RESULT_OK, data);
            finish();
            return true;
        }
        return false;
    }

    private long save() {
        if (onOKClicked()) {
            boolean isNew = transaction.id == -1;
            if (draftBaseline != null) {
                Transaction now = db.getTransaction(draftBaseline.id);
                if (now.id <= 0 || !Checker.unchanged(draftBaseline, now)) {
                    // Changed elsewhere while the form was open: saving would overwrite that.
                    Toast.makeText(this, R.string.suggestions_changed_meanwhile, Toast.LENGTH_LONG).show();
                    return -1;
                }
            }
            long id = db.insertOrUpdate(transaction, getAttributes());
            if (isNew) {
                MyPreferences.setLastAccount(this, transaction.fromAccountId);
            }
            return id;
        }
        return -1;
    }

    /** Attributes are no longer edited: the values the transaction already has are saved back. */
    private List<TransactionAttribute> getAttributes() {
        List<TransactionAttribute> attributes = new java.util.ArrayList<>();
        if (transaction.categoryAttributes != null) {
            for (java.util.Map.Entry<Long, String> e : transaction.categoryAttributes.entrySet()) {
                TransactionAttribute ta = new TransactionAttribute();
                ta.attributeId = e.getKey();
                ta.value = e.getValue();
                attributes.add(ta);
            }
        }
        return attributes;
    }

    protected abstract void internalOnCreate();

    protected void createCommonNodes(LinearLayout layout) {
        int noteOrder = MyPreferences.getNoteOrder(this);
        int projectOrder = MyPreferences.getProjectOrder(this);
        for (int i = 0; i < 6; i++) {
            if (i == noteOrder) {
                if (isShowNote) {
                    //note
                    noteText = new EditText(this);
                    noteText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
                    x.addEditNode(layout, R.string.note, noteText);
                }
            }
            if (i == projectOrder) {
                projectSelector.createNode(layout);
            }
        }
    }

    protected abstract void createListNodes(LinearLayout layout);

    protected abstract boolean onOKClicked();

    @Override
    protected void onClick(View v, int id) {
        projectSelector.onClick(id);
        categorySelector.onClick(id);
        if (id == R.id.account) {
            x.select(this, R.id.account, R.string.account, accountCursor, accountAdapter,
                    AccountColumns.ID, getSelectedAccountId());
        }
    }

    @Override
    public void onSelectedPos(int id, int selectedPos) {
        projectSelector.onSelectedPos(id, selectedPos);
        if (id == R.id.status) {
            selectStatus(statuses[selectedPos]);
        }
    }

    @Override
    public void onSelectedId(int id, long selectedId) {
        categorySelector.onSelectedId(id, selectedId);
        projectSelector.onSelectedId(id, selectedId);
        if (id == R.id.account) {
            selectAccount(selectedId);
        }
    }

    private void selectStatus(TransactionStatus transactionStatus) {
        transaction.status = transactionStatus;
        status.setImageResource(transactionStatus.iconId);
        status.setStateDescription(getString(transactionStatus.titleId));
    }

    /** A transaction typed in from scratch: not an edit, a duplicate or a suggested change. */
    protected boolean isBlankNewTransaction() {
        return transaction.id == -1 && draftKey == null && !isDuplicate;
    }

    protected Account selectAccount(long accountId) {
        return selectAccount(accountId, true);
    }

    protected Account selectAccount(long accountId, boolean selectLast) {
        Account a = db.getAccount(accountId);
        if (a != null) {
            accountText.setText(a.title);
            EntityIcon.bind(accountText, EntityIcon.account(a));
            rateView.selectCurrencyFrom(a.currency);
            selectedAccount = a;
        }
        return a;
    }

    protected long getSelectedAccountId() {
        return selectedAccount != null ? selectedAccount.id : -1;
    }

    @Override
    public void onCategorySelected(Category category, boolean selectLast) {
        addOrRemoveSplits();
        switchIncomeExpenseButton(category);
        if (selectLast && isRememberLastProject) {
            projectSelector.selectEntity(category.lastProjectId);
        }
        projectSelector.setNodeVisible(!category.isSplit());
    }

    protected void addOrRemoveSplits() {
    }

    protected void switchIncomeExpenseButton(Category category) {

    }

    @Override
    protected void onResult(int requestCode, int resultCode, Intent data) {
        super.onResult(requestCode, resultCode, data);
        projectSelector.onResult(requestCode, resultCode, data);
        categorySelector.onResult(requestCode, resultCode, data);
    }


    protected void setDateTime(long date) {
        dateTime = DateUtils.toZonedDateTime(date);
        dateText.setText(df.format(dateTime));
        timeText.setText(tf.format(dateTime));
    }

    protected abstract void editTransaction(Transaction transaction);

    protected void commonEditTransaction(Transaction transaction) {
        selectStatus(transaction.status);
        categorySelector.selectCategory(transaction.categoryId, false);
        projectSelector.selectEntity(transaction.projectId);
        setDateTime(transaction.dateTime);
        if (isShowNote) {
            noteText.setText(transaction.note);
        }
    }

    protected boolean checkSelectedEntities() {
        projectSelector.createNewEntity();
        return true;
    }

    protected void updateTransactionFromUI(Transaction transaction) {
        transaction.categoryId = categorySelector.getSelectedCategoryId();
        if (projectSelector.isShow()) {
            transaction.projectId = projectSelector.getSelectedEntityId();
        }
        transaction.dateTime = dateTime.toInstant().toEpochMilli();
        if (isShowNote) {
            transaction.note = text(noteText);
        }
    }

    @Override
    protected void onDestroy() {
        if (draftKey != null && isFinishing()) {
            SuggestionDrafts.remove(draftKey);
        }
        if (categorySelector != null) categorySelector.onDestroy();
        super.onDestroy();
    }
}
