package ru.orangesoftware.financisto.activity;

import ru.orangesoftware.financisto.icons.EntityIcon;

import android.widget.LinearLayout;
import android.widget.Toast;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.widget.RateLayoutView;

/**
 * Created by IntelliJ IDEA.
 * User: Denis Solonenko
 * Date: 4/21/11 7:17 PM
 */
public class SplitTransferActivity extends AbstractSplitActivity {

    RateLayoutView rateView;

    private EditorChoices destinations;
    private LinearLayout conversion;

    public SplitTransferActivity() {
        super(R.layout.split_fixed);
    }

    @Override
    protected void createAmountUI(LinearLayout amounts) {
        // Keep the destination tiles still when the exchange rate appears.
        conversion = new LinearLayout(this);
        conversion.setOrientation(LinearLayout.VERTICAL);
        rateView = new RateLayoutView(this, x, amounts);
        rateView.createTransferUI(conversion);
        rateView.setAmountFromChangeListener((oldAmount, newAmount) -> setUnsplitAmount(split.unsplitAmount - newAmount));
    }

    @Override
    protected void createChoicesUI(LinearLayout layout) {
        destinations = new EditorChoices(layout, R.string.editor_to_account, R.id.account_to, 2, 4,
                item -> selectToAccount(item.id));
        var accounts = db.getAllAccountsList();
        accounts.removeIf(a -> !a.isActive || a.id == split.fromAccountId);
        destinations.populate(accounts, usage.to, EntityIcon::account);
        layout.addView(conversion);
    }

    @Override
    protected RateLayoutView amounts() {
        return rateView;
    }

    @Override
    protected void fetchData() {
        // Destination filtering needs the split, which is loaded before createChoicesUI.
    }

    @Override
    protected void updateUI() {
        super.updateUI();
        selectFromAccount(split.fromAccountId);
        selectToAccount(split.toAccountId);
        setFromAmount(split.fromAmount);
        setToAmount(split.toAmount);
    }

    @Override
    protected void readUI() {
        super.readUI();
        split.fromAmount = rateView.getFromAmount();
        split.toAmount = rateView.getToAmount();
    }

    @Override
    protected boolean updateFromUI() {
        super.updateFromUI();
        if (split.toAccountId <= 0) {
            Toast.makeText(this, R.string.select_to_account, Toast.LENGTH_SHORT).show();
            return false;
        }
        if (split.fromAccountId == split.toAccountId) {
            Toast.makeText(this, R.string.select_to_account_differ_from_to_account, Toast.LENGTH_SHORT).show();
            return false;
        }
        return rateView.checkConversion();
    }

    private void selectFromAccount(long accountId) {
        if (accountId > 0) {
            Account account = db.getAccount(accountId);
            rateView.selectCurrencyFrom(account.currency);
        }
    }

    private void selectToAccount(long accountId) {
        if (accountId > 0) {
            Account account = db.getAccount(accountId);
            rateView.selectCurrencyTo(account.currency);
            destinations.selectAccount(account);
            split.toAccountId = accountId;
        }
    }

    private void setFromAmount(long amount) {
        rateView.setFromAmount(amount);
    }

    private void setToAmount(long amount) {
        rateView.setToAmount(amount);
    }
}
