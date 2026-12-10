package ru.orangesoftware.financisto.suggest;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import ru.orangesoftware.financisto.model.TransactionStatus;
import ru.orangesoftware.financisto.suggest.Suggestion.Change;
import ru.orangesoftware.financisto.suggest.Suggestion.Op;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

@RunWith(RobolectricTestRunner.class)
public class SuggestionTest {

    /** JSON written with single quotes, for readability. */
    static String json(String s) {
        return s.replace('\'', '"');
    }

    static String batch(String... changes) {
        return json("{'v':1,'id':'s1','title':'Statement','changes':[" + String.join(",", changes) + "]}");
    }

    @Test
    public void parses_each_kind_of_change() throws Exception {
        Suggestion s = Suggestion.parse(batch(
                "{'op':'add','reason':'Card notification','set':{'account':{'id':3,'name':'Visa'},'amount':-35000,"
                        + "'datetime':1793682600000,'time_estimated':true,'category':{'id':12,'name':'Food'},"
                        + "'original':{'currency':'USD','amount':-1000}}}",
                "{'op':'edit','transaction':{'id':1234,'expect':{'amount':-120000,'datetime':1793516400000,"
                        + "'account':{'id':3,'name':'Visa'},'payee':null}},'set':{'status':'RC','note':null,'category':null}}",
                "{'op':'delete','transaction':{'id':1240,'expect':{'amount':-35000,'datetime':1793682600000,"
                        + "'account':{'id':3,'name':'Visa'}}}}"));

        assertEquals("s1", s.id);
        assertEquals("Statement", s.title);
        assertEquals(3, s.changes.size());

        Change add = s.changes.get(0);
        assertNull(add.error);
        assertEquals(Op.ADD, add.op);
        assertEquals("Card notification", add.reason);
        assertEquals(3, add.set.account.id);
        assertEquals(-35000L, (long) add.set.amount);
        assertEquals(1793682600000L, (long) add.set.datetime);
        assertTrue(add.set.timeEstimated);
        assertEquals("Food", add.set.category.name);
        assertEquals("USD", add.set.original.currency);

        Change edit = s.changes.get(1);
        assertNull(edit.error);
        assertEquals(1234, edit.transactionId);
        assertTrue(edit.expect.hasPayee);
        assertNull(edit.expect.payee);
        assertEquals(TransactionStatus.RC, edit.set.status);
        assertTrue(edit.set.hasNote);
        assertNull(edit.set.note);
        assertTrue(edit.set.hasCategory);
        assertNull(edit.set.category);
        assertFalse(edit.set.onlyLabels());

        Change delete = s.changes.get(2);
        assertNull(delete.error);
        assertEquals(Op.DELETE, delete.op);
        assertFalse(delete.expect.hasPayee);
        assertNull(delete.set);
    }

    @Test
    public void refuses_a_payee_but_still_checks_an_expected_one() throws Exception {
        Suggestion s = Suggestion.parse(batch(
                "{'op':'add','set':{'account':{'id':3,'name':'Visa'},'amount':-100,'datetime':1,'payee':'7-Eleven'}}",
                "{'op':'edit','transaction':{'id':1,'expect':{'amount':1,'datetime':1,'account':{'id':3,'name':'Visa'}}},'set':{'payee':null}}",
                "{'op':'edit','transaction':{'id':1,'expect':{'amount':1,'datetime':1,'account':{'id':3,'name':'Visa'},'payee':'Grab'}},'set':{'note':'x'}}"));
        assertEquals("payees are not supported", s.changes.get(0).error);
        assertEquals("payees are not supported", s.changes.get(1).error);
        assertNull(s.changes.get(2).error);
        assertEquals("Grab", s.changes.get(2).expect.payee);
    }

    @Test
    public void refuses_a_request_that_is_not_in_the_format() {
        assertRefused("not json");
        assertRefused(json("{'v':2,'id':'x','changes':[{'op':'delete'}]}"));
        assertRefused(json("{'v':1,'changes':[{'op':'delete'}]}"));
        assertRefused(json("{'v':1,'id':'x','changes':[]}"));
        assertRefused(json("{'v':1,'id':'x','changes':{}}"));
        assertRefused(json("{'v':1,'id':'x','changes':[{'op':'delete'}],'extra':1}"));
        StringBuilder many = new StringBuilder();
        for (int i = 0; i <= Suggestion.MAX_CHANGES; i++) {
            many.append(i > 0 ? "," : "").append("{'op':'delete'}");
        }
        assertRefused(batch(many.toString()));
    }

    @Test
    public void keeps_a_malformed_change_with_the_reason() throws Exception {
        Suggestion s = Suggestion.parse(batch(
                "{'op':'move'}",
                "{'op':'add','set':{'account':{'id':3,'name':'Visa'},'amount':-1.5,'datetime':1}}",
                "{'op':'add','set':{'account':{'id':3,'name':'Visa'},'amount':-100,'datetime':1,'project':'x'}}",
                "{'op':'add','set':{'account':{'id':3,'name':'Visa'},'datetime':1}}",
                "{'op':'edit','transaction':{'id':1,'expect':{'amount':1,'datetime':1,'account':{'id':3,'name':'Visa'}}},'set':{}}",
                "{'op':'add','set':{'account':{'id':3,'name':'Visa'},'amount':-100,'datetime':1,'note':'Shop‮gnp.exe'}}",
                "{'op':'add','set':{'account':{'id':3,'name':'Visa'},'amount':-100,'datetime':1,'status':'XX'}}",
                "{'op':'delete','transaction':{'id':0,'expect':{'amount':1,'datetime':1,'account':{'id':3,'name':'Visa'}}}}",
                "{'op':'delete','transaction':{'id':5,'expect':{'amount':1,'datetime':1,'account':{'id':3,'name':'Visa'}}}}"));
        for (int i = 0; i < 8; i++) {
            assertNotNull("change " + i, s.changes.get(i).error);
        }
        assertNull(s.changes.get(8).error);
        assertTrue(s.changes.get(2).error, s.changes.get(2).error.contains("project"));
    }

    @Test
    public void allows_new_lines_only_in_notes() throws Exception {
        Suggestion s = Suggestion.parse(batch(
                "{'op':'add','set':{'account':{'id':3,'name':'Visa'},'amount':-100,'datetime':1,'note':'one\\ntwo'}}",
                "{'op':'add','set':{'account':{'id':3,'name':'Visa'},'amount':-100,'datetime':1,'category':{'id':12,'name':'one\\ntwo'}}}"));
        assertNull(s.changes.get(0).error);
        assertEquals("one\ntwo", s.changes.get(0).set.note);
        assertNotNull(s.changes.get(1).error);
    }

    @Test
    public void names_match_ignoring_case_and_spaces() {
        assertTrue(Suggestion.sameName(" KBank Visa", "kbank visa "));
        assertTrue(Suggestion.sameName(null, ""));
        assertFalse(Suggestion.sameName("Visa", "Visa 2"));
    }

    private static void assertRefused(String json) {
        try {
            Suggestion.parse(json);
            fail("accepted " + json);
        } catch (Suggestion.FormatException expected) {
        }
    }
}
