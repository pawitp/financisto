package ru.orangesoftware.financisto.activity;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Paint;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StrikethroughSpan;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.databinding.SuggestionFieldBinding;
import ru.orangesoftware.financisto.databinding.SuggestionItemBinding;
import ru.orangesoftware.financisto.databinding.SuggestionPageBinding;
import ru.orangesoftware.financisto.databinding.SuggestionReviewBinding;
import ru.orangesoftware.financisto.db.DatabaseHelper.TransactionColumns;
import ru.orangesoftware.financisto.model.Transaction;
import ru.orangesoftware.financisto.suggest.AppliedBatches;
import ru.orangesoftware.financisto.suggest.Applier;
import ru.orangesoftware.financisto.suggest.Checker;
import ru.orangesoftware.financisto.suggest.Outcome;
import ru.orangesoftware.financisto.suggest.Suggestion;
import ru.orangesoftware.financisto.suggest.Suggestion.Change;
import ru.orangesoftware.financisto.suggest.Suggestion.Op;
import ru.orangesoftware.financisto.suggest.SuggestionDrafts;
import ru.orangesoftware.financisto.suggest.TrustedApps;

/**
 * Suggested changes from another app (docs/suggestions.md): a batch of additions, edits and
 * deletions. The list shows one compact row for each, by date, with a checkbox; tapping a row
 * opens its page, with every field and the reason, and swiping moves between the pages. Nothing
 * is written until Apply, which writes the ticked changes in one database transaction. An
 * addition or edit can instead be edited in the transaction form and saved from there on its own.
 *
 * <p>Exported. The calling app must start it for a result, so that it can be named, and must be
 * one the user allowed (asked here the first time).
 */
public class SuggestionActivity extends AbstractActivity {

    public static final String ACTION = "ru.orangesoftware.financisto.action.SUGGEST_CHANGES";
    public static final String EXTRA_SUGGESTION = "ru.orangesoftware.financisto.extra.SUGGESTION";
    public static final String EXTRA_RESULT = "ru.orangesoftware.financisto.extra.SUGGESTION_RESULT";
    public static final String EXTRA_ERROR = "ru.orangesoftware.financisto.extra.SUGGESTION_ERROR";
    /** With {@link #ERROR_INVALID}: what is wrong with the batch, for the app's developer. */
    public static final String EXTRA_ERROR_DETAIL = "ru.orangesoftware.financisto.extra.SUGGESTION_ERROR_DETAIL";

    public static final String ERROR_NOT_FOR_RESULT = "not_for_result";
    public static final String ERROR_NOT_ALLOWED = "not_allowed";
    public static final String ERROR_INVALID = "invalid";

    private static final String STATE_SELECTED = "suggestionSelected";
    private static final String STATE_OUTCOMES = "suggestionOutcomes";
    private static final String STATE_PAGE = "suggestionPage";
    private static final String STATE_ORDER = "suggestionOrder";
    private static final String STATE_TRIED = "suggestionTried";
    /** A form opened for change i reports with request code FORM_REQUEST + i. */
    private static final int FORM_REQUEST = 7000;

    private SuggestionReviewBinding binding;
    private String caller;
    private Suggestion suggestion;
    private boolean[] selected;
    /** What became of each change so far: null until applied. */
    private Outcome[] outcomes;
    private Checker.Plan[] plans;
    private SuggestionDescriber describer;
    /** The changes in the order shown: by date, those that cannot be applied last. Kept once shown. */
    private int[] order;
    /** The page open, or -1 for the list. */
    private int restoredPage = -1;
    /**
     * Whether the user has tapped Apply. Until then the result says only what was applied: why a
     * change can't be applied would tell the app about transactions the user chose not to touch.
     */
    private boolean tried;
    private AlertDialog trustDialog;
    private final OnBackPressedCallback closePage = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            showList();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Another app's window drawn over this one must not be able to steer the user into Allow or Apply.
        getWindow().setHideOverlayWindows(true);
        binding = SuggestionReviewBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setTitle(R.string.suggestions_title);
        // Nothing of the batch shows until the app is allowed.
        binding.getRoot().setVisibility(View.INVISIBLE);

        caller = getCallingPackage();
        if (caller == null) {
            refuse(ERROR_NOT_FOR_RESULT, getString(R.string.suggestions_refused_not_for_result));
            return;
        }
        try {
            suggestion = Suggestion.parse(getIntent().getStringExtra(EXTRA_SUGGESTION));
        } catch (Suggestion.FormatException e) {
            // The detail goes only to the app: from an app not yet allowed, it is not for the screen.
            Toast.makeText(this, R.string.suggestions_refused_invalid, Toast.LENGTH_LONG).show();
            setResult(RESULT_CANCELED, new Intent().putExtra(EXTRA_ERROR, ERROR_INVALID).putExtra(EXTRA_ERROR_DETAIL, e.getMessage()));
            finish();
            return;
        }
        int n = suggestion.changes.size();
        selected = new boolean[n];
        outcomes = new Outcome[n];
        boolean restored = restore(savedInstanceState);
        getOnBackPressedDispatcher().addCallback(this, closePage);

        String certificates = TrustedApps.certificates(this, caller);
        if (certificates == null) {
            refuse(ERROR_NOT_ALLOWED, null);
        } else if (TrustedApps.isTrusted(this, caller, certificates)) {
            show(restored);
        } else {
            askTrust(certificates, restored);
        }
    }

    private void refuse(String error, String message) {
        if (message != null) {
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        }
        setResult(RESULT_CANCELED, new Intent().putExtra(EXTRA_ERROR, error));
        finish();
    }

    private void askTrust(String certificates, boolean restored) {
        String label = TrustedApps.label(this, caller);
        trustDialog = new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.suggestions_allow_title, label))
                .setMessage(getString(R.string.suggestions_allow_message, label, caller, TrustedApps.fingerprint(certificates)))
                .setPositiveButton(R.string.suggestions_allow, (d, w) -> {
                    TrustedApps.trust(this, caller, certificates);
                    show(restored);
                })
                .setNegativeButton(R.string.suggestions_deny, (d, w) -> refuse(ERROR_NOT_ALLOWED, null))
                .setOnCancelListener(d -> refuse(ERROR_NOT_ALLOWED, null))
                .show();
    }

    private void show(boolean restored) {
        binding.getRoot().setVisibility(View.VISIBLE);
        int n = suggestion.changes.size();
        if (!restored) {
            // The same batch sent again: what was applied of it then is not offered again.
            outcomes = AppliedBatches.load(this, caller, suggestion);
        }
        plans = new Checker.Plan[n];
        check();
        for (int i = 0; i < n; i++) {
            boolean selectable = isSelectable(i);
            selected[i] = selectable && (selected[i] || !restored);
        }
        if (order == null) {
            order = order();
        }

        binding.title.setText(suggestion.title != null ? suggestion.title : getString(R.string.suggestions_title));
        binding.source.setText(getString(R.string.suggestions_from, TrustedApps.label(this, caller)));
        binding.counts.setText(counts());

        binding.list.setLayoutManager(new LinearLayoutManager(this));
        binding.list.setAdapter(new RowAdapter());
        binding.pager.setAdapter(new PageAdapter());
        binding.pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                updatePageBar();
                // Another change's box: show its state, not a tick being drawn.
                binding.include.jumpDrawablesToCurrentState();
            }
        });

        binding.selectAll.setOnClickListener(v -> {
            boolean all = binding.selectAll.isChecked();
            for (int i = 0; i < selected.length; i++) {
                selected[i] = all && isSelectable(i);
            }
            binding.list.getAdapter().notifyDataSetChanged();
            updateButtons();
        });
        binding.include.setOnClickListener(v -> {
            int i = order[binding.pager.getCurrentItem()];
            if (isSelectable(i)) {
                selected[i] = binding.include.isChecked();
                binding.list.getAdapter().notifyItemChanged(binding.pager.getCurrentItem());
                updateButtons();
            }
        });
        binding.bEdit.setOnClickListener(v -> edit(order[binding.pager.getCurrentItem()]));
        binding.bApply.setOnClickListener(v -> apply());
        binding.bCancel.setOnClickListener(v -> finish());
        updateButtons();
        publishResult();
        if (restoredPage >= 0 && restoredPage < n) {
            showPage(restoredPage);
        }
    }

    /**
     * Checks every change not yet applied against the database as it is now. An applied change
     * keeps its plan; after a restart it shows the transaction as saved.
     */
    private void check() {
        Checker checker = new Checker(db);
        for (int i = 0; i < plans.length; i++) {
            Change c = suggestion.changes.get(i);
            if (!isApplied(i)) {
                plans[i] = checker.check(c);
            } else if (plans[i] == null) {
                plans[i] = Checker.applied(c, null, c.op == Op.DELETE ? null : saved(outcomes[i].transactionId));
            }
        }
        describer = new SuggestionDescriber(this, checker);
    }

    /**
     * Takes in what another screen with the same batch applied meanwhile (the app may have opened
     * it twice), so that it is not applied again here. True if anything was taken.
     */
    private boolean takeRemembered() {
        Outcome[] remembered = AppliedBatches.load(this, caller, suggestion);
        boolean taken = false;
        for (int i = 0; i < remembered.length; i++) {
            if (remembered[i] != null && !isApplied(i)) {
                outcomes[i] = remembered[i];
                selected[i] = false;
                Change c = suggestion.changes.get(i);
                plans[i] = Checker.applied(c, plans[i] != null ? plans[i].before : null,
                        c.op == Op.DELETE ? null : saved(remembered[i].transactionId));
                taken = true;
            }
        }
        return taken;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (plans != null && takeRemembered()) {
            refresh();
        }
    }

    /** A transaction as it is in the database, or null if it is not there. */
    private Transaction saved(long id) {
        Transaction t = id > 0 ? db.getTransaction(id) : null;
        return t != null && t.id > 0 ? t : null;
    }

    private int[] order() {
        Integer[] positions = new Integer[plans.length];
        for (int i = 0; i < positions.length; i++) {
            positions[i] = i;
        }
        Arrays.sort(positions, Comparator
                .comparing((Integer i) -> !plans[i].ok())
                .thenComparingLong(i -> SuggestionDescriber.when(plans[i])));
        int[] order = new int[positions.length];
        for (int p = 0; p < order.length; p++) {
            order[p] = positions[p];
        }
        return order;
    }

    private String counts() {
        int add = 0, edit = 0, delete = 0;
        for (Change c : suggestion.changes) {
            if (c.op == Op.ADD) add++;
            else if (c.op == Op.EDIT) edit++;
            else if (c.op == Op.DELETE) delete++;
        }
        List<String> parts = new ArrayList<>();
        if (add > 0) parts.add(getString(R.string.suggestions_count_add, add));
        if (edit > 0) parts.add(getString(R.string.suggestions_count_edit, edit));
        if (delete > 0) parts.add(getString(R.string.suggestions_count_delete, delete));
        return String.join(", ", parts);
    }

    private boolean isSelectable(int i) {
        return plans[i].ok() && outcomes[i] == null;
    }

    private boolean isApplied(int i) {
        return outcomes[i] != null && outcomes[i].isApplied();
    }

    /**
     * Whether the change can be opened in the form: an addition or edit that can be applied, or an
     * edit refused only because the transaction changed, which the user may still want to make.
     */
    private boolean canEdit(int i) {
        Checker.Plan plan = plans[i];
        if (outcomes[i] != null || plan.change.op == Op.DELETE || plan.after == null) {
            return false;
        }
        return plan.ok() || Checker.CHANGED.equals(plan.invalid);
    }

    private void updateButtons() {
        int count = 0, selectable = 0;
        for (int i = 0; i < selected.length; i++) {
            if (isSelectable(i)) {
                selectable++;
                if (selected[i]) count++;
            }
        }
        binding.bApply.setText(count > 0 ? getString(R.string.suggestions_apply_n, count) : getString(R.string.suggestions_apply));
        // Once something is written, leaving doesn't undo it: the way out is Close, not Cancel.
        boolean anyApplied = false;
        for (int i = 0; i < outcomes.length; i++) {
            anyApplied |= isApplied(i);
        }
        binding.bCancel.setText(anyApplied ? R.string.close : R.string.cancel);
        binding.bApply.setEnabled(count > 0);
        binding.selectAll.setEnabled(selectable > 0);
        binding.selectAll.setChecked(selectable > 0 && count == selectable);
        if (binding.detailPage.getVisibility() == View.VISIBLE) {
            updatePageBar();
        }
    }

    // The pages.

    private void showPage(int position) {
        binding.pager.setCurrentItem(position, false);
        binding.detailPage.setVisibility(View.VISIBLE);
        binding.listPage.setVisibility(View.INVISIBLE);
        closePage.setEnabled(true);
        setUpArrow(true);
        updatePageBar();
        binding.include.jumpDrawablesToCurrentState();
    }

    private void showList() {
        int position = binding.pager.getCurrentItem();
        binding.detailPage.setVisibility(View.GONE);
        binding.listPage.setVisibility(View.VISIBLE);
        closePage.setEnabled(false);
        setUpArrow(false);
        setTitle(R.string.suggestions_title);
        binding.list.scrollToPosition(position);
    }

    private void setUpArrow(boolean show) {
        ActionBar bar = getSupportActionBar();
        if (bar != null) {
            bar.setDisplayHomeAsUpEnabled(show);
        }
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home && closePage.isEnabled()) {
            showList();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    /** The page's bar: the checkbox while the change can be selected, Edit while it can be edited. */
    private void updatePageBar() {
        int position = binding.pager.getCurrentItem();
        int i = order[position];
        setTitle(getString(R.string.suggestions_page_title, position + 1, order.length));
        boolean selectable = isSelectable(i);
        boolean editable = canEdit(i);
        binding.include.setVisibility(selectable ? View.VISIBLE : View.INVISIBLE);
        binding.include.setChecked(selectable && selected[i]);
        binding.bEdit.setVisibility(editable ? View.VISIBLE : View.GONE);
        binding.pageBar.setVisibility(selectable || editable ? View.VISIBLE : View.GONE);
    }

    // Applying.

    /**
     * Applies the ticked changes. If any of them is refused (the database changed since the screen
     * opened), the screen stays open to show why; otherwise it closes.
     */
    private void apply() {
        takeRemembered();
        boolean[] ticked = new boolean[selected.length];
        for (int i = 0; i < ticked.length; i++) {
            ticked[i] = selected[i] && isSelectable(i);
        }
        try {
            new Applier(db).apply(suggestion, ticked, outcomes);
        } catch (RuntimeException e) {
            Toast.makeText(this, getString(R.string.suggestions_apply_failed, e.getMessage()), Toast.LENGTH_LONG).show();
            refresh();
            return;
        }
        tried = true;
        // Only what was applied is final: a refused change is checked again like any other, and
        // may be edited in the form (or become valid again).
        for (int i = 0; i < outcomes.length; i++) {
            if (outcomes[i] != null && !outcomes[i].isApplied()) {
                outcomes[i] = null;
            }
        }
        int applied = 0, refused = 0;
        for (int i = 0; i < ticked.length; i++) {
            if (ticked[i]) {
                if (isApplied(i)) {
                    applied++;
                } else {
                    refused++;
                }
            }
        }
        if (refused > 0) {
            refresh();
            Toast.makeText(this, getString(R.string.suggestions_some_refused, applied, refused), Toast.LENGTH_LONG).show();
            return;
        }
        publishResult();
        if (applied > 0) {
            Toast.makeText(this, getString(R.string.suggestions_done, applied), Toast.LENGTH_SHORT).show();
        }
        finish();
    }

    /** Checks every change again: the database may have changed meanwhile, for example in the form. */
    private void refresh() {
        check();
        for (int i = 0; i < plans.length; i++) {
            selected[i] &= isSelectable(i);
        }
        binding.list.getAdapter().notifyDataSetChanged();
        binding.pager.getAdapter().notifyDataSetChanged();
        updateButtons();
        publishResult();
    }

    /**
     * The result as it stands, so that leaving the screen at any point reports what was applied;
     * and the applied changes remembered, in case the same batch comes again.
     */
    private void publishResult() {
        Outcome[] results = new Outcome[outcomes.length];
        for (int i = 0; i < results.length; i++) {
            if (isApplied(i)) {
                results[i] = outcomes[i];
            } else if (tried && plans != null && !plans[i].ok()) {
                results[i] = Outcome.invalid(plans[i].invalid);
            } else {
                results[i] = Outcome.skipped();
            }
        }
        setResult(RESULT_OK, new Intent().putExtra(EXTRA_RESULT, Outcome.result(suggestion.id, results)));
        AppliedBatches.save(this, caller, suggestion, outcomes);
    }

    /** Opens an addition or edit in the transaction form, checked again first. */
    private void edit(int i) {
        if (takeRemembered()) {
            refresh();
        }
        if (!canEdit(i)) {
            return;
        }
        Checker.Plan plan = new Checker(db).check(suggestion.changes.get(i));
        plans[i] = plan;
        if (!canEdit(i)) {
            refresh();
            return;
        }
        Intent intent = new Intent(this, plan.after.isTransfer() ? TransferActivity.class : TransactionActivity.class);
        intent.putExtra(AbstractTransactionActivity.SUGGESTION_DRAFT_EXTRA, SuggestionDrafts.put(plan.after, plan.newPayee, plan.change.op == Op.EDIT ? plan.before : null));
        startForResult(intent, FORM_REQUEST + i);
    }

    @Override
    protected void onResult(int requestCode, int resultCode, Intent data) {
        super.onResult(requestCode, resultCode, data);
        int i = requestCode - FORM_REQUEST;
        if (outcomes == null || i < 0 || i >= outcomes.length) {
            return;
        }
        if (resultCode == RESULT_OK && data != null) {
            long id = data.getLongExtra(TransactionColumns._id.name(), -1);
            if (id > 0) {
                // Show what was saved, and say "with your changes" only if the user changed something.
                Transaction saved = saved(id);
                Checker.Plan plan = plans != null ? plans[i] : null;
                boolean edited = plan == null || plan.after == null || saved == null || differs(saved, plan.after, plan.newPayee);
                outcomes[i] = Outcome.applied(id, edited);
                if (plans != null) {
                    plans[i] = Checker.applied(suggestion.changes.get(i), plan != null ? plan.before : null, saved);
                }
            }
        }
        if (plans != null) {
            refresh();
        }
    }

    /** Whether the form saved something other than what was suggested. */
    private boolean differs(Transaction saved, Transaction suggested, String newPayee) {
        String savedPayee = describerPayee(saved.payeeId);
        String suggestedPayee = newPayee != null ? newPayee : describerPayee(suggested.payeeId);
        return saved.fromAccountId != suggested.fromAccountId || saved.toAccountId != suggested.toAccountId
                || saved.fromAmount != suggested.fromAmount || saved.toAmount != suggested.toAmount
                || saved.dateTime != suggested.dateTime || saved.categoryId != suggested.categoryId
                || saved.status != suggested.status
                || saved.originalCurrencyId != suggested.originalCurrencyId
                || (saved.originalCurrencyId > 0 && saved.originalFromAmount != suggested.originalFromAmount)
                || !Objects.equals(emptyToNull(saved.note), emptyToNull(suggested.note))
                || !Suggestion.sameName(savedPayee, suggestedPayee);
    }

    private String describerPayee(long id) {
        return new Checker(db).payeeTitle(id);
    }

    private static String emptyToNull(String s) {
        return s == null || s.isEmpty() ? null : s;
    }

    @Override
    protected void onClick(View v, int id) {
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (outcomes != null) {
            outState.putBooleanArray(STATE_SELECTED, selected);
            String[] saved = new String[outcomes.length];
            for (int i = 0; i < outcomes.length; i++) {
                try {
                    saved[i] = outcomes[i] != null ? outcomes[i].toJson().toString() : null;
                } catch (JSONException e) {
                    throw new IllegalStateException(e);
                }
            }
            outState.putStringArray(STATE_OUTCOMES, saved);
            outState.putInt(STATE_PAGE, binding.detailPage.getVisibility() == View.VISIBLE ? binding.pager.getCurrentItem() : -1);
            outState.putIntArray(STATE_ORDER, order);
            outState.putBoolean(STATE_TRIED, tried);
        }
    }

    private boolean restore(Bundle state) {
        if (state == null) {
            return false;
        }
        boolean[] s = state.getBooleanArray(STATE_SELECTED);
        String[] o = state.getStringArray(STATE_OUTCOMES);
        if (s == null || o == null || s.length != selected.length || o.length != outcomes.length) {
            return false;
        }
        System.arraycopy(s, 0, selected, 0, s.length);
        for (int i = 0; i < o.length; i++) {
            try {
                outcomes[i] = o[i] != null ? Outcome.fromJson(new JSONObject(o[i])) : null;
            } catch (JSONException e) {
                outcomes[i] = null;
            }
        }
        restoredPage = state.getInt(STATE_PAGE, -1);
        int[] savedOrder = state.getIntArray(STATE_ORDER);
        if (savedOrder != null && savedOrder.length == outcomes.length) {
            order = savedOrder;
        }
        tried = state.getBoolean(STATE_TRIED, false);
        return true;
    }

    @Override
    protected void onDestroy() {
        if (trustDialog != null) {
            trustDialog.dismiss();
        }
        super.onDestroy();
    }

    // Showing a change.

    private String invalidText(Checker.Plan plan) {
        switch (plan.invalid) {
            case Checker.CHANGED:
                return getString(R.string.suggestions_invalid_changed);
            case Checker.MISSING:
                return getString(R.string.suggestions_invalid_missing);
            case Checker.ACCOUNT:
                return getString(R.string.suggestions_invalid_account);
            case Checker.CATEGORY:
                return getString(R.string.suggestions_invalid_category);
            case Checker.CURRENCY:
                return getString(R.string.suggestions_invalid_currency);
            case Checker.SPLIT:
                return getString(R.string.suggestions_invalid_split);
            case Checker.TEMPLATE:
                return getString(R.string.suggestions_invalid_template);
            default:
                return getString(R.string.suggestions_invalid_invalid, plan.detail != null ? plan.detail : "");
        }
    }

    /** What the page's banner says: applied, or why the change cannot be applied; null for neither. */
    private String state(int i) {
        if (isApplied(i)) {
            return getString(outcomes[i].edited ? R.string.suggestions_applied_edited : R.string.suggestions_applied);
        }
        if (plans[i].ok()) {
            return null;
        }
        String text = invalidText(plans[i]);
        String seen = describer.seen(plans[i]);
        return seen == null ? text : text + "\n" + getString(R.string.suggestions_seen, TrustedApps.label(this, caller), seen);
    }

    /** The amount, coloured as in the blotter; on a page, an edited amount follows the old one struck through. */
    private void setAmount(TextView view, Checker.Plan plan, boolean enabled, boolean withBefore) {
        String amount = describer.amount(plan);
        String before = withBefore ? describer.amountBefore(plan) : null;
        if (amount == null || before == null) {
            view.setText(amount);
        } else {
            SpannableStringBuilder text = new SpannableStringBuilder();
            appendStruck(text, before);
            text.setSpan(new RelativeSizeSpan(0.7f), 0, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.append("  ").append(amount);
            view.setText(text);
        }
        view.setContentDescription(amount != null && before != null
                ? getString(R.string.suggestions_was, getString(R.string.amount), amount, before) : null);
        long value = describer.amountValue(plan);
        boolean transfer = SuggestionDescriber.shown(plan) != null && SuggestionDescriber.shown(plan).isTransfer();
        view.setTextColor(getColor(!enabled ? R.color.ui_text_secondary
                : transfer ? R.color.transfer_color
                : value > 0 ? R.color.positive_amount : value < 0 ? R.color.negative_amount : R.color.zero_amount));
        strike(view, plan.change.op == Op.DELETE);
    }

    private void appendStruck(SpannableStringBuilder text, String value) {
        int start = text.length();
        text.append(value);
        text.setSpan(new StrikethroughSpan(), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new ForegroundColorSpan(getColor(R.color.ui_text_secondary)), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private static void strike(TextView view, boolean strike) {
        view.setPaintFlags(strike ? view.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG
                : view.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
    }

    private void bindRow(SuggestionItemBinding b, int position) {
        int i = order[position];
        Checker.Plan plan = plans[i];
        boolean selectable = isSelectable(i);
        boolean enabled = selectable || isApplied(i);

        b.kind.setImageResource(describer.icon(plan));
        b.kind.setContentDescription(describer.kind(plan));
        b.kind.setImageTintList(ColorStateList.valueOf(getColor(R.color.ui_text_secondary)));
        b.date.setText(rowStatus(i, describer.shortDate(plan)));
        b.date.setTextColor(getColor(enabled ? R.color.ui_text_secondary : R.color.suggestion_warning_text));
        String headline = describer.headline(plan);
        b.headline.setText(headline);
        b.headline.setTextColor(getColor(enabled ? R.color.ui_text : R.color.ui_text_secondary));
        strike(b.headline, plan.change.op == Op.DELETE);
        setAmount(b.amount, plan, enabled, false);

        b.check.setContentDescription(headline);
        b.check.setOnCheckedChangeListener(null);
        b.check.setChecked(selectable ? selected[i] : isApplied(i));
        b.check.setEnabled(selectable);
        b.check.setOnCheckedChangeListener((v, checked) -> {
            selected[i] = checked;
            updateButtons();
        });
        b.getRoot().setOnClickListener(v -> showPage(position));
    }

    /** The row's second line: the date, and whether the change is applied or can't be. */
    private String rowStatus(int i, String date) {
        boolean dated = date != null && !date.isEmpty();
        if (isApplied(i)) {
            return dated ? getString(R.string.suggestions_row_applied, date) : getString(R.string.suggestions_row_applied_only);
        }
        if (!isSelectable(i)) {
            return dated ? getString(R.string.suggestions_row_refused, date) : getString(R.string.suggestions_row_refused_only);
        }
        return date;
    }

    private void bindPage(SuggestionPageBinding b, int position) {
        int i = order[position];
        Checker.Plan plan = plans[i];
        boolean enabled = isSelectable(i) || isApplied(i);

        b.kind.setText(describer.kind(plan));
        // An unreadable change has no kind to trust: the headline says so.
        b.kind.setVisibility(plan.change.error != null ? View.GONE : View.VISIBLE);
        b.headline.setText(describer.headline(plan));
        strike(b.headline, plan.change.op == Op.DELETE);
        setAmount(b.amount, plan, enabled, true);
        b.amount.setVisibility(b.amount.getText().length() == 0 ? View.GONE : View.VISIBLE);

        String state = state(i);
        b.state.setText(state);
        b.state.setVisibility(state == null ? View.GONE : View.VISIBLE);
        boolean warning = !isApplied(i) && !plan.ok();
        int stateText = getColor(warning ? R.color.suggestion_warning_text : R.color.ui_text);
        b.state.setTextColor(stateText);
        b.state.setBackgroundTintList(ColorStateList.valueOf(getColor(warning ? R.color.suggestion_warning_background : R.color.ui_bar)));
        b.state.setCompoundDrawablesRelativeWithIntrinsicBounds(isApplied(i) ? R.drawable.ic_suggest_status : R.drawable.ic_suggest_info, 0, 0, 0);
        b.state.setCompoundDrawableTintList(ColorStateList.valueOf(stateText));

        b.fields.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(b.fields.getContext());
        List<SuggestionDescriber.Field> fields = describer.fields(plan);
        b.divider.setVisibility(fields.isEmpty() ? View.GONE : View.VISIBLE);
        for (SuggestionDescriber.Field f : fields) {
            SuggestionFieldBinding line = SuggestionFieldBinding.inflate(inflater, b.fields, true);
            line.icon.setImageResource(f.icon);
            line.icon.setImageTintList(ColorStateList.valueOf(getColor(f.changed() ? R.color.ui_accent : R.color.ui_icon)));
            SpannableStringBuilder text = new SpannableStringBuilder(f.prefix);
            if (f.changed()) {
                appendStruck(text, f.before);
                text.append("  ");
            }
            text.append(f.after);
            line.value.setText(text);
            line.value.setTextColor(getColor(f.quiet ? R.color.ui_text_secondary : R.color.ui_text));
            line.getRoot().setContentDescription(f.changed()
                    ? getString(R.string.suggestions_was, f.label, f.prefix + f.after, f.before)
                    : f.label + ": " + f.prefix + f.after);
        }
    }

    private class RowAdapter extends RecyclerView.Adapter<Holder<SuggestionItemBinding>> {

        @NonNull
        @Override
        public Holder<SuggestionItemBinding> onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            SuggestionItemBinding b = SuggestionItemBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
            return new Holder<>(b, b.getRoot());
        }

        @Override
        public void onBindViewHolder(@NonNull Holder<SuggestionItemBinding> holder, int position) {
            bindRow(holder.binding, position);
        }

        @Override
        public int getItemCount() {
            return order.length;
        }
    }

    private class PageAdapter extends RecyclerView.Adapter<Holder<SuggestionPageBinding>> {

        @NonNull
        @Override
        public Holder<SuggestionPageBinding> onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            SuggestionPageBinding b = SuggestionPageBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
            return new Holder<>(b, b.getRoot());
        }

        @Override
        public void onBindViewHolder(@NonNull Holder<SuggestionPageBinding> holder, int position) {
            bindPage(holder.binding, position);
        }

        @Override
        public int getItemCount() {
            return order.length;
        }
    }

    private static class Holder<B> extends RecyclerView.ViewHolder {
        final B binding;

        Holder(B binding, View root) {
            super(root);
            this.binding = binding;
        }
    }
}
