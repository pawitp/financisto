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

/** The totals of an account's blotter. */
public class AccountTotalCalculation extends TotalCalculation {

    private final WhereFilter filter;

    public AccountTotalCalculation(WhereFilter filter) {
        this.filter = enhanceFilterForAccountBlotter(filter);
    }

    @Override
    public Total getTotalInHomeCurrency(DatabaseAdapter db) {
        return new TransactionsTotalCalculator(db, filter).getAccountTotal();
    }

    @Override
    public Total[] getTotals(DatabaseAdapter db) {
        return new TransactionsTotalCalculator(db, filter).getTransactionsBalance();
    }

}
