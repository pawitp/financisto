package ru.orangesoftware.financisto.db;

import android.content.Intent;

import org.junit.Test;
import org.robolectric.Robolectric;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.activity.AccountActivity;

import ru.orangesoftware.financisto.icons.EntityIcon;
import ru.orangesoftware.financisto.icons.IconColor;
import ru.orangesoftware.financisto.icons.Symbol;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Category;
import ru.orangesoftware.financisto.test.AccountBuilder;

import static org.junit.Assert.*;

public class EntityIconTest extends AbstractDbTest {
    @Test
    public void accountChoiceSurvivesRenameAndCanBeReset() {
        Account a = AccountBuilder.createDefault(db);
        EntityIcon original = EntityIcon.account(a);
        a.iconStyle = "pie_chart:lilac";
        a.title = "Renamed account";
        db.saveAccount(a);
        Account read = db.getAccount(a.id);
        assertEquals(new EntityIcon(Symbol.PIE_CHART, IconColor.LILAC), EntityIcon.account(read));
        read.iconStyle = null;
        db.saveAccount(read);
        assertEquals(original, EntityIcon.account(db.getAccount(a.id)));
    }

    @Test
    public void categoryDefaultFollowsAncestryAcrossOverridesAndMoves() {
        Category parent = category("Parent A", null, null);
        Category child = category("Child", parent, null);
        Category leaf = category("Leaf", child, null);
        Category other = category("Parent B", null, "pie_chart:gold");
        assertStyle(leaf.id, "label:slate");
        child = db.getCategoryWithParent(child.id);
        child.iconStyle = "wallet:teal";
        db.insertOrUpdate(child);
        assertStyle(leaf.id, "wallet:teal");
        child.iconStyle = null;
        child.parent = other;
        db.insertOrUpdate(child);
        assertStyle(leaf.id, "pie_chart:gold");
        assertNull(EntityIcon.categories(db).get(0));
        assertNull(EntityIcon.categories(db).get(-1));
    }

    @Test
    public void editingAccountKeepsCreationDateAndDoesNotInventProvider() {
        Account account = AccountBuilder.createDefault(db);
        account.type = "ELECTRONIC";
        account.title = "Account A";
        account.creationDate = 123456789L;
        account.iconStyle = "transit_ticket:violet";
        db.saveAccount(account);
        Intent edit = new Intent(context, AccountActivity.class)
                .putExtra(AccountActivity.ACCOUNT_ID_EXTRA, account.id);
        AccountActivity editor = Robolectric.buildActivity(AccountActivity.class, edit).setup().get();
        editor.findViewById(R.id.bOK).performClick();
        assertTrue(editor.isFinishing());
        Account saved = db.getAccount(account.id);
        assertEquals(account.creationDate, saved.creationDate);
        assertNull(saved.cardIssuer);
        assertEquals(account.iconStyle, saved.iconStyle);
    }

    @Test
    public void accountDefaultFollowsTypeUnlessOverridden() {
        Account account = AccountBuilder.createDefault(db);
        account.type = "CASH";
        account.title = "Account A";
        db.saveAccount(account);
        assertEquals("wallet:gold", EntityIcon.account(account).key());
        assertEquals(EntityIcon.account(account), EntityIcon.account(db.getAccount(account.id)));
        account.type = "ELECTRONIC";
        account.iconStyle = "wallet:rose";
        db.saveAccount(account);
        assertEquals("wallet:rose", EntityIcon.account(db.getAccount(account.id)).key());
        account.iconStyle = null;
        account.title = "Account B";
        assertEquals("contactless:teal", EntityIcon.account(account).key());
    }

    private Category category(String name, Category parent, String key) {
        Category category = new Category();
        category.title = name;
        category.parent = parent;
        category.iconStyle = key;
        db.insertOrUpdate(category);
        return category;
    }

    private void assertStyle(long id, String key) {
        assertEquals(key, EntityIcon.categories(db).get(id).key());
        assertEquals(key, EntityIcon.category(db.getCategoriesTree(false).asMap().get(id)).key());
    }

    @Test
    public void stableKeysRoundTripAndUnknownValuesUseDefault() {
        EntityIcon fallback = EntityIcon.DEFAULT_CATEGORY;
        for (Symbol symbol : Symbol.values()) {
            for (IconColor color : IconColor.values()) {
                EntityIcon entry = new EntityIcon(symbol, color);
                assertEquals(entry, EntityIcon.resolve(entry.key(), null));
            }
        }
        assertSame(fallback, EntityIcon.resolve("future:mint", fallback));
        assertSame(fallback, EntityIcon.resolve("train:future", fallback));
        assertSame(fallback, EntityIcon.resolve("unknown", fallback));
    }
}
