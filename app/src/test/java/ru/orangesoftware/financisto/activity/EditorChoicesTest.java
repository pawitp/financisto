package ru.orangesoftware.financisto.activity;

import android.view.View;
import android.content.Intent;

import org.junit.Test;
import org.robolectric.Robolectric;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.db.AbstractDbTest;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Category;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.model.Project;
import ru.orangesoftware.financisto.model.TransactionStatus;
import ru.orangesoftware.financisto.test.AccountBuilder;
import ru.orangesoftware.financisto.test.CategoryBuilder;
import ru.orangesoftware.financisto.test.CurrencyBuilder;
import ru.orangesoftware.financisto.test.TransactionBuilder;
import ru.orangesoftware.financisto.model.Transaction;

import static org.junit.Assert.*;

public class EditorChoicesTest extends AbstractDbTest {
    @Test
    public void fullPickerShowsCategoryPathsInTwoColumnsAndReturnsSelection() {
        AccountBuilder.createDefault(db);
        Category deep = CategoryBuilder.createDefaultHierarchy(db).get("AA1");
        TransactionActivity form = Robolectric.buildActivity(TransactionActivity.class).setup().get();
        form.findViewById(R.id.category).performClick();
        android.app.Dialog picker = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        android.widget.LinearLayout items = picker.findViewById(R.id.picker_items);
        assertEquals(3, items.getChildCount());
        for (int i = 0; i < items.getChildCount(); i++) {
            assertEquals(2, ((android.view.ViewGroup) items.getChildAt(i)).getChildCount());
        }
        java.util.ArrayList<View> none = new java.util.ArrayList<>();
        items.findViewsWithText(none, form.getString(R.string.no_category), View.FIND_VIEWS_WITH_TEXT);
        assertTrue(none.isEmpty());
        tile(items, "A › A1\nAA1").performClick();
        assertFalse(picker.isShowing());
        assertEquals(deep.id, form.categorySelector.getSelectedCategoryId());
    }

    @Test
    public void splitCategoryShortcutSelectsInOneTap() {
        Account account = AccountBuilder.createDefault(db);
        Category category = CategoryBuilder.createDefaultHierarchy(db).get("A");
        Transaction split = new Transaction();
        split.fromAccountId = account.id;
        split.fromAmount = split.unsplitAmount = -100;
        Intent intent = new Intent(context, SplitTransactionActivity.class);
        split.toIntentAsSplit(intent);
        SplitTransactionActivity form = Robolectric.buildActivity(SplitTransactionActivity.class, intent).setup().get();
        android.view.ViewGroup actions = (android.view.ViewGroup) form.findViewById(R.id.category).getParent();
        android.view.ViewGroup choices = (android.view.ViewGroup) actions.getParent();
        ((android.view.ViewGroup) ((android.view.ViewGroup) choices.getChildAt(1)).getChildAt(0)).getChildAt(0).performClick();
        assertEquals(category.id, form.split.categoryId);
    }

    @Test
    public void splitItemProjectSelectsAndClearsInOneTap() {
        Account account = AccountBuilder.createDefault(db);
        Project project = db.findOrInsertEntityByTitle(Project.class, "Project A");
        Transaction split = new Transaction();
        split.fromAccountId = account.id;
        split.fromAmount = split.unsplitAmount = -100;
        split.categoryId = CategoryBuilder.createDefaultHierarchy(db).get("A").id;
        Intent intent = new Intent(context, SplitTransactionActivity.class);
        split.toIntentAsSplit(intent);
        SplitTransactionActivity form = Robolectric.buildActivity(SplitTransactionActivity.class, intent).setup().get();
        View projects = (View) form.findViewById(R.id.project).getParent().getParent();
        tile(projects, project.title).performClick();
        assertTrue(form.updateFromUI());
        assertEquals(project.id, form.split.projectId);
        tile(projects, project.title).performClick();
        assertTrue(form.updateFromUI());
        assertEquals(0, form.split.projectId);
    }

    @Test
    public void splitItemKeepsAnArchivedProject() {
        Account account = AccountBuilder.createDefault(db);
        Project project = db.findOrInsertEntityByTitle(Project.class, "Old project");
        project.isActive = false;
        db.saveOrUpdate(project);
        Transaction split = new Transaction();
        split.fromAccountId = account.id;
        split.projectId = project.id;
        split.fromAmount = split.unsplitAmount = -100;
        split.categoryId = CategoryBuilder.createDefaultHierarchy(db).get("A").id;
        Intent intent = new Intent(context, SplitTransactionActivity.class);
        split.toIntentAsSplit(intent);
        SplitTransactionActivity form = Robolectric.buildActivity(SplitTransactionActivity.class, intent).setup().get();
        View projects = (View) form.findViewById(R.id.project).getParent().getParent();
        assertTrue(tile(projects, project.title).isSelected());
        assertTrue(form.updateFromUI());
        assertEquals(project.id, form.split.projectId);
    }

    @Test
    public void splitTransferHasNoProject() {
        Account account = AccountBuilder.createDefault(db);
        Transaction split = new Transaction();
        split.fromAccountId = account.id;
        Intent intent = new Intent(context, SplitTransferActivity.class);
        split.toIntentAsSplit(intent);
        SplitTransferActivity form = Robolectric.buildActivity(SplitTransferActivity.class, intent).setup().get();
        assertNull(form.findViewById(R.id.project));
    }

    @Test
    public void splitDestinationExcludesSourceAndLinksAmounts() {
        Account account = AccountBuilder.createDefault(db);
        Account destination = AccountBuilder.withDb(db).currency(account.currency).title("Destination").create();
        Transaction split = new Transaction();
        split.fromAccountId = account.id;
        split.fromAmount = split.unsplitAmount = -100;
        Intent intent = new Intent(context, SplitTransferActivity.class);
        split.toIntentAsSplit(intent);
        SplitTransferActivity form = Robolectric.buildActivity(SplitTransferActivity.class, intent).setup().get();
        form.findViewById(R.id.account_to).performClick();
        android.app.Dialog picker = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        android.widget.LinearLayout items = picker.findViewById(R.id.picker_items);
        // One destination (the source is left out) and the spacer that keeps it to one column.
        android.view.ViewGroup row = (android.view.ViewGroup) items.getChildAt(0);
        assertEquals(1, items.getChildCount());
        assertEquals(2, row.getChildCount());
        assertFalse(row.getChildAt(1) instanceof android.widget.TextView);
        tile(items, destination.title).performClick();
        assertTrue(form.updateFromUI());
        assertEquals(destination.id, form.split.toAccountId);
        assertEquals(100, form.split.toAmount);
    }

    @Test
    public void switchingAccountsKeepsSameAsAccountInSync() {
        Account first = AccountBuilder.createDefault(db);
        Currency euro = CurrencyBuilder.withDb(db).name("EUR").symbol("€").title("Euro").create();
        Account second = AccountBuilder.withDb(db).currency(euro).title("Other").create();
        TransactionActivity form = Robolectric.buildActivity(TransactionActivity.class).setup().get();
        form.onSelectedId(R.id.account, first.id);
        form.rateView.setFromAmount(-100);
        form.onSelectedId(R.id.currency, -1);
        form.onSelectedId(R.id.account, second.id);
        assertFalse(form.rateView.isDifferentCurrencies());
        assertEquals(-100, form.rateView.getFromAmount());
    }

    @Test
    public void switchingDirectionKeepsManuallyEnteredCents() {
        Account account = AccountBuilder.createDefault(db);
        Currency euro = CurrencyBuilder.withDb(db).name("EUR").symbol("€").title("Euro").create();
        TransactionActivity form = Robolectric.buildActivity(TransactionActivity.class).setup().get();
        form.onSelectedId(R.id.account, account.id);
        form.onSelectedId(R.id.currency, euro.id);
        form.rateView.setFromAmount(-2000000);
        form.rateView.setToAmount(-2000101);
        form.findViewById(R.id.editor_direction).performClick();
        assertEquals(2000101, form.rateView.getToAmount());
    }

    @Test
    public void changingDestinationCurrencyRequiresFreshConversion() {
        Account first = AccountBuilder.createDefault(db);
        Currency euro = CurrencyBuilder.withDb(db).name("EUR").symbol("€").title("Euro").create();
        Currency yen = CurrencyBuilder.withDb(db).name("JPY").symbol("¥").title("Yen").create();
        Account second = AccountBuilder.withDb(db).currency(euro).title("Second").create();
        Account third = AccountBuilder.withDb(db).currency(yen).title("Third").create();
        TransferActivity form = Robolectric.buildActivity(TransferActivity.class).setup().get();
        form.onSelectedId(R.id.account_from, first.id);
        form.onSelectedId(R.id.account_to, second.id);
        form.rateView.setFromAmount(-2000);
        form.rateView.setToAmount(1500);
        form.onSelectedId(R.id.account_to, third.id);
        assertEquals(0, form.rateView.getToAmount());
        assertEquals(-2000, form.rateView.getFromAmount());
        assertFalse(form.onOKClicked());
        form.rateView.setToAmount(300000);
        assertTrue(form.onOKClicked());
    }

    @Test
    public void transferHidesButRetainsSavedCategoryAndProject() {
        Account first = AccountBuilder.createDefault(db);
        Account second = AccountBuilder.withDb(db).currency(first.currency).title("Second").create();
        Category category = CategoryBuilder.createDefaultHierarchy(db).get("A");
        Transaction t = TransactionBuilder.withDb(db).account(first).amount(-1000)
                .category(category).project("Old").create();
        t.toAccountId = second.id;
        t.toAmount = 1000;
        db.insertOrUpdate(t);
        Intent intent = new Intent(context, TransferActivity.class)
                .putExtra(AbstractTransactionActivity.TRAN_ID_EXTRA, t.id);
        TransferActivity form = Robolectric.buildActivity(TransferActivity.class, intent).setup().get();
        assertNull(form.findViewById(R.id.category));
        assertNull(form.findViewById(R.id.project));
        assertTrue(form.onOKClicked());
        assertEquals(t.projectId, form.transaction.projectId);
        assertEquals(category.id, form.transaction.categoryId);
    }

    @Test
    public void headerTogglesGroupedAmountWithoutChangingDigits() {
        Account account = AccountBuilder.createDefault(db);
        TransactionActivity form = Robolectric.buildActivity(TransactionActivity.class).setup().get();
        form.onSelectedId(R.id.account, account.id);
        assertNull(form.findViewById(R.id.category_add));
        assertNull(form.findViewById(R.id.project_add));
        form.rateView.setFromAmount(-123456789);
        android.widget.EditText primary = form.findViewById(R.id.primary);
        assertEquals("1234567", primary.getText().toString());
        assertEquals(2, primary.getText().getSpans(0, 7, android.text.style.ReplacementSpan.class).length);
        form.findViewById(R.id.editor_direction).performClick();
        assertEquals(123456789, form.rateView.getFromAmount());
        primary.getText().delete(0, 4);
        assertEquals(0, primary.getText().getSpans(0, 3, android.text.style.ReplacementSpan.class).length);
        assertEquals(56789, form.rateView.getFromAmount());
    }

    @Test
    public void reselectingAccountCurrencyDoesNotReverseExpense() {
        Account account = AccountBuilder.createDefault(db);
        TransactionActivity form = Robolectric.buildActivity(TransactionActivity.class).setup().get();
        form.onSelectedId(R.id.account, account.id);
        form.rateView.setFromAmount(-100);
        form.onSelectedId(R.id.currency, account.currency.id);
        form.onSelectedId(R.id.currency, account.currency.id);
        form.onSelectedId(R.id.currency, -1);
        assertEquals(-100, form.rateView.getFromAmount());
    }

    @Test
    public void editingRetainsArchivedProject() {
        Account account = AccountBuilder.createDefault(db);
        Transaction original = TransactionBuilder.withDb(db).account(account).amount(-1000)
                .category(CategoryBuilder.createDefaultHierarchy(db).get("A")).project("Old").create();
        db.db().execSQL("UPDATE project SET is_active=0 WHERE _id=?", new Object[]{original.projectId});
        Intent intent = new Intent(context, TransactionActivity.class)
                .putExtra(AbstractTransactionActivity.TRAN_ID_EXTRA, original.id);
        TransactionActivity form = Robolectric.buildActivity(TransactionActivity.class, intent).setup().get();
        assertTrue(form.onOKClicked());
        assertEquals(original.projectId, form.transaction.projectId);
    }

    @Test
    public void adjustingLastTransferCannotReverseItsDirection() {
        Account account = AccountBuilder.createDefault(db);
        Account other = AccountBuilder.withDb(db).currency(account.currency).title("Other").create();
        Transaction original = TransactionBuilder.withDb(db).account(account).amount(-1000)
                .withTransferSplit(other, -1000, 1000).create();
        Intent intent = new Intent(context, TransactionActivity.class)
                .putExtra(AbstractTransactionActivity.TRAN_ID_EXTRA, original.id);
        TransactionActivity form = Robolectric.buildActivity(TransactionActivity.class, intent).setup().get();
        form.rateView.setFromAmount(500);
        form.unsplitAdjustLast();
        assertFalse(form.onOKClicked());
        form.rateView.setFromAmount(-1000);
        assertTrue(form.onOKClicked());
        assertEquals(1000, form.transaction.splits.get(0).toAmount);
    }

    @Test
    public void tilesAndStatusSaveThroughTheTransactionEditor() {
        Account account = AccountBuilder.createDefault(db);
        Category category = CategoryBuilder.createDefaultHierarchy(db).get("A");
        Project project = db.findOrInsertEntityByTitle(Project.class, "Project A");
        TransactionActivity form = Robolectric.buildActivity(TransactionActivity.class).setup().get();
        tile(form.accountChoices, account.title).performClick();
        form.categorySelector.selectCategory(category.id);
        form.projectSelector.selectEntity(project.id);
        form.findViewById(R.id.status).performClick();
        form.rateView.setFromAmount(-1250);
        assertTrue(form.onOKClicked());
        assertEquals(account.id, form.transaction.fromAccountId);
        assertEquals(category.id, form.transaction.categoryId);
        assertEquals(project.id, form.transaction.projectId);
        assertEquals(TransactionStatus.RC, form.transaction.status);
        assertEquals(-1250, form.transaction.fromAmount);
        form.findViewById(R.id.category_split).performClick();
        assertTrue(form.categorySelector.isSplitCategorySelected());
        assertEquals(0, form.projectSelector.getSelectedEntityId());
        form.findViewById(R.id.category_split).performClick();
        assertFalse(form.categorySelector.isSplitCategorySelected());
    }

    @Test
    public void splitItemsSurviveSwitchingOutOfSplitModeAndBack() {
        Account account = AccountBuilder.createDefault(db);
        Category category = CategoryBuilder.createDefaultHierarchy(db).get("A");
        Project project = db.findOrInsertEntityByTitle(Project.class, "Project A");
        Transaction original = TransactionBuilder.withDb(db).account(account).amount(-1250)
                .withSplit(category, project, -500).withSplit(category, -750).create();
        Intent intent = new Intent(context, TransactionActivity.class)
                .putExtra(AbstractTransactionActivity.TRAN_ID_EXTRA, original.id);
        TransactionActivity form = Robolectric.buildActivity(TransactionActivity.class, intent).setup().get();
        form.findViewById(R.id.category_split).performClick();
        form.findViewById(R.id.category_split).performClick();
        assertTrue(form.onOKClicked());
        assertEquals(2, form.transaction.splits.size());
        assertTrue(form.transaction.splits.stream().anyMatch(part -> part.projectId == project.id && part.fromAmount == -500));
    }

    @Test
    public void inlineSplitEditsUpdateRemainingAndSave() {
        Account account = AccountBuilder.createDefault(db);
        Category category = CategoryBuilder.createDefaultHierarchy(db).get("A");
        Transaction original = TransactionBuilder.withDb(db).account(account).amount(-1250)
                .withSplit(category, -1250).create();
        Intent intent = new Intent(context, TransactionActivity.class)
                .putExtra(AbstractTransactionActivity.TRAN_ID_EXTRA, original.id);
        TransactionActivity form = Robolectric.buildActivity(TransactionActivity.class, intent).setup().get();
        android.widget.TextView primary = form.findViewById(R.id.split_amount).findViewById(R.id.primary);
        primary.setText("8");
        assertFalse(form.onOKClicked());
        form.rateView.setFromAmount(-850);
        assertTrue(form.onOKClicked());
        assertEquals(-850, form.transaction.splits.get(0).fromAmount);
    }

    @Test
    public void inlineTransferUpdatesBothAmountsAndRemaining() {
        Account account = AccountBuilder.createDefault(db);
        Account other = AccountBuilder.withDb(db).currency(account.currency).title("Other").create();
        Transaction original = TransactionBuilder.withDb(db).account(account).amount(-1000)
                .withTransferSplit(other, -1000, 1000).create();
        Intent intent = new Intent(context, TransactionActivity.class)
                .putExtra(AbstractTransactionActivity.TRAN_ID_EXTRA, original.id);
        TransactionActivity form = Robolectric.buildActivity(TransactionActivity.class, intent).setup().get();
        View amount = form.findViewById(R.id.split_amount);
        assertEquals(View.VISIBLE, amount.getVisibility());
        assertEquals(View.GONE, amount.findViewById(R.id.signSwitcher).getVisibility());
        android.widget.EditText field = amount.findViewById(R.id.primary);
        field.getText().append("+");
        ((android.widget.TextView) amount.findViewById(R.id.primary)).setText("13");
        assertFalse(form.onOKClicked());
        form.rateView.setFromAmount(-1300);
        assertTrue(form.onOKClicked());
        assertEquals(-1300, form.transaction.splits.get(0).fromAmount);
        assertEquals(1300, form.transaction.splits.get(0).toAmount);
    }

    @Test
    public void crossCurrencyTransferKeepsItsIndependentCredit() {
        Account account = AccountBuilder.createDefault(db);
        Currency euro = CurrencyBuilder.withDb(db).name("EUR").symbol("€").title("Euro").create();
        Account other = AccountBuilder.withDb(db).currency(euro).title("Other").create();
        Transaction original = TransactionBuilder.withDb(db).account(account).amount(-1000)
                .withTransferSplit(other, -1000, 850).create();
        Intent intent = new Intent(context, TransactionActivity.class)
                .putExtra(AbstractTransactionActivity.TRAN_ID_EXTRA, original.id);
        TransactionActivity form = Robolectric.buildActivity(TransactionActivity.class, intent).setup().get();
        assertEquals(View.GONE, form.findViewById(R.id.split_amount).getVisibility());
        assertTrue(form.onOKClicked());
        assertEquals(850, form.transaction.splits.get(0).toAmount);
    }

    @Test
    public void adjustingLastTransferKeepsSameCurrencyAmountsBalanced() {
        Account account = AccountBuilder.createDefault(db);
        Account other = AccountBuilder.withDb(db).currency(account.currency).title("Other").create();
        Transaction original = TransactionBuilder.withDb(db).account(account).amount(-1000)
                .withTransferSplit(other, -1000, 1000).create();
        Intent intent = new Intent(context, TransactionActivity.class)
                .putExtra(AbstractTransactionActivity.TRAN_ID_EXTRA, original.id);
        TransactionActivity form = Robolectric.buildActivity(TransactionActivity.class, intent).setup().get();
        form.rateView.setFromAmount(-1200);
        form.unsplitAdjustLast();
        assertTrue(form.onOKClicked());
        assertEquals(-1200, form.transaction.splits.get(0).fromAmount);
        assertEquals(1200, form.transaction.splits.get(0).toAmount);
    }

    @Test
    public void changingCurrencyAfterAddingTransferSplitBlocksSave() {
        Account account = AccountBuilder.createDefault(db);
        Account other = AccountBuilder.withDb(db).currency(account.currency).title("Other").create();
        Currency euro = CurrencyBuilder.withDb(db).name("EUR").symbol("€").title("Euro").create();
        Transaction original = TransactionBuilder.withDb(db).account(account).amount(-1000)
                .withTransferSplit(other, -1000, 1000).create();
        Intent intent = new Intent(context, TransactionActivity.class)
                .putExtra(AbstractTransactionActivity.TRAN_ID_EXTRA, original.id);
        TransactionActivity form = Robolectric.buildActivity(TransactionActivity.class, intent).setup().get();
        form.onSelectedId(R.id.currency, euro.id);
        form.rateView.setFromAmount(-1000);
        form.rateView.setToAmount(-1200);
        assertFalse(form.onOKClicked());
    }

    @Test
    public void switchingSplitModePreservesIncome() {
        Account account = AccountBuilder.createDefault(db);
        TransactionActivity form = Robolectric.buildActivity(TransactionActivity.class).setup().get();
        form.onSelectedId(R.id.account, account.id);
        form.rateView.setIncome();
        form.rateView.setFromAmount(1200);
        form.findViewById(R.id.category_split).performClick();
        form.findViewById(R.id.category_split).performClick();
        assertEquals(1200, form.rateView.getFromAmount());
    }

    @Test
    public void foreignPurchaseKeepsBothAmounts() {
        Account account = AccountBuilder.createDefault(db);
        Currency original = CurrencyBuilder.withDb(db).name("EUR").symbol("€").title("Euro").create();
        TransactionActivity form = Robolectric.buildActivity(TransactionActivity.class).setup().get();
        form.onSelectedId(R.id.account, account.id);
        form.onSelectedId(R.id.currency, original.id);
        form.categorySelector.selectCategory(CategoryBuilder.createDefaultHierarchy(db).get("A").id);
        form.rateView.setFromAmount(-1500);
        form.rateView.setToAmount(-2100);
        assertTrue(form.onOKClicked());
        assertEquals(original.id, form.transaction.originalCurrencyId);
        assertEquals(-1500, form.transaction.originalFromAmount);
        assertEquals(-2100, form.transaction.fromAmount);
    }

    private static View tile(View group, String title) {
        java.util.ArrayList<View> views = new java.util.ArrayList<>();
        group.findViewsWithText(views, title, View.FIND_VIEWS_WITH_TEXT);
        return views.get(0);
    }

    @Test
    public void swapReversesBothSidesIncludingDifferentCurrencies() {
        Account first = AccountBuilder.createDefault(db);
        Currency other = CurrencyBuilder.withDb(db).name("EUR").symbol("€").title("Euro").create();
        Account second = AccountBuilder.withDb(db).currency(other).title("Account B").create();
        TransferActivity form = Robolectric.buildActivity(TransferActivity.class).setup().get();
        form.onSelectedId(R.id.account_from, first.id);
        form.onSelectedId(R.id.account_to, second.id);
        form.rateView.setFromAmount(-1800);
        form.rateView.setToAmount(1200);
        form.findViewById(R.id.editor_swap).performClick();
        assertTrue(form.onOKClicked());
        assertEquals(second.id, form.transaction.fromAccountId);
        assertEquals(first.id, form.transaction.toAccountId);
        assertEquals(-1200, form.transaction.fromAmount);
        assertEquals(1800, form.transaction.toAmount);
        assertNull(form.findViewById(R.id.project));
    }
}
