package ru.orangesoftware.financisto.blotter;

import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.model.Total;

/** The totals of all accounts. */
public class AccountsTotalCalculation extends TotalCalculation {

    @Override
    public Total getTotalInHomeCurrency(DatabaseAdapter db) {
        return db.getAccountsTotalInHomeCurrency();
    }

    @Override
    public Total[] getTotals(DatabaseAdapter db) {
        return db.getAccountsTotal();
    }

}
