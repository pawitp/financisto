package ru.orangesoftware.financisto.report;

import ru.orangesoftware.financisto.icons.EntityIcon;

import java.util.ArrayList;
import java.time.YearMonth;
import java.util.List;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.db.DatabaseHelper.TransactionColumns;
import ru.orangesoftware.financisto.graph.Report2DChart;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Currency;

import android.content.Context;

/**
 * 2D Chart Report to display monthly account results.
 *
 * @author Abdsandryk
 */
public class AccountByPeriodReport extends Report2DChart {

    public AccountByPeriodReport(Context context, DatabaseAdapter em, YearMonth startPeriod, int periodLength, Currency currency) {
        super(context, em, startPeriod, periodLength, currency);
    }

    @Override
    public EntityIcon getFilterIcon() {
        if (filterIds.isEmpty()) return null;
        long id = filterIds.get(currentFilterOrder);
        Account account = em.getAccount(id);
        return account == null ? null : EntityIcon.account(account);
    }

    /** An account's chart is in the account's own currency, so it needs no exchange rates. */
    @Override
    public Currency getCurrency() {
        if (filterIds.isEmpty()) return currency;
        Account account = em.getAccount(filterIds.get(currentFilterOrder));
        return account == null || account.currency == null ? currency : account.currency;
    }

    @Override
    public String getFilterName() {
        if (filterIds.size() > 0) {
            long accountId = filterIds.get(currentFilterOrder);
            Account a = em.getAccount(accountId);
            if (a != null) {
                return a.title;
            } else {
                return context.getString(R.string.no_account);
            }
        } else {
            // no category
            return context.getString(R.string.no_account);
        }
    }

    /* (non-Javadoc)
     * @see ru.orangesoftware.financisto.graph.ReportGraphic2D#setFilterIds()
     */
    @Override
    public void setFilterIds() {
        filterIds = new ArrayList<Long>();
        currentFilterOrder = 0;
        List<Account> accounts = em.getAllAccountsList();
        if (accounts.size() > 0) {
            Account a;
            for (int i = 0; i < accounts.size(); i++) {
                a = accounts.get(i);
                filterIds.add(a.id);
            }
        }
    }

    @Override
    protected void setColumnFilter() {
        columnFilter = TransactionColumns.from_account_id.name();
    }

    @Override
    public String getNoFilterMessage(Context context) {
        return context.getString(R.string.report_no_account);
    }

}
