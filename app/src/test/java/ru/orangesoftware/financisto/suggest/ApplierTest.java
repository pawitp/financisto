package ru.orangesoftware.financisto.suggest;

import org.junit.Before;
import org.junit.Test;

import java.util.Map;

import ru.orangesoftware.financisto.db.AbstractDbTest;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Category;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.model.Transaction;
import ru.orangesoftware.financisto.model.TransactionStatus;
import ru.orangesoftware.financisto.test.AccountBuilder;
import ru.orangesoftware.financisto.test.CategoryBuilder;
import ru.orangesoftware.financisto.test.CurrencyBuilder;
import ru.orangesoftware.financisto.test.DateTime;
import ru.orangesoftware.financisto.test.TransactionBuilder;
import ru.orangesoftware.financisto.test.TransferBuilder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static ru.orangesoftware.financisto.suggest.SuggestionTest.batch;

public class ApplierTest extends AbstractDbTest {

    private static final long T1 = DateTime.date(2026, 11, 3).at(12, 10, 0, 0).asLong();
    private static final long T2 = DateTime.date(2026, 11, 4).at(9, 0, 0, 0).asLong();

    private Currency sgd;
    private Account visa;
    private Account cash;
    private Map<String, Category> categories;

    @Before
    public void setUp() throws Exception {
        super.setUp();
        sgd = CurrencyBuilder.createDefault(db);
        visa = AccountBuilder.withDb(db).title("Visa").currency(sgd).create();
        cash = AccountBuilder.withDb(db).title("Cash").currency(sgd).create();
        categories = CategoryBuilder.createDefaultHierarchy(db);
    }

    private String ref(Account a) {
        return "{'id':" + a.id + ",'name':'" + a.title + "'}";
    }

    private String ref(Category c) {
        return "{'id':" + c.id + ",'name':'" + c.title + "'}";
    }

    private String expect(Transaction t, Account a) {
        return "{'id':" + t.id + ",'expect':{'amount':" + t.fromAmount + ",'datetime':" + t.dateTime + ",'account':" + ref(a) + "}}";
    }

    private Outcome[] applyAll(String json) throws Exception {
        Suggestion s = Suggestion.parse(json);
        boolean[] selected = new boolean[s.changes.size()];
        java.util.Arrays.fill(selected, true);
        Outcome[] outcomes = new Outcome[selected.length];
        new Applier(db).apply(s, selected, outcomes);
        return outcomes;
    }

    private Transaction expense(Account a, long amount, long datetime) {
        return TransactionBuilder.withDb(db).account(a).amount(amount).dateTime(DateTime.fromTimestamp(datetime)).create();
    }

    @Test
    public void adds_an_expense() throws Exception {
        Outcome[] o = applyAll(batch("{'op':'add','set':{'account':" + ref(visa) + ",'amount':-35000,'datetime':" + T1
                + ",'category':" + ref(categories.get("A1")) + ",'note':'Lunch'}}"));

        assertTrue(o[0].isApplied());
        Transaction t = db.getTransaction(o[0].transactionId);
        assertEquals(visa.id, t.fromAccountId);
        assertEquals(-35000, t.fromAmount);
        assertEquals(T1, t.dateTime);
        assertEquals(categories.get("A1").id, t.categoryId);
        assertEquals(0, t.payeeId);
        assertEquals("Lunch", t.note);
        assertEquals(TransactionStatus.UR, t.status);
        assertAccountTotal(visa, -35000);
    }

    @Test
    public void refuses_a_payee_and_creates_none() throws Exception {
        Transaction t = expense(visa, -35000, T1);
        Outcome[] o = applyAll(batch(
                "{'op':'add','set':{'account':" + ref(visa) + ",'amount':-100,'datetime':" + T1 + ",'payee':'Grab'}}",
                "{'op':'edit','transaction':" + expect(t, visa) + ",'set':{'payee':'Grab','note':'x'}}"));
        assertEquals(Checker.INVALID, o[0].reason);
        assertEquals(Checker.INVALID, o[1].reason);
        assertTrue(db.getAllPayeeList().stream().noneMatch(p -> p.id > 0));
        assertNull(db.getTransaction(t.id).note);
    }

    @Test
    public void adds_a_transfer_with_the_same_amount_arriving() throws Exception {
        Outcome[] o = applyAll(batch("{'op':'add','set':{'account':" + ref(visa) + ",'to_account':" + ref(cash)
                + ",'amount':-5000,'datetime':" + T1 + "}}"));
        Transaction t = db.getTransaction(o[0].transactionId);
        assertEquals(cash.id, t.toAccountId);
        assertEquals(5000, t.toAmount);
        assertAccountTotal(visa, -5000);
        assertAccountTotal(cash, 5000);
    }

    @Test
    public void refuses_an_account_whose_name_does_not_match_or_is_closed() throws Exception {
        Account closed = AccountBuilder.withDb(db).title("Old").currency(sgd).inactive().create();
        Outcome[] o = applyAll(batch(
                "{'op':'add','set':{'account':{'id':" + visa.id + ",'name':'Cash'},'amount':-100,'datetime':" + T1 + "}}",
                "{'op':'add','set':{'account':" + ref(closed) + ",'amount':-100,'datetime':" + T1 + "}}",
                "{'op':'add','set':{'account':" + ref(visa) + ",'amount':-100,'datetime':" + T1
                        + ",'category':{'id':" + categories.get("A1").id + ",'name':'B'}}}"));
        assertEquals(Checker.ACCOUNT, o[0].reason);
        assertEquals(Checker.ACCOUNT, o[1].reason);
        assertEquals(Checker.CATEGORY, o[2].reason);
        assertAccountTotal(visa, 0);
    }

    @Test
    public void marks_a_transaction_reconciled_and_keeps_its_amount() throws Exception {
        Transaction t = expense(visa, -120000, T1);
        Outcome[] o = applyAll(batch("{'op':'edit','transaction':" + expect(t, visa) + ",'set':{'status':'RC','note':'On the statement'}}"));
        assertTrue(o[0].isApplied());
        Transaction after = db.getTransaction(t.id);
        assertEquals(TransactionStatus.RC, after.status);
        assertEquals("On the statement", after.note);
        assertEquals(-120000, after.fromAmount);
        assertAccountTotal(visa, -120000);
    }

    @Test
    public void edits_the_amount_time_and_category() throws Exception {
        Transaction t = expense(visa, -35000, T1);
        Outcome[] o = applyAll(batch("{'op':'edit','transaction':" + expect(t, visa) + ",'set':{'amount':-38000,'datetime':" + T2
                + ",'category':" + ref(categories.get("A2")) + "}}"));
        assertTrue(o[0].isApplied());
        Transaction after = db.getTransaction(t.id);
        assertEquals(-38000, after.fromAmount);
        assertEquals(T2, after.dateTime);
        assertEquals(categories.get("A2").id, after.categoryId);
        assertAccountTotal(visa, -38000);
    }

    @Test
    public void refuses_an_edit_or_deletion_of_a_transaction_that_changed() throws Exception {
        Transaction t = expense(visa, -35000, T1);
        String edit = "{'op':'edit','transaction':{'id':" + t.id + ",'expect':{'amount':-30000,'datetime':" + T1
                + ",'account':" + ref(visa) + "}},'set':{'status':'RC'}}";
        String delete = "{'op':'delete','transaction':{'id':" + t.id + ",'expect':{'amount':-35000,'datetime':" + T1
                + ",'account':" + ref(visa) + ",'payee':'Somebody'}}}";
        Outcome[] o = applyAll(batch(edit, delete));
        assertEquals(Checker.CHANGED, o[0].reason);
        assertEquals(Checker.CHANGED, o[1].reason);
        assertEquals(TransactionStatus.UR, db.getTransaction(t.id).status);
    }

    @Test
    public void a_refused_edit_still_shows_what_it_would_have_done() throws Exception {
        Transaction t = expense(visa, -35000, T1);
        String json = batch("{'op':'edit','transaction':{'id':" + t.id + ",'expect':{'amount':-30000,'datetime':" + T1
                + ",'account':" + ref(visa) + "}},'set':{'amount':-38000}}");
        Checker.Plan plan = new Checker(db).check(Suggestion.parse(json).changes.get(0));
        assertFalse(plan.ok());
        assertEquals(Checker.CHANGED, plan.invalid);
        assertEquals(-35000, plan.before.fromAmount);
        assertEquals(-38000, plan.after.fromAmount);
        Outcome[] o = applyAll(json);
        assertEquals(Checker.CHANGED, o[0].reason);
        assertEquals(-35000, db.getTransaction(t.id).fromAmount);
    }

    @Test
    public void deletes_a_transaction() throws Exception {
        Transaction t = expense(visa, -35000, T1);
        Outcome[] o = applyAll(batch("{'op':'delete','transaction':" + expect(t, visa) + "}"));
        assertTrue(o[0].isApplied());
        assertEquals(-1, db.getTransaction(t.id).id);
        assertAccountTotal(visa, 0);
    }

    @Test
    public void refuses_a_missing_transaction_a_split_part_and_a_template() throws Exception {
        Transaction split = TransactionBuilder.withDb(db).account(visa).amount(-300).dateTime(DateTime.fromTimestamp(T1))
                .withSplit(categories.get("A1"), -100).withSplit(categories.get("A2"), -200).create();
        Transaction part = db.getSplitsForTransaction(split.id).get(0);
        Transaction template = TransactionBuilder.withDb(db).account(visa).amount(-100).makeTemplate().create();
        Outcome[] o = applyAll(batch(
                "{'op':'delete','transaction':{'id':99999,'expect':{'amount':-1,'datetime':1,'account':" + ref(visa) + "}}}",
                "{'op':'edit','transaction':" + expect(part, visa) + ",'set':{'status':'RC'}}",
                "{'op':'delete','transaction':" + expect(template, visa) + "}",
                "{'op':'edit','transaction':" + expect(split, visa) + ",'set':{'amount':-400}}",
                "{'op':'edit','transaction':" + expect(split, visa) + ",'set':{'status':'RC'}}"));
        assertEquals(Checker.MISSING, o[0].reason);
        assertEquals(Checker.SPLIT, o[1].reason);
        assertEquals(Checker.TEMPLATE, o[2].reason);
        assertEquals(Checker.SPLIT, o[3].reason);
        assertTrue(o[4].isApplied());
        assertEquals(TransactionStatus.RC, db.getTransaction(part.id).status);
        assertEquals(2, db.getSplitsForTransaction(split.id).size());
    }

    @Test
    public void applies_only_the_selected_changes() throws Exception {
        Suggestion s = Suggestion.parse(batch(
                "{'op':'add','set':{'account':" + ref(visa) + ",'amount':-100,'datetime':" + T1 + "}}",
                "{'op':'add','set':{'account':" + ref(visa) + ",'amount':-200,'datetime':" + T2 + "}}"));
        Outcome[] outcomes = new Outcome[2];
        new Applier(db).apply(s, new boolean[]{false, true}, outcomes);
        assertNull(outcomes[0]);
        assertTrue(outcomes[1].isApplied());
        assertAccountTotal(visa, -200);
    }

    @Test
    public void keeps_changes_already_applied_in_the_form() throws Exception {
        Suggestion s = Suggestion.parse(batch("{'op':'add','set':{'account':" + ref(visa) + ",'amount':-100,'datetime':" + T1 + "}}"));
        Outcome[] outcomes = {Outcome.applied(42, true)};
        new Applier(db).apply(s, new boolean[]{true}, outcomes);
        assertEquals(42, outcomes[0].transactionId);
        assertAccountTotal(visa, 0);
    }

    @Test
    public void sets_the_original_amount_in_another_currency() throws Exception {
        Currency usd = CurrencyBuilder.withDb(db).title("US Dollar").name("USD").symbol("$").create();
        Outcome[] o = applyAll(batch(
                "{'op':'add','set':{'account':" + ref(visa) + ",'amount':-1350,'original':{'currency':'usd','amount':-1000},'datetime':" + T1 + "}}",
                "{'op':'add','set':{'account':" + ref(visa) + ",'amount':-1350,'original':{'currency':'XYZ','amount':-1000},'datetime':" + T1 + "}}"));
        Transaction t = db.getTransaction(o[0].transactionId);
        assertEquals(usd.id, t.originalCurrencyId);
        assertEquals(-1000, t.originalFromAmount);
        assertEquals(-1350, t.fromAmount);
        assertEquals(Checker.CURRENCY, o[1].reason);
    }

    @Test
    public void edits_a_transfer_and_keeps_the_amounts_in_step() throws Exception {
        Transaction t = TransferBuilder.withDb(db).fromAccount(visa).fromAmount(-5000).toAccount(cash).toAmount(5000)
                .dateTime(DateTime.fromTimestamp(T1)).create();
        Outcome[] o = applyAll(batch("{'op':'edit','transaction':" + expect(t, visa) + ",'set':{'amount':-6000}}",
                "{'op':'edit','transaction':{'id':" + t.id + ",'expect':{'amount':-6000,'datetime':" + T1 + ",'account':" + ref(visa)
                        + "}},'set':{'category':" + ref(categories.get("A1")) + "}}"));
        assertTrue(o[0].isApplied());
        Transaction after = db.getTransaction(t.id);
        assertEquals(-6000, after.fromAmount);
        assertEquals(6000, after.toAmount);
        assertAccountTotal(cash, 6000);
        assertEquals(Checker.INVALID, o[1].reason);
    }

    @Test
    public void checks_again_when_applying() throws Exception {
        Transaction t = expense(visa, -35000, T1);
        Suggestion s = Suggestion.parse(batch("{'op':'delete','transaction':" + expect(t, visa) + "}"));
        assertTrue(new Checker(db).check(s.changes.get(0)).ok());

        t.fromAmount = -36000;
        db.insertOrUpdate(t);
        Outcome[] outcomes = new Outcome[1];
        new Applier(db).apply(s, new boolean[]{true}, outcomes);
        assertFalse(outcomes[0].isApplied());
        assertEquals(Checker.CHANGED, outcomes[0].reason);
        assertEquals(t.id, db.getTransaction(t.id).id);
    }

    @Test
    public void result_lists_each_change_in_order() throws Exception {
        String result = Outcome.result("s1", new Outcome[]{Outcome.applied(7, true), Outcome.skipped(), Outcome.invalid(Checker.CHANGED)});
        org.json.JSONObject o = new org.json.JSONObject(result);
        assertEquals(1, o.getInt("v"));
        assertEquals("s1", o.getString("id"));
        assertEquals(7, o.getJSONArray("results").getJSONObject(0).getLong("transaction_id"));
        assertTrue(o.getJSONArray("results").getJSONObject(0).getBoolean("edited"));
        assertEquals("skipped", o.getJSONArray("results").getJSONObject(1).getString("outcome"));
        assertEquals("changed", o.getJSONArray("results").getJSONObject(2).getString("reason"));
    }
}
