package ru.orangesoftware.financisto.db;

import android.database.Cursor;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import ru.orangesoftware.financisto.blotter.BlotterFilter;
import ru.orangesoftware.financisto.db.DatabaseHelper.BlotterColumns;
import ru.orangesoftware.financisto.filter.WhereFilter;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Category;
import ru.orangesoftware.financisto.model.Payee;
import ru.orangesoftware.financisto.model.Transaction;
import ru.orangesoftware.financisto.test.AccountBuilder;
import ru.orangesoftware.financisto.test.CategoryBuilder;
import ru.orangesoftware.financisto.test.DateTime;
import ru.orangesoftware.financisto.test.TransactionBuilder;

import static org.junit.Assert.*;

public class BlotterTest extends AbstractDbTest {

    Account a1;

    DateTime dt = DateTime.fromTimestamp(System.currentTimeMillis());

    @Override
    public void setUp() throws Exception {
        super.setUp();
        a1 = AccountBuilder.createDefault(db);
    }

    @Test
    public void should_sort_transactions_in_the_blotter_with_the_same_datetime_according_to_filter() {
        //given
        Transaction t1 = TransactionBuilder.withDb(db).account(a1).amount(1000).dateTime(dt).create();
        Transaction t2 = TransactionBuilder.withDb(db).account(a1).amount(2000).dateTime(dt).create();
        Transaction t3 = TransactionBuilder.withDb(db).account(a1).amount(3000).dateTime(dt).create();
        //when sorted oldest-to-newest
        assertBlotter(getBlotter(WhereFilter.empty().asc(BlotterFilter.DATETIME)), t1, t2, t3);
        //when sorted newest-to-oldest
        assertBlotter(getBlotter(WhereFilter.empty().desc(BlotterFilter.DATETIME)), t3, t2, t1);
        //when sorted newest-to-oldest by default
        assertBlotter(getBlotter(WhereFilter.empty()), t3, t2, t1);
    }

    @Test
    public void should_filter_blotter_by_payee() {
        //given
        Transaction t1 = TransactionBuilder.withDb(db).account(a1).amount(1000).payee("P1").dateTime(dt).create();
        Transaction t2 = TransactionBuilder.withDb(db).account(a1).amount(2000).dateTime(dt).create();
        Payee p = db.findEntityByTitle(Payee.class, "P1");
        //then
        assertBlotter(getBlotter(WhereFilter.empty().eq(BlotterFilter.PAYEE_ID, String.valueOf(p.id))), t1);
        assertBlotter(getBlotter(WhereFilter.empty().isNull(BlotterFilter.PAYEE_ID)), t2);
    }

    @Test
    public void should_show_the_balance_after_each_split_part_in_the_filtered_blotter() {
        //given
        Account a2 = AccountBuilder.createDefault(db);
        Map<String, Category> categories = CategoryBuilder.createDefaultHierarchy(db);
        DateTime day = DateTime.date(2026, 12, 12);
        Transaction before = TransactionBuilder.withDb(db).account(a1).amount(-10000).dateTime(day.at(10, 0, 0, 0)).create();
        Transaction split = TransactionBuilder.withDb(db).account(a1).amount(-6570).dateTime(day.at(14, 6, 0, 0))
                .withTransferSplit(a2, -2000, 2000)
                .withSplit(categories.get("A"), -4570).create();
        Transaction after = TransactionBuilder.withDb(db).account(a1).amount(-1100).dateTime(day.at(15, 33, 0, 0)).create();
        long transferPart = 0, expensePart = 0;
        for (Transaction part : db.getSplitsForTransaction(split.id)) {
            if (part.toAccountId == a2.id) {
                transferPart = part.id;
            } else {
                expensePart = part.id;
            }
        }
        //when a filter lists the parts instead of the split
        Map<Long, long[]> balances = getBalances(WhereFilter.empty().eq(BlotterFilter.FROM_ACCOUNT_ID, String.valueOf(a1.id)));
        //then each part shows the balance after itself, and the transfer keeps its target account's balance
        assertEquals(4, balances.size());
        assertEquals(-10000, balances.get(before.id)[0]);
        assertEquals(-12000, balances.get(transferPart)[0]);
        assertEquals(2000, balances.get(transferPart)[1]);
        assertEquals(-16570, balances.get(expensePart)[0]);
        assertEquals(-17670, balances.get(after.id)[0]);
    }

    private Map<Long, long[]> getBalances(WhereFilter filter) {
        Map<Long, long[]> balances = new java.util.LinkedHashMap<>();
        try (Cursor c = db.getBlotter(filter)) {
            while (c.moveToNext()) {
                balances.put(c.getLong(BlotterColumns._id.ordinal()), new long[]{
                        c.getLong(BlotterColumns.from_account_balance.ordinal()),
                        c.getLong(BlotterColumns.to_account_balance.ordinal())});
            }
        }
        return balances;
    }

    private void assertBlotter(List<Transaction> blotter, Transaction... transactions) {
        assertEquals(transactions.length, blotter.size());
        for (int i = 0; i < transactions.length; i++) {
            assertEquals("Pos " + i, transactions[i].id, blotter.get(i).id);
        }
    }

    private List<Transaction> getBlotter(WhereFilter filter) {
        Cursor c = db.getBlotter(filter);
        try {
            List<Transaction> list = new ArrayList<Transaction>();
            while (c.moveToNext()) {
                list.add(Transaction.fromBlotterCursor(c));
            }
            return list;
        } finally {
            c.close();
        }
    }

}
