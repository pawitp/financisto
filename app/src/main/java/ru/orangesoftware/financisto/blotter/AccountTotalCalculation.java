/*
 * Copyright (c) 2012 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 */
package ru.orangesoftware.financisto.blotter;

import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.db.TransactionsTotalCalculator;
import ru.orangesoftware.financisto.filter.WhereFilter;
import ru.orangesoftware.financisto.model.Total;

import static ru.orangesoftware.financisto.db.DatabaseAdapter.enhanceFilterForAccountBlotter;
import static ru.orangesoftware.financisto.db.DatabaseHelper.V_BLOTTER_FLAT_SPLITS;
import static ru.orangesoftware.financisto.db.DatabaseHelper.V_BLOTTER_FOR_ACCOUNT_WITH_SPLITS;

/** The totals of an account's blotter. */
public class AccountTotalCalculation extends TotalCalculation {

    private final String view;
    private final WhereFilter filter;

    public AccountTotalCalculation(WhereFilter filter) {
        this(V_BLOTTER_FOR_ACCOUNT_WITH_SPLITS, enhanceFilterForAccountBlotter(filter));
    }

    private AccountTotalCalculation(String view, WhereFilter filter) {
        this.view = view;
        this.filter = filter;
    }

    /**
     * The totals of the general blotter filtered by an account. It lists other rows than the account's
     * own blotter: split parts instead of their parent, and no transfers into the account.
     */
    public static AccountTotalCalculation ofFilteredBlotter(WhereFilter filter) {
        return new AccountTotalCalculation(V_BLOTTER_FLAT_SPLITS, filter);
    }

    @Override
    public Total getTotalInHomeCurrency(DatabaseAdapter db) {
        return new TransactionsTotalCalculator(db, view, filter).getAccountTotal();
    }

    @Override
    public Total[] getTotals(DatabaseAdapter db) {
        return new TransactionsTotalCalculator(db, view, filter).getTransactionsBalance();
    }

}
