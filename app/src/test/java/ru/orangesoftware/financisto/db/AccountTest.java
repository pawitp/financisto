package ru.orangesoftware.financisto.db;

import android.database.Cursor;

import org.junit.Assert;
import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.test.AccountBuilder;
import ru.orangesoftware.financisto.test.CurrencyBuilder;
import ru.orangesoftware.orb.EntityManager;

import static org.junit.Assert.*;

public class AccountTest extends AbstractDbTest {

    @Test
    public void duplication_and_sort_order_ignoring() {
        Account a1 = AccountBuilder.createDefault(db);
        long dup1Id = db.duplicate(Account.class, a1.id);
        Account dup1 = db.getAccount(dup1Id);

        assertEquals(a1.title, dup1.title);
        assertEquals(a1.id + 1, dup1.id);
        Assert.assertFalse(db.updateEntitySortOrder(a1, 10));
    }

    @Test
    public void closed_accounts_with_nothing_left_are_left_out() {
        Currency c = CurrencyBuilder.createDefault(db);
        AccountBuilder.withDb(db).title("Open, empty").currency(c).total(0).create();
        AccountBuilder.withDb(db).title("Closed, owing").currency(c).total(-500).inactive().create();
        AccountBuilder.withDb(db).title("Closed, empty").currency(c).total(0).inactive().create();

        Set<String> titles = titles(db.getAllAccountsExceptClosedEmpty());
        assertTrue(titles.contains("Open, empty"));
        assertTrue(titles.contains("Closed, owing"));
        assertFalse(titles.contains("Closed, empty"));
        assertTrue(titles(db.getAllAccounts()).contains("Closed, empty"));
    }

    private static Set<String> titles(Cursor c) {
        Set<String> titles = new HashSet<>();
        try (c) {
            while (c.moveToNext()) {
                titles.add(EntityManager.loadFromCursor(c, Account.class).title);
            }
        }
        return titles;
    }

}
