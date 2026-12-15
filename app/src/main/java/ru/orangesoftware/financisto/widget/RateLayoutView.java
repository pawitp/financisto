package ru.orangesoftware.financisto.widget;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.FragmentActivity;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.activity.AbstractActivity;
import ru.orangesoftware.financisto.activity.ActivityLayout;
import ru.orangesoftware.financisto.model.Currency;

import static ru.orangesoftware.financisto.activity.AbstractActivity.setVisibility;

/**
 * Created by IntelliJ IDEA.
 * User: Denis Solonenko
 * Date: 6/24/11 6:45 PM
 */
public class RateLayoutView implements RateNodeOwner {

    private final AbstractActivity activity;
    private final ActivityLayout x;
    private final LinearLayout layout;

    private AmountInput amountInputFrom;
    private AmountInput amountInputTo;

    private RateNode rateNode;
    private View amountInputFromNode;
    private View amountInputToNode;
    private int amountFromTitleId;
    private int amountToTitleId;

    private AmountInput.OnAmountChangedListener amountFromChangeListener;
    private AmountInput.OnAmountChangedListener amountToChangeListener;

    private Currency currencyFrom;
    private Currency currencyTo;

    public RateLayoutView(AbstractActivity activity, ActivityLayout x, LinearLayout layout) {
        this.activity = activity;
        this.x = x;
        this.layout = layout;
    }

    public void setAmountFromChangeListener(AmountInput.OnAmountChangedListener amountFromChangeListener) {
        this.amountFromChangeListener = amountFromChangeListener;
    }

    private void createUI(int fromAmountTitleId, int toAmountTitleId, LinearLayout conversion) {
        //amount from
        amountInputFrom = AmountInput.build(activity);
        // The two inputs share child ids, so restored view state would land in the wrong one;
        // the editors restore both amounts from their own saved state.
        amountInputFrom.setSaveFromParentEnabled(false);
        amountInputFrom.setOwner(activity);
        amountInputFrom.setExpense();
        amountFromTitleId = fromAmountTitleId;
        if (layout.getId() == R.id.editor_amounts) {
            amountInputFrom.styleEditorAmount(fromAmountTitleId == R.string.amount ? activity : null);
            LinearLayout row = new LinearLayout(activity);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setBaselineAligned(false);
            row.addView(amountInputFrom, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            TextView unit = new TextView(activity);
            unit.setId(R.id.label);
            unit.setText(R.string.currency);
            unit.setGravity(android.view.Gravity.CENTER);
            int size = Math.round(48 * activity.getResources().getDisplayMetrics().density);
            unit.setMinWidth(size);
            unit.setMinHeight(size);
            row.addView(unit);
            layout.addView(row);
            amountInputFromNode = row;
        } else {
            amountInputFromNode = x.addEditNode(layout, fromAmountTitleId, amountInputFrom);
        }
        //amount to & rate
        amountInputTo = AmountInput.build(activity);
        amountInputTo.setSaveFromParentEnabled(false);
        amountInputTo.setOwner(activity);
        if (layout.getId() == R.id.editor_amounts) {
            amountInputTo.styleEditorAmount(null);
        }
        amountInputTo.setIncome();
        amountToTitleId = toAmountTitleId;
        if (layout.getId() == R.id.editor_amounts) {
            LinearLayout row = new LinearLayout(activity);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setBaselineAligned(false);
            TextView label = new TextView(activity);
            label.setId(R.id.label);
            label.setText(toAmountTitleId);
            label.setTextColor(activity.getColor(R.color.ui_text_secondary));
            row.addView(label);
            row.addView(amountInputTo, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            conversion.addView(row);
            amountInputToNode = row;
        } else {
            amountInputToNode = x.addEditNode(conversion, toAmountTitleId, amountInputTo);
        }
        amountInputTo.setOnAmountChangedListener(onAmountToChangedListener);
        amountInputFrom.setOnAmountChangedListener(onAmountFromChangedListener);
        setVisibility(amountInputToNode, View.GONE);
        rateNode = new RateNode(this, x, conversion);
        setVisibility(rateNode.rateInfoNode, View.GONE);
    }

    /** Whether the user is typing the amount: it has the cursor and the keyboard is up. */
    public boolean isTypingAmount() {
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(amountInputFrom);
        return amountInputFrom.hasAmountFocus() && insets != null && insets.isVisible(WindowInsetsCompat.Type.ime());
    }

    /** Puts the cursor in the amount with the keyboard up; from onCreate, before the window is shown. */
    public void showKeyboard() {
        EditText field = amountInputFrom.focusAmount();
        Window window = activity.getWindow();
        // Opens it with the window when the screen is new; replaces the whole mode, so the form
        // still resizes above the keyboard.
        int resize = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        int state = window.getAttributes().softInputMode & WindowManager.LayoutParams.SOFT_INPUT_MASK_STATE;
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE | resize);
        field.getViewTreeObserver().addOnWindowFocusChangeListener(new ViewTreeObserver.OnWindowFocusChangeListener() {
            @Override
            public void onWindowFocusChanged(boolean hasFocus) {
                if (!hasFocus) return;
                field.getViewTreeObserver().removeOnWindowFocusChangeListener(this);
                // Coming back from a split part or a list should not bring the keyboard back.
                window.setSoftInputMode(state | resize);
                // A screen rebuilt after rotation keeps the mode it opened with, so ask here. Posted,
                // so the field is connected to the keyboard first; some keyboards connect slowly, so
                // ask again a little later if it is still not up.
                field.post(() -> showIme(window, field));
                field.postDelayed(() -> showIme(window, field), 300);
            }
        });
    }

    private static void showIme(Window window, EditText field) {
        if (!field.isFocused() || !field.hasWindowFocus()) return;
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(field);
        if (insets != null && insets.isVisible(WindowInsetsCompat.Type.ime())) return;
        WindowCompat.getInsetsController(window, field).show(WindowInsetsCompat.Type.ime());
        InputMethodManager imm = field.getContext().getSystemService(InputMethodManager.class);
        if (imm != null) imm.showSoftInput(field, 0);
    }

    public void createTransferUI() {
        createTransferUI(layout);
    }

    public void createTransferUI(LinearLayout conversion) {
        createUI(R.string.amount_from, R.string.editor_amount_in, conversion);
        amountInputFrom.disableIncomeExpenseButton();
        amountInputTo.disableIncomeExpenseButton();
    }

    public void createTransactionUI() {
        createUI(R.string.amount, R.string.amount, layout);
        amountInputTo.disableIncomeExpenseButton();
    }

    public void setIncome() {
        amountInputFrom.setIncome();
        amountInputTo.setIncome();
    }

    public void setExpense() {
        amountInputFrom.setExpense();
        amountInputTo.setExpense();
    }

    public boolean isExpense() {
        return amountInputFrom.isExpense();
    }

    public void selectCurrencyFrom(Currency currency) {
        boolean changed = currencyFrom != null && currencyFrom.id != currency.id;
        currencyFrom = currency;
        amountInputFrom.setCurrency(currencyFrom);
        updateTitle(amountInputFromNode, amountFromTitleId, currencyFrom);
        checkNeedRate(changed);
    }

    public void selectCurrencyTo(Currency currency) {
        boolean changed = currencyTo != null && currencyTo.id != currency.id;
        currencyTo = currency;
        amountInputTo.setCurrency(currencyTo);
        updateTitle(amountInputToNode, amountToTitleId, currencyTo);
        checkNeedRate(changed);
    }

    private boolean currencyPicker;

    public void enableCurrencyPicker(View.OnClickListener open) {
        currencyPicker = true;
        TextView label = amountInputFromNode.findViewById(R.id.label);
        label.setBackgroundResource(R.drawable.editor_control);
        label.setTextColor(activity.getColor(R.color.ui_accent));
        label.setText(activity.getString(R.string.editor_selector, activity.getString(R.string.currency)));
        label.setOnClickListener(open);
        amountInputFromNode.setId(R.id.original_currency);
    }

    private void updateTitle(View node, int titleId, Currency currency) {
        TextView title = node.findViewById(R.id.label);
        if (layout.getId() == R.id.editor_amounts && node == amountInputFromNode) {
            String unit = currency != null && currency.id > 0 ? currency.name : activity.getString(R.string.currency);
            title.setText(currencyPicker ? activity.getString(R.string.editor_selector, unit) : unit);
        } else if (currency != null && currency.id > 0) {
            title.setText(activity.getString(titleId)+" ("+currency.name+")");
        } else {
            title.setText(activity.getString(titleId));
        }
    }

    private void checkNeedRate(boolean changed) {
        if (changed) {
            // A credit entered for the previous currency pair must never be relabelled.
            amountInputTo.setOnAmountChangedListener(null);
            amountInputTo.setAmount(0);
            amountInputTo.setOnAmountChangedListener(onAmountToChangedListener);
            rateNode.clearRate();
        }
        if (isDifferentCurrencies()) {
            setVisibility(rateNode.rateInfoNode, View.VISIBLE);
            setVisibility(amountInputToNode, View.VISIBLE);
            if (!changed) calculateRate();
        } else {
            setVisibility(rateNode.rateInfoNode, View.GONE);
            setVisibility(amountInputToNode, View.GONE);
        }
    }

    private void calculateRate() {
        long amountFrom = amountInputFrom.getAmount();
        long amountTo = amountInputTo.getAmount();
        float r = 1.0f*amountTo/amountFrom;
        if (Float.isFinite(r)) {
            rateNode.setRate(r);
        }
        rateNode.updateRateInfo();
    }

    public long getFromAmount() {
        return amountInputFrom.getAmount();
    }

    public long getToAmount() {
        if (isDifferentCurrencies()) {
            return amountInputTo.getAmount();
        } else {
            return -amountInputFrom.getAmount();
        }
    }

    public boolean checkConversion() {
        if (isDifferentCurrencies() && (getFromAmount() == 0) != (getToAmount() == 0)) {
            android.widget.Toast.makeText(activity, R.string.editor_missing_conversion,
                    android.widget.Toast.LENGTH_LONG).show();
            return false;
        }
        return true;
    }

    public boolean isDifferentCurrencies() {
        return currencyFrom != null && currencyTo != null && currencyFrom.id != currencyTo.id;
    }

    private final AmountInput.OnAmountChangedListener onAmountFromChangedListener = new AmountInput.OnAmountChangedListener(){
        @Override
        public void onAmountChanged(long oldAmount, long newAmount) {
            double r = rateNode.getRate();
            // A direction toggle only changes the sign. The displayed rate is rounded.
            if (r > 0 && oldAmount != -newAmount) {
                long amountFrom = amountInputFrom.getAmount();
                long amountTo = Math.round(r*amountFrom);
                amountInputTo.setOnAmountChangedListener(null);
                amountInputTo.setAmount(amountTo);
                amountInputTo.setOnAmountChangedListener(onAmountToChangedListener);
            } else {
                long amountFrom = amountInputFrom.getAmount();
                long amountTo = amountInputTo.getAmount();
                if (amountFrom != 0) {
                    rateNode.setRate(1.0f * amountTo / amountFrom);
                }
            }
            if (amountInputFrom.isIncomeExpenseEnabled()) {
                if (amountInputFrom.isExpense()) {
                    amountInputTo.setExpense();
                } else {
                    amountInputTo.setIncome();
                }
            }
            rateNode.updateRateInfo();
            if (amountFromChangeListener != null) {
                amountFromChangeListener.onAmountChanged(oldAmount, newAmount);
            }
        }
    };

    private final AmountInput.OnAmountChangedListener onAmountToChangedListener = new AmountInput.OnAmountChangedListener(){
        @Override
        public void onAmountChanged(long oldAmount, long newAmount) {
            long amountFrom = amountInputFrom.getAmount();
            long amountTo = amountInputTo.getAmount();
            if (amountFrom != 0) {
                rateNode.setRate(1.0f * amountTo / amountFrom);
            }
            rateNode.updateRateInfo();
            if (amountToChangeListener != null) {
                amountToChangeListener.onAmountChanged(oldAmount, newAmount);
            }
        }
    };

    public void setFromAmount(long fromAmount) {
        amountInputFrom.setAmount(fromAmount);
        calculateRate();
    }

    public void setToAmount(long toAmount) {
        amountInputTo.setAmount(toAmount);
        calculateRate();
    }

    private void updateToAmountFromRate() {
        double r = rateNode.getRate();
        long amountFrom = amountInputFrom.getAmount();
        long amountTo = (long)Math.floor(r*amountFrom);
        amountInputTo.setOnAmountChangedListener(null);
        amountInputTo.setAmount(amountTo);
        rateNode.updateRateInfo();
        amountInputTo.setOnAmountChangedListener(onAmountToChangedListener);
    }

    @Override
    public void onBeforeRateDownload() {
        amountInputFrom.setEnabled(false);
        amountInputTo.setEnabled(false);
        rateNode.disableAll();
    }

    @Override
    public Currency getCurrencyFrom() {
        return currencyFrom;
    }

    @Override
    public Currency getCurrencyTo() {
        return currencyTo;
    }

    public long getCurrencyToId() {
        return currencyTo != null ? currencyTo.id : 0;
    }

    @Override
    public void onAfterRateDownload() {
        amountInputFrom.setEnabled(true);
        amountInputTo.setEnabled(true);
        rateNode.enableAll();
    }

    @Override
    public void onSuccessfulRateDownload() {
        updateToAmountFromRate();
    }

    @Override
    public void onRateChanged() {
        updateToAmountFromRate();
    }

    @Override
    public FragmentActivity getActivity() {
        return activity;
    }

    public void selectSameCurrency(Currency currency) {
        selectCurrencyFrom(currency);
        selectCurrencyTo(currency);
    }

}
