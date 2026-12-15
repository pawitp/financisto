package ru.orangesoftware.financisto.activity;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;

import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.db.AbstractDbTest;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Transaction;
import ru.orangesoftware.financisto.test.AccountBuilder;
import ru.orangesoftware.financisto.test.TransactionBuilder;
import ru.orangesoftware.financisto.test.TransferBuilder;

import static org.junit.Assert.*;

/** A new entry opens with the cursor in the amount and the keyboard up. */
public class EditorKeyboardTest extends AbstractDbTest {

    @Test
    public void newTransactionOpensKeyboard() {
        AccountBuilder.createDefault(db);
        assertKeyboard(Robolectric.buildActivity(TransactionActivity.class).setup().get(), true);
    }

    @Test
    public void newTransferOpensKeyboard() {
        AccountBuilder.createDefault(db);
        assertKeyboard(Robolectric.buildActivity(TransferActivity.class).setup().get(), true);
    }

    @Test
    public void existingTransactionKeepsKeyboardClosed() {
        Account account = AccountBuilder.createDefault(db);
        Transaction t = TransactionBuilder.withDb(db).account(account).amount(-1000).create();
        Intent intent = new Intent(context, TransactionActivity.class)
                .putExtra(AbstractTransactionActivity.TRAN_ID_EXTRA, t.id);
        assertKeyboard(Robolectric.buildActivity(TransactionActivity.class, intent).setup().get(), false);
    }

    @Test
    public void copyOfTransactionOpensKeyboard() {
        Account account = AccountBuilder.createDefault(db);
        Transaction t = TransactionBuilder.withDb(db).account(account).amount(-1000).create();
        Intent intent = new Intent(context, TransactionActivity.class)
                .putExtra(AbstractTransactionActivity.TRAN_ID_EXTRA, t.id)
                .putExtra(AbstractTransactionActivity.DUPLICATE_EXTRA, true);
        assertKeyboard(Robolectric.buildActivity(TransactionActivity.class, intent).setup().get(), true);
    }

    @Test
    public void existingTransferKeepsKeyboardClosed() {
        Account from = AccountBuilder.createDefault(db);
        Account to = AccountBuilder.withDb(db).title("Savings").currency(from.currency).create();
        Transaction t = TransferBuilder.withDb(db).fromAccount(from).fromAmount(-1000).toAccount(to).toAmount(1000).create();
        Intent intent = new Intent(context, TransferActivity.class)
                .putExtra(AbstractTransactionActivity.TRAN_ID_EXTRA, t.id);
        assertKeyboard(Robolectric.buildActivity(TransferActivity.class, intent).setup().get(), false);
    }

    @Test
    public void newSplitPartOpensKeyboardButReopenedPartDoesNot() {
        Account account = AccountBuilder.createDefault(db);
        assertKeyboard(split(account, SplitTransactionActivity.class, true), true);
        assertKeyboard(split(account, SplitTransactionActivity.class, false), false);
        assertKeyboard(split(account, SplitTransferActivity.class, true), true);
        assertKeyboard(split(account, SplitTransferActivity.class, false), false);
    }

    @Test
    public void rebuiltNewTransactionDoesNotForceKeyboard() {
        AccountBuilder.createDefault(db);
        ActivityController<TransactionActivity> c = Robolectric.buildActivity(TransactionActivity.class).setup();
        c.recreate();
        int state = c.get().getWindow().getAttributes().softInputMode & WindowManager.LayoutParams.SOFT_INPUT_MASK_STATE;
        assertNotEquals(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE, state);
    }

    private Activity split(Account account, Class<? extends AbstractSplitActivity> type, boolean isNew) {
        Transaction split = new Transaction();
        split.fromAccountId = account.id;
        split.fromAmount = split.unsplitAmount = -100;
        Intent intent = new Intent(context, type);
        split.toIntentAsSplit(intent);
        intent.putExtra(AbstractSplitActivity.NEW_SPLIT_EXTRA, isNew);
        return Robolectric.buildActivity(type, intent).setup().get();
    }

    private static void assertKeyboard(Activity activity, boolean open) {
        int mode = activity.getWindow().getAttributes().softInputMode;
        int state = mode & WindowManager.LayoutParams.SOFT_INPUT_MASK_STATE;
        assertEquals(open, state == WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        View focus = activity.getWindow().getDecorView().findFocus();
        boolean inAmount = focus instanceof EditText && isInside(focus, activity.findViewById(R.id.editor_amounts));
        assertEquals(open, inAmount);
        if (open) {
            assertEquals(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE, mode & WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST);
        }
    }

    private static boolean isInside(View v, View ancestor) {
        for (Object p = v; p instanceof View; p = ((View) p).getParent()) {
            if (p == ancestor) return true;
        }
        return false;
    }
}
