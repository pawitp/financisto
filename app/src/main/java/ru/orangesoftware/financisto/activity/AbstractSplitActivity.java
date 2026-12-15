package ru.orangesoftware.financisto.activity;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.model.Transaction;
import ru.orangesoftware.financisto.utils.CurrencyCache;
import ru.orangesoftware.financisto.utils.MyPreferences;
import ru.orangesoftware.financisto.utils.Utils;
import ru.orangesoftware.financisto.widget.RateLayoutView;

import static ru.orangesoftware.financisto.utils.Utils.text;

/**
 * Created by IntelliJ IDEA.
 * User: Denis Solonenko
 * Date: 4/21/11 7:17 PM
 */
public abstract class AbstractSplitActivity extends AbstractActivity {

    protected EditText noteText;
    protected TextView unsplitAmountText;

    protected Account fromAccount;
    protected Currency originalCurrency;
    protected Utils utils;
    protected Transaction split;

    protected ProjectSelector<AbstractSplitActivity> projectSelector;
    protected EditorChoices.Usage usage;

    private final int layoutId;

    protected AbstractSplitActivity(int layoutId) {
        this.layoutId = layoutId;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(layoutId);
        setTitle(this instanceof SplitTransferActivity ? R.string.editor_split_transfer : R.string.editor_split_item);

        fetchData();
        utils  = new Utils(this);
        Transaction restored = savedInstanceState == null ? null
                : savedInstanceState.getSerializable(SPLIT_STATE, Transaction.class);
        split = restored != null ? restored : Transaction.fromIntentAsSplit(getIntent());
        projectSelector = new ProjectSelector<>(this, db, x);
        projectSelector.fetchEntities();
        if (split.fromAccountId > 0) {
            fromAccount = db.getAccount(split.fromAccountId);
        }
        if (split.originalCurrencyId > 0) {
            originalCurrency = CurrencyCache.getCurrency(db, split.originalCurrencyId);
        }

        LinearLayout layout = findViewById(R.id.list);

        // Same order as the main editor: amount first, then what it is for.
        usage = new EditorChoices.Usage(db.db(), this instanceof SplitTransferActivity);
        createAmountUI(findViewById(R.id.editor_amounts));
        unsplitAmountText = findViewById(R.id.editor_remaining);
        createChoicesUI(layout);
        createCommonUI(layout);
        updateUI();
        if (restored == null && getIntent().getBooleanExtra(NEW_SPLIT_EXTRA, false)) {
            amounts().showKeyboard();
        } else if (restored != null && savedInstanceState.getBoolean(SPLIT_TYPING)) {
            amounts().showKeyboard(); // rotated while typing the amount
        }
    }

    private void createCommonUI(LinearLayout layout) {
        noteText = new EditText(this);
        noteText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        noteText.setHint(R.string.note);
        noteText.setMinHeight(Math.round(48 * getResources().getDisplayMetrics().density));
        layout.addView(noteText);

        if (projectSelector.isShow()) {
            EditorChoices projects = new EditorChoices(layout, R.string.project, R.id.project, 2, 2, item -> {
                if (item.id == 0 || projectSelector.getSelectedEntityId() == item.id) projectSelector.selectEntity(null);
                else projectSelector.selectEntity(item.id);
            });
            projectSelector.bindChoices(projects, usage.projects);
        }

        Button bSave = findViewById(R.id.bSave);
		bSave.setOnClickListener(arg0 -> saveAndFinish());

        Button bCancel = findViewById(R.id.bCancel);
		bCancel.setOnClickListener(arg0 -> {
            setResult(RESULT_CANCELED);
            finish();
        });
    }

    protected abstract void fetchData();

    /** The amount header made by {@link #createAmountUI}. */
    protected abstract RateLayoutView amounts();

    /** Builds the amount header in the form's editor_amounts area, as on the main editor. */
    protected abstract void createAmountUI(LinearLayout amounts);

    protected abstract void createChoicesUI(LinearLayout layout);

    @Override
    protected void onClick(View v, int id) {
        projectSelector.onClick(id);
    }

    @Override
    public void onSelectedPos(int id, int selectedPos) {
        projectSelector.onSelectedPos(id, selectedPos);
    }

    @Override
    public void onSelectedId(int id, long selectedId) {
        projectSelector.onSelectedId(id, selectedId);
    }

    @Override
    protected void onResult(int requestCode, int resultCode, Intent data) {
        super.onResult(requestCode, resultCode, data);
        projectSelector.onResult(requestCode, resultCode, data);
    }

    private void saveAndFinish() {
        Intent data = new Intent();
        if (updateFromUI()) {
            split.toIntentAsSplit(data);
            setResult(Activity.RESULT_OK, data);
            finish();
        }
    }

    private static final String SPLIT_STATE = "split_form";
    private static final String SPLIT_TYPING = "split_typing";
    static final String NEW_SPLIT_EXTRA = "new_split";

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        readUI();
        outState.putSerializable(SPLIT_STATE, split.clone());
        outState.putBoolean(SPLIT_TYPING, amounts().isTypingAmount());
    }

    /** Copies the fields into the split without checking them. */
    protected void readUI() {
        split.note = text(noteText);
        if (projectSelector.isShow()) {
            split.projectId = projectSelector.getSelectedEntityId();
        }
    }

    protected boolean updateFromUI() {
        readUI();
        return true;
    }

    protected void updateUI() {
        projectSelector.selectEntity(split.projectId);
        setNote(split.note);
    }

    private void setNote(String note) {
        noteText.setText(note);
    }

    protected void setUnsplitAmount(long amount) {
        Currency currency = getCurrency();
        utils.setAmountText(unsplitAmountText, currency, amount, false);
    }

    protected Currency getCurrency() {
        return originalCurrency != null ? originalCurrency : (fromAccount != null ? fromAccount.currency : Currency.defaultCurrency());
    }

}
