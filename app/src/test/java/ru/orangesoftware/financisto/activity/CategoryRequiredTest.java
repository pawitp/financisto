package ru.orangesoftware.financisto.activity;

import android.app.Activity;
import android.content.Intent;
import android.view.View;

import androidx.preference.PreferenceManager;

import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.Shadows;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowToast;

import java.util.ArrayList;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.db.AbstractDbTest;
import ru.orangesoftware.financisto.db.DatabaseHelper;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Category;
import ru.orangesoftware.financisto.model.Transaction;
import ru.orangesoftware.financisto.test.AccountBuilder;
import ru.orangesoftware.financisto.test.CategoryBuilder;
import ru.orangesoftware.financisto.test.TransactionBuilder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CategoryRequiredTest extends AbstractDbTest {

    private Account account;
    private Category category;

    @Before
    public void createEntities() {
        account = AccountBuilder.createDefault(db);
        category = CategoryBuilder.createDefaultHierarchy(db).get("A1");
    }

    @Test
    public void a_transaction_is_saved_only_with_a_category() {
        TransactionActivity form = open(new Intent().putExtra(AbstractTransactionActivity.ACCOUNT_ID_EXTRA, account.id));
        form.rateView.setFromAmount(-100);
        save(form);
        assertRefused(form);

        form.categorySelector.selectCategory(category.id);
        save(form);
        assertTrue(form.isFinishing());
    }

    @Test
    public void a_balance_update_is_saved_only_with_a_category() {
        TransactionActivity form = open(new Intent().putExtra(AbstractTransactionActivity.ACCOUNT_ID_EXTRA, account.id)
                .putExtra(TransactionActivity.CURRENT_BALANCE_EXTRA, 1000L));
        save(form);
        assertRefused(form);

        form.categorySelector.selectCategory(category.id);
        save(form);
        assertTrue(form.isFinishing());
    }

    @Test
    public void an_old_transaction_without_a_category_needs_one_to_be_saved() {
        Transaction old = TransactionBuilder.withDb(db).account(account).amount(-100).create();
        TransactionActivity form = open(new Intent().putExtra(AbstractTransactionActivity.TRAN_ID_EXTRA, old.id));
        form.rateView.setFromAmount(-200);
        save(form);
        assertRefused(form);
        assertEquals(-100, db.getTransaction(old.id).fromAmount);
    }

    @Test
    public void a_remembered_category_that_was_deleted_is_not_a_choice() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().putBoolean("remember_last_category", true).commit();
        TransactionBuilder.withDb(db).account(account).amount(-100).category(category).create();
        assertEquals(category.id, db.getAccount(account.id).lastCategoryId);
        db.deleteCategory(category.id);

        TransactionActivity form = open(new Intent().putExtra(AbstractTransactionActivity.ACCOUNT_ID_EXTRA, account.id));
        assertEquals(Category.NO_CATEGORY_ID, form.categorySelector.getSelectedCategoryId());
        save(form);
        assertRefused(form);
    }

    @Test
    public void with_no_categories_the_forms_offer_to_make_one() {
        deleteAllCategories();
        TransactionActivity form = open(new Intent().putExtra(AbstractTransactionActivity.ACCOUNT_ID_EXTRA, account.id));
        makeFirstCategory(form);
        assertEquals(category.id, form.categorySelector.getSelectedCategoryId());
        assertEquals(View.VISIBLE, form.findViewById(R.id.category).getVisibility());

        deleteAllCategories();
        Transaction part = new Transaction();
        part.fromAccountId = account.id;
        Intent intent = new Intent();
        part.toIntentAsSplit(intent);
        SplitTransactionActivity splitForm = Robolectric.buildActivity(SplitTransactionActivity.class, intent).setup().get();
        makeFirstCategory(splitForm);
        assertEquals(View.VISIBLE, splitForm.findViewById(R.id.category).getVisibility());
        save(splitForm);
        assertTrue(splitForm.isFinishing());
    }

    @Test
    public void a_first_category_made_in_a_split_part_can_be_chosen_in_the_transaction() {
        deleteAllCategories();
        TransactionActivity form = open(new Intent().putExtra(AbstractTransactionActivity.ACCOUNT_ID_EXTRA, account.id));
        form.findViewById(R.id.category_split).performClick();
        form.findViewById(R.id.add_split).performClick();
        Intent request = Shadows.shadowOf(form).getNextStartedActivity();
        CategoryBuilder.createDefaultHierarchy(db);
        Shadows.shadowOf(form).receiveResult(request, Activity.RESULT_CANCELED, null);
        ShadowLooper.idleMainLooper();
        assertEquals(View.GONE, form.findViewById(R.id.category).getVisibility());

        form.findViewById(R.id.category_split).performClick();
        assertEquals(View.VISIBLE, form.findViewById(R.id.category).getVisibility());
    }

    private void deleteAllCategories() {
        for (Category c : db.getCategoriesList(false)) {
            if (c.id > 0) db.deleteCategory(c.id);
        }
    }

    private void makeFirstCategory(Activity form) {
        assertEquals(View.GONE, form.findViewById(R.id.category).getVisibility());
        ArrayList<View> found = new ArrayList<>();
        form.getWindow().getDecorView().findViewsWithText(found, form.getString(R.string.new_category), View.FIND_VIEWS_WITH_TEXT);
        assertEquals(1, found.size());
        found.get(0).performClick();
        Intent request = Shadows.shadowOf(form).getNextStartedActivity();
        assertEquals(CategoryActivity.class.getName(), request.getComponent().getClassName());
        category = CategoryBuilder.createDefaultHierarchy(db).get("A");
        Shadows.shadowOf(form).receiveResult(request, Activity.RESULT_OK,
                new Intent().putExtra(DatabaseHelper.CategoryColumns._id.name(), category.id));
        ShadowLooper.idleMainLooper();
        assertEquals(View.GONE, found.get(0).getVisibility());
    }

    @Test
    public void an_old_split_is_saved_only_when_every_part_has_a_category() {
        Transaction split = TransactionBuilder.withDb(db).account(account).amount(-100)
                .withSplit(category, -60)
                .withSplit(CategoryBuilder.noCategory(db), -40)
                .create();
        TransactionActivity form = open(new Intent().putExtra(AbstractTransactionActivity.TRAN_ID_EXTRA, split.id));
        save(form);
        assertRefused(form);

        for (Transaction part : form.viewToSplitMap.values()) part.categoryId = category.id;
        save(form);
        assertTrue(form.isFinishing());
    }

    @Test
    public void a_split_with_a_transfer_part_is_saved() {
        Transaction split = TransactionBuilder.withDb(db).account(account).amount(-100)
                .withSplit(category, -60)
                .withTransferSplit(AccountBuilder.createDefault(db), -40, 40)
                .create();
        TransactionActivity form = open(new Intent().putExtra(AbstractTransactionActivity.TRAN_ID_EXTRA, split.id));
        save(form);
        assertTrue(form.isFinishing());
    }

    @Test
    public void a_split_part_is_saved_only_with_a_category() {
        Transaction part = new Transaction();
        part.fromAccountId = account.id;
        part.fromAmount = -100;
        Intent intent = new Intent();
        part.toIntentAsSplit(intent);
        SplitTransactionActivity form = Robolectric.buildActivity(SplitTransactionActivity.class, intent).setup().get();
        save(form);
        assertRefused(form);

        form.onSelectedId(R.id.category, category.id);
        save(form);
        assertTrue(form.isFinishing());
    }

    private static TransactionActivity open(Intent intent) {
        TransactionActivity form = Robolectric.buildActivity(TransactionActivity.class, intent).setup().get();
        ShadowLooper.idleMainLooper();
        return form;
    }

    private static void save(Activity form) {
        form.findViewById(R.id.bSave).performClick();
        ShadowLooper.idleMainLooper();
    }

    private static void assertRefused(Activity form) {
        assertFalse(form.isFinishing());
        assertEquals(form.getString(R.string.select_category), ShadowToast.getTextOfLatestToast());
    }
}
