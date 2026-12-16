package ru.orangesoftware.financisto.model;

import android.content.Intent;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ru.orangesoftware.financisto.db.AbstractDbTest;
import ru.orangesoftware.financisto.test.AccountBuilder;
import ru.orangesoftware.financisto.test.CategoryBuilder;
import ru.orangesoftware.financisto.test.CurrencyBuilder;
import ru.orangesoftware.financisto.test.TransactionBuilder;

import static ru.orangesoftware.financisto.test.AttributeBuilder.attributeValue;

import static org.junit.Assert.*;

public class TransactionTest extends AbstractDbTest {

    Account a1;
    Account a2;
    Map<String, Category> categories;

    @Override
    public void setUp() throws Exception {
        super.setUp();
        Currency c1 = CurrencyBuilder.withDb(db).name("USD").title("Dollar").symbol("$").create();
        Currency c2 = CurrencyBuilder.withDb(db).name("SGD").title("Singapore Dollar").symbol("S$").create();
        a1 = AccountBuilder.createDefault(db, c1);
        a2 = AccountBuilder.createDefault(db, c2);
        categories = CategoryBuilder.createDefaultHierarchy(db);
    }

    @Test
    public void should_create_splits() {
        Transaction t = TransactionBuilder.withDb(db).account(a1).amount(200).payee("P1").category(CategoryBuilder.split(db))
                .withSplit(categories.get("A1"), 60)
                .withSplit(categories.get("A2"), 40)
                .withTransferSplit(a2, 100, 50)
                .create();
        List<Transaction> splits = db.getSplitsForTransaction(t.id);
        assertEquals(3, splits.size());
        Transaction split1 = splits.get(0);
        assertEquals(t.payeeId, split1.payeeId);
        assertEquals(a1.id, split1.fromAccountId);
        assertEquals(60, split1.fromAmount);
        assertEquals(categories.get("A1").id, split1.categoryId);
        Transaction split2 = splits.get(1);
        assertEquals(t.payeeId, split2.payeeId);
        assertEquals(a1.id, split2.fromAccountId);
        assertEquals(40, split2.fromAmount);
        assertEquals(categories.get("A2").id, split2.categoryId);
        Transaction split3 = splits.get(2);
        assertEquals(t.payeeId, split3.payeeId);
        assertEquals(a1.id, split3.fromAccountId);
        assertEquals(a2.id, split3.toAccountId);
        assertEquals(100, split3.fromAmount);
        assertEquals(50, split3.toAmount);
    }

    @Test
    public void should_insert_and_update_attributes() {
        //given
        Category aa1 = categories.get("AA1");
        Attribute attr1 = aa1.attributes.get(0);
        Attribute attr2 = aa1.attributes.get(1);
        //when inserted
        Transaction t1 = TransactionBuilder.withDb(db).account(a1).amount(1000).category(aa1)
                .withAttributes(attributeValue(attr1, "value1"), attributeValue(attr2, "value2"))
                .create();
        Transaction t2 = TransactionBuilder.withDb(db).account(a2).amount(2000)
                .withSplit(aa1, 600, "Note1", null, attributeValue(attr1, "value11"))
                .withSplit(aa1, 1400, "Note2", null, attributeValue(attr2, "value21"))
                .create();
        //then
        assertAttributes(t1, attributeValue(attr1, "value1"), attributeValue(attr2, "value2"));
        List<Transaction> splits = db.getSplitsForTransaction(t2.id);
        assertAttributes(splits.get(0), attributeValue(attr1, "value11"));
        assertAttributes(splits.get(1), attributeValue(attr2, "value21"));
        //when modified
        db.insertOrUpdate(t1, Arrays.asList(attributeValue(attr2, "value3")));
        splits.get(0).categoryAttributes = asMap(attributeValue(attr1, "value111"), attributeValue(attr2, "value222"));
        splits.get(1).categoryAttributes = asMap(attributeValue(attr1, "value333"));
        t2.splits = splits;
        db.insertOrUpdate(t2);
        //then
        assertAttributes(t1, attributeValue(attr2, "value3"));
        splits = db.getSplitsForTransaction(t2.id);
        assertAttributes(splits.get(0), attributeValue(attr1, "value111"), attributeValue(attr2, "value222"));
        assertAttributes(splits.get(1), attributeValue(attr1, "value333"));
    }

    private Map<Long, String> asMap(TransactionAttribute... values) {
        Map<Long, String> map = new HashMap<Long, String>();
        for (TransactionAttribute value : values) {
            map.put(value.attributeId, value.value);
        }
        return map;
    }

    private void assertAttributes(Transaction t, TransactionAttribute... values) {
        Map<Long, String> attributes = db.getAllAttributesForTransaction(t.id);
        assertEquals(values.length, attributes.size());
        for (TransactionAttribute value : values) {
            assertEquals(value.value, attributes.get(value.attributeId));
        }
    }

    @Test
    public void should_duplicate_splits() {
        Transaction t = TransactionBuilder.withDb(db).account(a1).amount(-150).category(CategoryBuilder.split(db))
                .withSplit(categories.get("A1"), -60)
                .withSplit(categories.get("A2"), -40)
                .withTransferSplit(a2, -50, 40)
                .create();
        List<Transaction> splits = db.getSplitsForTransaction(t.id);
        assertEquals(3, splits.size());
        long newId = db.duplicateTransaction(t.id);
        assertNotSame(t.id, newId);
        List<Transaction> newSplits = db.getSplitsForTransaction(newId);
        assertEquals(3, newSplits.size());
        assertEquals(-150, newSplits.get(0).fromAmount + newSplits.get(1).fromAmount + newSplits.get(2).fromAmount);
    }

    @Test
    public void should_convert_split_into_regular_transaction() {
        Transaction t = TransactionBuilder.withDb(db).account(a1).amount(2000)
                .withSplit(categories.get("A1"), 500)
                .withSplit(categories.get("A2"), 1500)
                .create();
        List<Transaction> splits = db.getSplitsForTransaction(t.id);
        assertEquals(2, splits.size());
        t.categoryId = categories.get("A").id;
        t.splits = null;
        db.insertOrUpdate(t);
        splits = db.getSplitsForTransaction(t.id);
        assertEquals(0, splits.size());
    }

    @Test
    public void should_update_splits() {
        Transaction t = TransactionBuilder.withDb(db).account(a1).amount(-150).category(CategoryBuilder.split(db))
                .withSplit(categories.get("A1"), -60)
                .withSplit(categories.get("A2"), -40)
                .withTransferSplit(a2, -50, 40)
                .create();
        List<Transaction> splits = db.getSplitsForTransaction(t.id);
        assertEquals(3, splits.size());
        t.fromAmount = -250;
        splits.get(0).fromAmount = -70;
        splits.get(1).fromAmount = -50;
        splits.get(2).fromAmount = -130;
        splits.get(2).toAmount = 70;
        t.splits = splits;
        db.insertOrUpdate(t);
        splits = db.getSplitsForTransaction(t.id);
        assertEquals(3, splits.size());
    }

    @Test
    public void should_delete_splits() {
        Transaction t = TransactionBuilder.withDb(db).account(a1).amount(-150).category(CategoryBuilder.split(db))
                .withSplit(categories.get("A1"), -60)
                .withSplit(categories.get("A2"), -40)
                .withTransferSplit(a2, -50, 40)
                .create();
        List<Transaction> splits = db.getSplitsForTransaction(t.id);
        assertEquals(3, splits.size());
        db.deleteTransaction(t.id);
        splits = db.getSplitsForTransaction(t.id);
        assertEquals(0, splits.size());
    }

    @Test
    public void should_store_transaction_in_the_database() {
        Transaction t = new Transaction();
        t.fromAccountId = 1;
        t.fromAmount = 1000;
        t.categoryId = 5;
        t.accuracy = 6.0f;
        t.latitude = -11.0;
        t.isCCardPayment = 1;
        t.note = "My note";
        t.status = TransactionStatus.UR;
        long id = db.saveOrUpdate(t);
        assertTrue(id > 0);
        Transaction restored = db.load(Transaction.class, id);
        assertEquals(t.fromAccountId, restored.fromAccountId);
        assertEquals(t.fromAmount, restored.fromAmount);
        assertEquals(t.categoryId, restored.categoryId);
        assertEquals(t.note, restored.note);
        assertEquals(t.status, restored.status);
        assertEquals(t.accuracy, restored.accuracy, 0.001);
        assertEquals(t.latitude, restored.latitude, 0.001);
        assertEquals(t.isCCardPayment, restored.isCCardPayment);
    }

    @Test
    public void should_restore_split_from_intent() {
        Transaction split = new Transaction();
        split.id = -2;
        split.fromAccountId = 3;
        split.toAccountId = 5;
        split.categoryId = 7;
        split.fromAmount = -10000;
        split.toAmount = 4000;
        split.unsplitAmount = 300000;
        split.note = "My note";
        Intent intent = new Intent();
        split.toIntentAsSplit(intent);
        Transaction restored = Transaction.fromIntentAsSplit(intent);
        assertEquals(split.id, restored.id);
        assertEquals(split.fromAccountId, restored.fromAccountId);
        assertEquals(split.toAccountId, restored.toAccountId);
        assertEquals(split.categoryId, restored.categoryId);
        assertEquals(split.fromAmount, restored.fromAmount);
        assertEquals(split.toAmount, restored.toAmount);
        assertEquals(split.unsplitAmount, restored.unsplitAmount);
        assertEquals(split.note, restored.note);
    }

    @Test
    public void should_keep_every_field_through_a_parcel() throws Exception {
        Transaction t = filled(1);
        t.categoryAttributes = new HashMap<>();
        t.categoryAttributes.put(4L, "red");
        t.categoryAttributes.put(9L, null);
        Transaction part = filled(100);
        Transaction transferPart = filled(200);
        t.splits = Arrays.asList(part, transferPart);

        Transaction restored = throughParcel(t);

        assertSameFields(t, restored);
        assertEquals(t.categoryAttributes, restored.categoryAttributes);
        assertEquals(2, restored.splits.size());
        assertSameFields(part, restored.splits.get(0));
        assertSameFields(transferPart, restored.splits.get(1));
        assertNull(restored.splits.get(0).splits);
        assertNull(restored.splits.get(0).categoryAttributes);
    }

    @Test
    public void should_keep_missing_values_through_a_parcel() throws Exception {
        Transaction t = new Transaction();
        t.status = null;
        Transaction restored = throughParcel(t);
        assertSameFields(t, restored);
        assertNull(restored.splits);
        assertNull(restored.categoryAttributes);
    }

    private static Transaction throughParcel(Transaction t) {
        android.os.Parcel parcel = android.os.Parcel.obtain();
        try {
            parcel.writeParcelable(t, 0);
            parcel.setDataPosition(0);
            return parcel.readParcelable(Transaction.class.getClassLoader(), Transaction.class);
        } finally {
            parcel.recycle();
        }
    }

    /** A transaction with a different value in each field, so a field left out of the parcel shows. */
    private static Transaction filled(int seed) throws Exception {
        Transaction t = new Transaction();
        int n = seed;
        for (java.lang.reflect.Field f : Transaction.class.getFields()) {
            if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
            Class<?> type = f.getType();
            n++;
            if (type == long.class) f.setLong(t, n * 1000L + 7);
            else if (type == int.class) f.setInt(t, n);
            else if (type == float.class) f.setFloat(t, n + 0.5f);
            else if (type == double.class) f.setDouble(t, n + 0.25);
            else if (type == String.class) f.set(t, "s" + n);
            else if (type == TransactionStatus.class) f.set(t, TransactionStatus.values()[n % TransactionStatus.values().length]);
        }
        return t;
    }

    private static void assertSameFields(Transaction expected, Transaction actual) throws Exception {
        for (java.lang.reflect.Field f : Transaction.class.getFields()) {
            if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
            Class<?> type = f.getType();
            if (type.isPrimitive() || type == String.class || type.isEnum()) {
                assertEquals(f.getName(), f.get(expected), f.get(actual));
            } else if (!f.getName().equals("splits") && !f.getName().equals("categoryAttributes")) {
                fail("Not checked through the parcel: " + f.getName());
            }
        }
    }

    @Test
    public void should_update_original_amount_for_splits() {
        Transaction t = TransactionBuilder.withDb(db).account(a1).category(CategoryBuilder.split(db))
                .amount(120).originalAmount(a2.currency, 100)
                .withSplit(categories.get("A1"), 60)
                .withSplit(categories.get("A2"), 40)
                .create();
        List<Transaction> splits = db.getSplitsForTransaction(t.id);
        assertEquals(2, splits.size());
        assertSplit(splits.get(0), t.originalCurrencyId, 60, 72);
        assertSplit(splits.get(1), t.originalCurrencyId, 40, 48);
    }

    @Test
    public void should_duplicate_splits_with_original_currency() {
        Transaction t = TransactionBuilder.withDb(db).account(a1).category(CategoryBuilder.split(db))
                .amount(120).originalAmount(a2.currency, 100)
                .withSplit(categories.get("A1"), 60)
                .withSplit(categories.get("A2"), 40)
                .create();
        long newId = db.duplicateTransaction(t.id);
        List<Transaction> splits = db.getSplitsForTransaction(newId);
        assertEquals(2, splits.size());
        assertSplit(splits.get(0), t.originalCurrencyId, 60, 72);
        assertSplit(splits.get(1), t.originalCurrencyId, 40, 48);
    }

    @Test
    public void should_duplicate_splits_with_currency_when_parent_has_no_original_currency() {
        // TransactionActivity copies the selected currency into new splits, so splits can have a currency
        // while the parent has none (account currency selected, or the original currency changed back)
        Transaction t = new Transaction();
        t.fromAccountId = a1.id;
        t.fromAmount = -150;
        t.categoryId = Category.SPLIT_CATEGORY_ID;
        Transaction s1 = new Transaction();
        s1.categoryId = categories.get("A1").id;
        s1.fromAmount = -100;
        s1.originalCurrencyId = a1.currency.id;
        Transaction s2 = new Transaction();
        s2.categoryId = categories.get("A2").id;
        s2.fromAmount = -50;
        s2.originalCurrencyId = a2.currency.id;
        t.splits = Arrays.asList(s1, s2);
        db.insertOrUpdate(t);

        long newId = db.duplicateTransaction(t.id);

        List<Transaction> splits = db.getSplitsForTransaction(newId);
        assertEquals(2, splits.size());
        assertEquals(-100, splits.get(0).fromAmount);
        assertEquals(-50, splits.get(1).fromAmount);
    }

    @Test
    public void should_duplicate_transfer_splits() {
        Transaction t = TransactionBuilder.withDb(db).account(a1).amount(-150).category(CategoryBuilder.split(db))
                .withSplit(categories.get("A1"), -100)
                .withTransferSplit(a2, -50, 40)
                .create();
        long newId = db.duplicateTransaction(t.id);
        List<Transaction> splits = db.getSplitsForTransaction(newId);
        assertEquals(2, splits.size());
        Transaction transfer = splits.get(1);
        assertEquals(a2.id, transfer.toAccountId);
        assertEquals(-50, transfer.fromAmount);
        assertEquals(40, transfer.toAmount);
        assertAccountTotal(a2, 40 + 40);
    }

    private void assertSplit(Transaction split, long originalCurrencyId, long originalAmount, long accountAmount) {
        assertEquals(originalCurrencyId, split.originalCurrencyId);
        assertEquals(originalAmount, split.originalFromAmount);
        assertEquals(accountAmount, split.fromAmount);
    }

    @Test
    public void should_detect_transfer_split_to_given_account() {
        Transaction regular = new Transaction();
        regular.fromAmount = -100;
        Transaction transfer = new Transaction();
        transfer.toAccountId = a2.id;
        transfer.fromAmount = -100;
        transfer.toAmount = 100;

        assertFalse(Transaction.hasTransferSplitToAccount(null, a2.id));
        assertFalse(Transaction.hasTransferSplitToAccount(Arrays.asList(regular), a2.id));
        assertFalse(Transaction.hasTransferSplitToAccount(Arrays.asList(regular, transfer), a1.id));
        assertTrue(Transaction.hasTransferSplitToAccount(Arrays.asList(regular, transfer), a2.id));
    }

}
