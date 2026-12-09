package ru.orangesoftware.financisto.model;

import org.junit.Test;

import java.util.Map;

import ru.orangesoftware.financisto.db.AbstractDbTest;
import ru.orangesoftware.financisto.test.AccountBuilder;
import ru.orangesoftware.financisto.test.CategoryBuilder;
import ru.orangesoftware.financisto.test.CurrencyBuilder;
import ru.orangesoftware.financisto.test.DateTime;
import ru.orangesoftware.financisto.test.RateBuilder;
import ru.orangesoftware.financisto.test.TransactionBuilder;
import ru.orangesoftware.financisto.test.TransferBuilder;

import static org.junit.Assert.*;

public class BudgetTest extends AbstractDbTest {

    Budget budgetOne;
    Account account;
    Project project;
    Map<String, Category> categoriesMap;
    Map<Long, Category> categories;
    Map<Long, Project> projects;

    @Override
    public void setUp() throws Exception {
        super.setUp();
        account = AccountBuilder.createDefault(db);
        categoriesMap = CategoryBuilder.createDefaultHierarchy(db);
        categories = MyEntity.asMap(db.getCategoriesList(true));
        project = new Project();
        project.title = "P1";
        db.saveOrUpdate(project);
        projects = MyEntity.asMap(db.getAllProjectsList(true));
        createBudget();
    }

    private void createBudget() {
        budgetOne = new Budget();
        budgetOne.currency = account.currency;
        budgetOne.amount = 1000;
        budgetOne.categories = String.valueOf(categoriesMap.get("A").id);
        budgetOne.projects = String.valueOf(project.id);
        budgetOne.expanded = true;
        budgetOne.includeSubcategories = true;
        budgetOne.startDate = DateTime.date(2011, 4, 1).atMidnight().asLong();
        budgetOne.endDate = DateTime.date(2011, 4, 30).at(23, 59, 59, 999).asLong();
        db.saveOrUpdate(budgetOne);
    }

    @Test
    public void should_calculate_budget_correctly_with_regular_transactions() {
        // zero initially
        long spent = spent(budgetOne);
        assertEquals(0, spent);
        // yes, should affect budget
        TransactionBuilder.withDb(db).account(account).dateTime(DateTime.date(2011, 4, 1).atNoon()).amount(-100).category(categoriesMap.get("A")).create();
        spent = spent(budgetOne);
        assertEquals(-100, spent);
        // no, period is out
        TransactionBuilder.withDb(db).account(account).dateTime(DateTime.date(2011, 5, 1).atNoon()).amount(-200).category(categoriesMap.get("A")).create();
        spent = spent(budgetOne);
        assertEquals(-100, spent);
        // no, category is out
        TransactionBuilder.withDb(db).account(account).dateTime(DateTime.date(2011, 4, 1).atNoon()).amount(-200).category(categoriesMap.get("B")).create();
        spent = spent(budgetOne);
        assertEquals(-100, spent);
        // yes, child category
        TransactionBuilder.withDb(db).account(account).dateTime(DateTime.date(2011, 4, 2).atNoon()).amount(-200).category(categoriesMap.get("A1")).create();
        spent = spent(budgetOne);
        assertEquals(-300, spent);
    }

    @Test public void should_calculate_budget_correctly_with_splits() {
        // zero initially
        long spent = spent(budgetOne);
        assertEquals(0, spent);
        // yes, should affect budget
        Transaction t = TransactionBuilder.withDb(db).account(account).dateTime(DateTime.date(2011, 4, 1).atNoon())
                .amount(-100)
                .category(CategoryBuilder.split(db))
                .withSplit(categoriesMap.get("A1"), -60)
                .withSplit(categoriesMap.get("B"), -30)
                .withSplit(categoriesMap.get("B"), project, -10)
                .create();
        spent = spent(budgetOne);
        assertEquals(-70, spent);
        // back to zero when split gets deleted
        db.deleteTransaction(t.id);
        spent = spent(budgetOne);
        assertEquals(0, spent);
    }

    @Test
    public void should_convert_other_currencies_to_the_budget_currency_at_the_rate_on_the_day() {
        Currency eur = CurrencyBuilder.withDb(db).name("EUR").title("Euro").symbol("€").create();
        Account eurAccount = AccountBuilder.withDb(db).title("Bank").currency(eur).create();
        RateBuilder.withDb(db).from(eur).to(account.currency).at(DateTime.date(2011, 3, 1)).rate(1.5f).create();
        RateBuilder.withDb(db).from(eur).to(account.currency).at(DateTime.date(2011, 4, 10)).rate(2f).create();

        TransactionBuilder.withDb(db).account(account).dateTime(DateTime.date(2011, 4, 1).atNoon()).amount(-100).category(categoriesMap.get("A")).create();
        assertEquals(-100, spent(budgetOne));
        // the rate from March 1st is the latest on April 5th
        TransactionBuilder.withDb(db).account(eurAccount).dateTime(DateTime.date(2011, 4, 5).atNoon()).amount(-100).category(categoriesMap.get("A")).create();
        assertEquals(-250, spent(budgetOne));
        TransactionBuilder.withDb(db).account(eurAccount).dateTime(DateTime.date(2011, 4, 12).atNoon()).amount(-10).category(categoriesMap.get("A1")).create();
        assertEquals(-270, spent(budgetOne));
        // outside the budget's categories, in another currency
        TransactionBuilder.withDb(db).account(eurAccount).dateTime(DateTime.date(2011, 4, 12).atNoon()).amount(-10).category(categoriesMap.get("B")).create();
        assertEquals(-270, spent(budgetOne));
    }

    @Test
    public void should_count_the_amount_entered_in_the_budget_currency_as_it_is() {
        Currency eur = CurrencyBuilder.withDb(db).name("EUR").title("Euro").symbol("€").create();
        Account eurAccount = AccountBuilder.withDb(db).title("Bank").currency(eur).create();
        // no rate between the two currencies is needed
        TransactionBuilder.withDb(db).account(eurAccount).dateTime(DateTime.date(2011, 4, 5).atNoon()).amount(-100)
                .originalAmount(account.currency, -160).category(categoriesMap.get("A")).create();
        assertEquals(-160, spent(budgetOne));
    }

    @Test
    public void should_count_a_transfer_to_another_currency_once_on_each_side() {
        Currency eur = CurrencyBuilder.withDb(db).name("EUR").title("Euro").symbol("€").create();
        Account eurAccount = AccountBuilder.withDb(db).title("Bank").currency(eur).create();
        Budget all = createBudgetForEverything();

        // the money only moved: -100 here, +60 EUR there, which is the same 100 on the other side
        TransferBuilder.withDb(db).fromAccount(account).toAccount(eurAccount).dateTime(DateTime.date(2011, 4, 5).atNoon())
                .fromAmount(-100).toAmount(60).create();
        assertEquals(0, spent(all));
        TransferBuilder.withDb(db).fromAccount(eurAccount).toAccount(account).dateTime(DateTime.date(2011, 4, 6).atNoon())
                .fromAmount(-30).toAmount(50).create();
        assertEquals(0, spent(all));
    }

    @Test
    public void should_count_a_split_once_in_any_currency() {
        Currency eur = CurrencyBuilder.withDb(db).name("EUR").title("Euro").symbol("€").create();
        Account eurAccount = AccountBuilder.withDb(db).title("Bank").currency(eur).create();
        RateBuilder.withDb(db).from(eur).to(account.currency).at(DateTime.date(2011, 3, 1)).rate(1.5f).create();
        Budget all = createBudgetForEverything();

        TransactionBuilder.withDb(db).account(account).dateTime(DateTime.date(2011, 4, 5).atNoon()).amount(-100)
                .withSplit(categoriesMap.get("A"), -70)
                .withSplit(categoriesMap.get("B"), -30)
                .create();
        assertEquals(-100, spent(all));
        TransactionBuilder.withDb(db).account(eurAccount).dateTime(DateTime.date(2011, 4, 6).atNoon()).amount(-100)
                .withSplit(categoriesMap.get("A"), -60)
                .withSplit(categoriesMap.get("B"), -40)
                .create();
        assertEquals(-250, spent(all));
    }

    @Test
    public void should_not_count_the_receiving_side_of_a_split_transfer_at_the_original_amount() {
        Currency eur = CurrencyBuilder.withDb(db).name("EUR").title("Euro").symbol("€").create();
        Currency gbp = CurrencyBuilder.withDb(db).name("GBP").title("Pound").symbol("£").create();
        Account eurAccount = AccountBuilder.withDb(db).title("Bank").currency(eur).create();
        Account gbpAccount = AccountBuilder.withDb(db).title("Savings").currency(gbp).create();
        RateBuilder.withDb(db).from(gbp).to(account.currency).at(DateTime.date(2011, 3, 1)).rate(2.5f).create();
        Budget all = createBudgetForEverything();

        // entered as 200 in the budget's currency, 100 EUR on the account; split amounts are in the entered currency.
        // Each split part keeps its original amount, and the view copies the transfer's onto its receiving side
        TransactionBuilder.withDb(db).account(eurAccount).dateTime(DateTime.date(2011, 4, 5).atNoon()).amount(-100)
                .originalAmount(account.currency, -200)
                .withSplit(categoriesMap.get("A"), -80)
                .withTransferSplit(gbpAccount, -120, 48)
                .create();
        // -80 spent; the transfer leaves -120 and arrives as 48 GBP, which is +120
        assertEquals(-80, spent(all));
    }

    @Test
    public void should_report_a_missing_rate() {
        Currency usd = CurrencyBuilder.withDb(db).name("USD").title("Dollar").symbol("$").create();
        Account usdAccount = AccountBuilder.withDb(db).title("Card").currency(usd).create();
        TransactionBuilder.withDb(db).account(usdAccount).dateTime(DateTime.date(2011, 4, 5).atNoon()).amount(-100).category(categoriesMap.get("A")).create();

        Total total = db.fetchBudgetTotal(categories, projects, db.getHistoryRates(), budgetOne);
        assertTrue(total.isError());
        assertEquals(usd.id, total.error.currency.id);
        assertEquals(account.currency.id, total.currency.id);
    }

    @Test
    public void should_count_only_the_account_of_a_budget_for_one_account() {
        Currency eur = CurrencyBuilder.withDb(db).name("EUR").title("Euro").symbol("€").create();
        Account eurAccount = AccountBuilder.withDb(db).title("Bank").currency(eur).create();
        RateBuilder.withDb(db).from(eur).to(account.currency).at(DateTime.date(2011, 3, 1)).rate(1.5f).create();
        budgetOne.currency = null;
        budgetOne.account = eurAccount;
        db.saveOrUpdate(budgetOne);

        TransactionBuilder.withDb(db).account(account).dateTime(DateTime.date(2011, 4, 1).atNoon()).amount(-100).category(categoriesMap.get("A")).create();
        TransactionBuilder.withDb(db).account(eurAccount).dateTime(DateTime.date(2011, 4, 5).atNoon()).amount(-40).category(categoriesMap.get("A")).create();
        assertEquals(-40, spent(budgetOne));
    }

    private Budget createBudgetForEverything() {
        Budget all = new Budget();
        all.categories = ""; // what the budget screen saves when none is picked; the column is not null
        all.projects = "";
        all.currency = account.currency;
        all.amount = 1000;
        all.startDate = budgetOne.startDate;
        all.endDate = budgetOne.endDate;
        db.saveOrUpdate(all);
        return all;
    }

    private long spent(Budget b) {
        Total total = db.fetchBudgetTotal(categories, projects, db.getHistoryRates(), b);
        assertFalse(total.isError());
        return total.balance;
    }

}
