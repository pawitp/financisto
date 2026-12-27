package ru.orangesoftware.financisto.activity;

import android.content.Intent;

import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.db.AbstractDbTest;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Category;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.model.Project;
import ru.orangesoftware.financisto.model.Transaction;
import ru.orangesoftware.financisto.model.TransactionStatus;
import ru.orangesoftware.financisto.test.AccountBuilder;
import ru.orangesoftware.financisto.test.CategoryBuilder;
import ru.orangesoftware.financisto.test.CurrencyBuilder;
import ru.orangesoftware.financisto.test.TransactionBuilder;

import static org.junit.Assert.*;

/** Rotating a split screen, switching dark mode or losing the process rebuilds the editor. */
public class EditorRecreateTest extends AbstractDbTest {

    private static final long DATE = 1765000000000L;

    @Test
    public void newExpenseKeepsEveryField() {
        Account account = AccountBuilder.createDefault(db);
        Category category = CategoryBuilder.createDefaultHierarchy(db).get("A");
        Project project = db.findOrInsertEntityByTitle(Project.class, "Project A");
        ActivityController<TransactionActivity> c = Robolectric.buildActivity(TransactionActivity.class).setup();
        TransactionActivity form = c.get();
        form.selectAccount(account.id);
        form.categorySelector.selectCategory(category.id);
        form.projectSelector.selectEntity(project.id);
        form.findViewById(R.id.status).performClick();
        form.setDateTime(DATE);
        form.noteText.setText("Lunch");
        form.rateView.setFromAmount(-1250);
        form = recreate(c);
        assertTrue(form.onOKClicked());
        Transaction t = form.transaction;
        assertEquals(account.id, t.fromAccountId);
        assertEquals(category.id, t.categoryId);
        assertEquals(project.id, t.projectId);
        assertEquals(TransactionStatus.RC, t.status);
        assertEquals(DATE, t.dateTime);
        assertEquals("Lunch", t.note);
        assertEquals(-1250, t.fromAmount);
    }

    @Test
    public void incomeWithoutCategoryStaysIncome() {
        Account account = AccountBuilder.createDefault(db);
        ActivityController<TransactionActivity> c = Robolectric.buildActivity(TransactionActivity.class).setup();
        TransactionActivity form = c.get();
        form.selectAccount(account.id);
        form.rateView.setFromAmount(500);
        form = recreate(c);
        assertEquals(500, form.rateView.getFromAmount());
    }

    @Test
    public void editedExistingTransactionKeepsTheEdits() {
        Account account = AccountBuilder.createDefault(db);
        Category category = CategoryBuilder.createDefaultHierarchy(db).get("A");
        Transaction original = TransactionBuilder.withDb(db).account(account).amount(-1000).create();
        Intent intent = new Intent(context, TransactionActivity.class)
                .putExtra(AbstractTransactionActivity.TRAN_ID_EXTRA, original.id);
        ActivityController<TransactionActivity> c = Robolectric.buildActivity(TransactionActivity.class, intent).setup();
        TransactionActivity form = c.get();
        form.categorySelector.selectCategory(category.id);
        form.rateView.setFromAmount(-4200);
        form = recreate(c);
        assertTrue(form.onOKClicked());
        assertEquals(original.id, form.transaction.id);
        assertEquals(category.id, form.transaction.categoryId);
        assertEquals(-4200, form.transaction.fromAmount);
    }

    @Test
    public void foreignPurchaseKeepsCurrencyAndBothAmounts() {
        Account account = AccountBuilder.createDefault(db);
        Currency eur = CurrencyBuilder.withDb(db).name("EUR").symbol("€").title("Euro").create();
        ActivityController<TransactionActivity> c = Robolectric.buildActivity(TransactionActivity.class).setup();
        TransactionActivity form = c.get();
        form.onSelectedId(R.id.account, account.id);
        form.onSelectedId(R.id.currency, eur.id);
        form.categorySelector.selectCategory(CategoryBuilder.createDefaultHierarchy(db).get("A").id);
        form.rateView.setFromAmount(-1500);
        form.rateView.setToAmount(-2100);
        form = recreate(c);
        assertTrue(form.onOKClicked());
        assertEquals(eur.id, form.transaction.originalCurrencyId);
        assertEquals(-1500, form.transaction.originalFromAmount);
        assertEquals(-2100, form.transaction.fromAmount);
    }

    @Test
    public void splitWithInlineEditKeepsTotalAndParts() {
        Account account = AccountBuilder.createDefault(db);
        Category category = CategoryBuilder.createDefaultHierarchy(db).get("A");
        Transaction original = TransactionBuilder.withDb(db).account(account).amount(-1250)
                .withSplit(category, -500).withSplit(category, -750).create();
        Intent intent = new Intent(context, TransactionActivity.class)
                .putExtra(AbstractTransactionActivity.TRAN_ID_EXTRA, original.id);
        ActivityController<TransactionActivity> c = Robolectric.buildActivity(TransactionActivity.class, intent).setup();
        TransactionActivity form = c.get();
        form.rateView.setFromAmount(-1350);
        // Edit the first row's amount in place, as the inline row does.
        android.view.View row = form.viewToSplitMap.keySet().iterator().next();
        android.widget.LinearLayout container = row.findViewById(R.id.split_amount);
        ((ru.orangesoftware.financisto.widget.AmountInput) container.getChildAt(0)).setAmount(-600);
        assertEquals(-600, form.viewToSplitMap.get(row).fromAmount);
        form = recreate(c);
        assertTrue(form.onOKClicked());
        assertEquals(-1350, form.transaction.fromAmount);
        assertEquals(2, form.transaction.splits.size());
        assertEquals(-1350, form.transaction.splits.stream().mapToLong(s -> s.fromAmount).sum());
    }

    @Test
    public void transferKeepsAccountsAndAmountsInDifferentCurrencies() {
        Account from = AccountBuilder.createDefault(db);
        Currency eur = CurrencyBuilder.withDb(db).name("EUR").symbol("€").title("Euro").create();
        Account to = AccountBuilder.withDb(db).currency(eur).title("Euro account").create();
        ActivityController<TransferActivity> c = Robolectric.buildActivity(TransferActivity.class).setup();
        TransferActivity form = c.get();
        form.onSelectedId(R.id.account_from, from.id);
        form.onSelectedId(R.id.account_to, to.id);
        form.rateView.setFromAmount(-1800);
        form.rateView.setToAmount(1200);
        form.setDateTime(DATE);
        form = recreate(c);
        assertTrue(form.onOKClicked());
        assertEquals(from.id, form.transaction.fromAccountId);
        assertEquals(to.id, form.transaction.toAccountId);
        assertEquals(-1800, form.transaction.fromAmount);
        assertEquals(1200, form.transaction.toAmount);
        assertEquals(DATE, form.transaction.dateTime);
    }

    @Test
    public void splitItemKeepsCategoryAmountProjectAndNote() {
        Account account = AccountBuilder.createDefault(db);
        Category category = CategoryBuilder.createDefaultHierarchy(db).get("A");
        Project project = db.findOrInsertEntityByTitle(Project.class, "Project A");
        Transaction split = new Transaction();
        split.fromAccountId = account.id;
        split.fromAmount = split.unsplitAmount = -100;
        Intent intent = new Intent(context, SplitTransactionActivity.class);
        split.toIntentAsSplit(intent);
        ActivityController<SplitTransactionActivity> c = Robolectric.buildActivity(SplitTransactionActivity.class, intent).setup();
        SplitTransactionActivity form = c.get();
        form.onSelectedId(R.id.category, category.id);
        form.projectSelector.selectEntity(project.id);
        form.rateView.setFromAmount(-70);
        form.noteText.setText("Part");
        form = recreate(c);
        assertTrue(form.updateFromUI());
        assertEquals(category.id, form.split.categoryId);
        assertEquals(project.id, form.split.projectId);
        assertEquals(-70, form.split.fromAmount);
        assertEquals("Part", form.split.note);
    }

    @Test
    public void splitTransferKeepsDestinationAndAmounts() {
        Account account = AccountBuilder.createDefault(db);
        Currency eur = CurrencyBuilder.withDb(db).name("EUR").symbol("€").title("Euro").create();
        Account destination = AccountBuilder.withDb(db).currency(eur).title("Euro account").create();
        Transaction split = new Transaction();
        split.fromAccountId = account.id;
        split.fromAmount = split.unsplitAmount = -100;
        Intent intent = new Intent(context, SplitTransferActivity.class);
        split.toIntentAsSplit(intent);
        ActivityController<SplitTransferActivity> c = Robolectric.buildActivity(SplitTransferActivity.class, intent).setup();
        SplitTransferActivity form = c.get();
        tile(form, destination.title).performClick();
        form.rateView.setFromAmount(-100);
        form.rateView.setToAmount(80);
        form = recreate(c);
        assertTrue(form.updateFromUI());
        assertEquals(destination.id, form.split.toAccountId);
        assertEquals(-100, form.split.fromAmount);
        assertEquals(80, form.split.toAmount);
    }

    @Test
    public void updateBalanceToZeroIsKept() {
        Account account = AccountBuilder.createDefault(db);
        Intent intent = new Intent(context, TransactionActivity.class)
                .putExtra(AbstractTransactionActivity.ACCOUNT_ID_EXTRA, account.id)
                .putExtra(TransactionActivity.CURRENT_BALANCE_EXTRA, 125000L);
        ActivityController<TransactionActivity> c = Robolectric.buildActivity(TransactionActivity.class, intent).setup();
        TransactionActivity form = c.get();
        form.categorySelector.selectCategory(CategoryBuilder.createDefaultHierarchy(db).get("A").id);
        form.rateView.setFromAmount(0);
        form = recreate(c);
        assertEquals(0, form.rateView.getFromAmount());
        assertTrue(form.onOKClicked());
        assertEquals(-125000, form.transaction.fromAmount);
    }

    @Test
    public void directionWithoutAmountIsKeptBothWays() {
        AccountBuilder.createDefault(db);
        ActivityController<TransactionActivity> c = Robolectric.buildActivity(TransactionActivity.class).setup();
        TransactionActivity form = c.get();
        form.rateView.setIncome();
        form = recreate(c);
        assertFalse(form.rateView.isExpense());
        form.rateView.setExpense();
        form = recreate(c);
        assertTrue(form.rateView.isExpense());
    }

    @Test
    public void singleAmountScreensStillRestoreTypedAmounts() {
        ActivityController<BudgetActivity> c = Robolectric.buildActivity(BudgetActivity.class).setup();
        ((android.widget.EditText) c.get().findViewById(R.id.primary)).setText("42");
        BudgetActivity form = recreate(c);
        assertEquals("42", ((android.widget.EditText) form.findViewById(R.id.primary)).getText().toString());
    }

    @Test
    public void splitItemKeepsIncomeWithoutAmount() {
        Account account = AccountBuilder.createDefault(db);
        Transaction split = new Transaction();
        split.fromAccountId = account.id;
        Intent intent = new Intent(context, SplitTransactionActivity.class);
        split.toIntentAsSplit(intent);
        ActivityController<SplitTransactionActivity> c = Robolectric.buildActivity(SplitTransactionActivity.class, intent).setup();
        c.get().rateView.setIncome();
        SplitTransactionActivity form = recreate(c);
        assertFalse(form.rateView.isExpense());
    }

    private static <T extends android.app.Activity> T recreate(ActivityController<T> c) {
        c.recreate();
        return c.get();
    }

    private static android.view.View tile(android.app.Activity form, String title) {
        java.util.ArrayList<android.view.View> views = new java.util.ArrayList<>();
        form.getWindow().getDecorView().findViewsWithText(views, title, android.view.View.FIND_VIEWS_WITH_TEXT);
        return views.get(0);
    }
}
