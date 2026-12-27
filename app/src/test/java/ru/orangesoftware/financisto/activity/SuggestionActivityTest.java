package ru.orangesoftware.financisto.activity;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowToast;


import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.db.AbstractDbTest;
import ru.orangesoftware.financisto.db.DatabaseHelper.TransactionColumns;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Transaction;
import ru.orangesoftware.financisto.suggest.SuggestionDrafts;
import ru.orangesoftware.financisto.suggest.TrustedApps;
import ru.orangesoftware.financisto.test.AccountBuilder;
import ru.orangesoftware.financisto.test.CategoryBuilder;
import ru.orangesoftware.financisto.test.CurrencyBuilder;
import ru.orangesoftware.financisto.test.DateTime;
import ru.orangesoftware.financisto.test.TransactionBuilder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/**
 * The review screen as another app reaches it: Robolectric names the calling package and installs
 * it with a signing certificate, so the allow-once check runs as it does on a phone.
 */
public class SuggestionActivityTest extends AbstractDbTest {

    private static final String CALLER = "com.example.assistant";
    private static final long T1 = DateTime.date(2026, 11, 3).at(12, 10, 0, 0).asLong();
    private static final long T2 = DateTime.date(2026, 11, 4).at(9, 0, 0, 0).asLong();

    private Account visa;

    @Before
    public void setUp() throws Exception {
        super.setUp();
        visa = AccountBuilder.withDb(db).title("Visa").currency(CurrencyBuilder.createDefault(db)).create();
        install(CALLER, new byte[]{1, 2, 3, 4});
    }

    private void install(String packageName, byte[] certificate) {
        PackageInfo info = new PackageInfo();
        info.packageName = packageName;
        info.applicationInfo = new ApplicationInfo();
        info.applicationInfo.packageName = packageName;
        info.applicationInfo.nonLocalizedLabel = "Assistant";
        // Robolectric keeps signers in its SigningInfo shadow, not in the real constructor's fields.
        info.signingInfo = new SigningInfo();
        shadowOf(info.signingInfo).setSignatures(new Signature[]{new Signature(certificate)});
        shadowOf(context.getPackageManager()).installPackage(info);
    }

    private void trustCaller() {
        TrustedApps.trust(context, CALLER, TrustedApps.certificates(context, CALLER));
    }

    private static String json(String s) {
        return s.replace('\'', '"');
    }

    private String add(long amount, long datetime) {
        return "{'op':'add','set':{'account':{'id':" + visa.id + ",'name':'Visa'},'amount':" + amount + ",'datetime':" + datetime + "}}";
    }

    private String delete(Transaction t, long expectedAmount) {
        return "{'op':'delete','transaction':{'id':" + t.id + ",'expect':{'amount':" + expectedAmount
                + ",'datetime':" + t.dateTime + ",'account':{'id':" + visa.id + ",'name':'Visa'}}}}";
    }

    private static String batch(String... changes) {
        return json("{'v':1,'id':'s1','title':'Visa statement','changes':[" + String.join(",", changes) + "]}");
    }

    private SuggestionActivity launch(String caller, String suggestion) {
        Intent intent = new Intent(SuggestionActivity.ACTION).setClassName(context, SuggestionActivity.class.getName())
                .putExtra(SuggestionActivity.EXTRA_SUGGESTION, suggestion);
        ActivityController<SuggestionActivity> controller = Robolectric.buildActivity(SuggestionActivity.class, intent);
        if (caller != null) {
            shadowOf(controller.get()).setCallingPackage(caller);
        }
        controller.setup();
        ShadowLooper.idleMainLooper();
        return controller.get();
    }

    private static RecyclerView list(Activity activity) {
        RecyclerView list = activity.findViewById(R.id.list);
        list.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(4000, View.MeasureSpec.EXACTLY));
        list.layout(0, 0, 1080, 4000);
        return list;
    }

    private static View row(Activity activity, int position) {
        RecyclerView.ViewHolder holder = list(activity).findViewHolderForAdapterPosition(position);
        assertNotNull("row " + position, holder);
        return holder.itemView;
    }

    /** Opens the page of the change at a list position, as tapping its row does. */
    private static View page(Activity activity, int position) {
        row(activity, position).performClick();
        ShadowLooper.idleMainLooper();
        View detail = activity.findViewById(R.id.detail_page);
        assertEquals(View.VISIBLE, detail.getVisibility());
        detail.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY));
        detail.layout(0, 0, 1080, 2000);
        ViewPager2 pager = activity.findViewById(R.id.pager);
        assertEquals(position, pager.getCurrentItem());
        RecyclerView pages = (RecyclerView) pager.getChildAt(0);
        RecyclerView.ViewHolder holder = pages.findViewHolderForAdapterPosition(position);
        assertNotNull("page " + position, holder);
        return holder.itemView;
    }

    private static JSONArray results(Activity activity) throws Exception {
        ShadowActivity shadow = shadowOf(activity);
        assertEquals(Activity.RESULT_OK, shadow.getResultCode());
        JSONObject result = new JSONObject(shadow.getResultIntent().getStringExtra(SuggestionActivity.EXTRA_RESULT));
        assertEquals("s1", result.getString("id"));
        return result.getJSONArray("results");
    }

    private static void assertRefused(Activity activity, String error) {
        assertTrue(activity.isFinishing());
        assertEquals(Activity.RESULT_CANCELED, shadowOf(activity).getResultCode());
        assertEquals(error, shadowOf(activity).getResultIntent().getStringExtra(SuggestionActivity.EXTRA_ERROR));
    }

    @Test
    public void refuses_a_caller_that_does_not_wait_for_an_answer() {
        trustCaller();
        assertRefused(launch(null, batch(add(-100, T1))), SuggestionActivity.ERROR_NOT_FOR_RESULT);
    }

    @Test
    public void refuses_a_request_that_is_not_in_the_format() {
        trustCaller();
        assertRefused(launch(CALLER, "not json"), SuggestionActivity.ERROR_INVALID);
    }

    @Test
    public void shows_no_text_from_an_unreadable_request() {
        SuggestionActivity activity = launch(CALLER, json("{'v':1,'id':'s1','Call this number':1,'changes':[]}"));
        assertRefused(activity, SuggestionActivity.ERROR_INVALID);
        // The detail goes back to the app, but the screen shows only a fixed message.
        assertEquals(context.getString(R.string.suggestions_refused_invalid), ShadowToast.getTextOfLatestToast());
        assertTrue(shadowOf(activity).getResultIntent().getStringExtra(SuggestionActivity.EXTRA_ERROR_DETAIL).contains("Call this number"));
    }

    @Test
    public void asks_before_taking_suggestions_from_a_new_app() {
        SuggestionActivity activity = launch(CALLER, batch(add(-100, T1)));
        Dialog dialog = ShadowDialog.getLatestDialog();
        assertNotNull(dialog);
        assertTrue(dialog.isShowing());
        ((AlertDialog) dialog).getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();

        assertTrue(TrustedApps.isTrusted(context, CALLER, TrustedApps.certificates(context, CALLER)));
        assertFalse(activity.isFinishing());
        assertEquals(1, list(activity).getAdapter().getItemCount());
    }

    @Test
    public void an_app_that_is_not_allowed_gets_nothing() {
        SuggestionActivity activity = launch(CALLER, batch(add(-100, T1)));
        ((AlertDialog) ShadowDialog.getLatestDialog()).getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        ShadowLooper.idleMainLooper();

        assertRefused(activity, SuggestionActivity.ERROR_NOT_ALLOWED);
        assertTrue(TrustedApps.packages(context).isEmpty());
    }

    @Test
    public void asks_again_when_the_app_is_signed_by_another_certificate() {
        trustCaller();
        install(CALLER, new byte[]{9, 9, 9, 9});
        launch(CALLER, batch(add(-100, T1)));
        Dialog dialog = ShadowDialog.getLatestDialog();
        assertNotNull(dialog);
        assertTrue(dialog.isShowing());
    }

    @Test
    public void shows_the_batch_and_applies_only_the_ticked_changes() throws Exception {
        trustCaller();
        Transaction old = TransactionBuilder.withDb(db).account(visa).amount(-500).dateTime(DateTime.fromTimestamp(T1)).create();
        SuggestionActivity activity = launch(CALLER, batch(add(-100, T1), add(-200, T2), delete(old, -500)));

        assertEquals("Visa statement", ((TextView) activity.findViewById(R.id.title)).getText().toString());
        assertEquals("2 to add, 1 to delete", ((TextView) activity.findViewById(R.id.counts)).getText().toString());
        Button apply = activity.findViewById(R.id.bApply);
        assertEquals("Apply (3)", apply.getText().toString());

        ((CheckBox) row(activity, 0).findViewById(R.id.check)).performClick();
        assertEquals("Apply (2)", apply.getText().toString());
        apply.performClick();
        ShadowLooper.idleMainLooper();

        assertTrue(activity.isFinishing());
        JSONArray results = results(activity);
        assertEquals("skipped", results.getJSONObject(0).getString("outcome"));
        assertEquals("applied", results.getJSONObject(1).getString("outcome"));
        assertEquals("applied", results.getJSONObject(2).getString("outcome"));
        Transaction added = db.getTransaction(results.getJSONObject(1).getLong("transaction_id"));
        assertEquals(-200, added.fromAmount);
        assertEquals(-1, db.getTransaction(old.id).id);
        assertAccountTotal(visa, -200);
    }

    @Test
    public void a_change_to_a_transaction_that_changed_cannot_be_ticked() throws Exception {
        trustCaller();
        Transaction t = TransactionBuilder.withDb(db).account(visa).amount(-500).dateTime(DateTime.fromTimestamp(T1)).create();
        SuggestionActivity activity = launch(CALLER, batch(add(-100, T1), delete(t, -400)));

        // Changes that cannot be applied come last.
        CheckBox check = row(activity, 1).findViewById(R.id.check);
        assertFalse(check.isEnabled());
        assertFalse(check.isChecked());
        assertEquals("Apply (1)", ((Button) activity.findViewById(R.id.bApply)).getText().toString());
        assertTrue(((TextView) row(activity, 1).findViewById(R.id.date)).getText().toString().endsWith("can't apply"));
        View page = page(activity, 1);
        String state = ((TextView) page.findViewById(R.id.state)).getText().toString();
        assertTrue(state, state.startsWith(activity.getString(R.string.suggestions_invalid_changed)));
        assertTrue(state, state.contains("saw -4.00"));
        // Nothing to tick or edit on a deletion that can't be applied.
        assertEquals(View.GONE, activity.findViewById(R.id.page_bar).getVisibility());

        // Before Apply, the answer says nothing about why: the user didn't choose to touch it.
        JSONArray results = results(activity);
        assertEquals("skipped", results.getJSONObject(0).getString("outcome"));
        assertEquals("skipped", results.getJSONObject(1).getString("outcome"));

        activity.getOnBackPressedDispatcher().onBackPressed();
        ((Button) activity.findViewById(R.id.bApply)).performClick();
        ShadowLooper.idleMainLooper();
        assertTrue(activity.isFinishing());
        results = results(activity);
        assertEquals("applied", results.getJSONObject(0).getString("outcome"));
        assertEquals("invalid", results.getJSONObject(1).getString("outcome"));
        assertEquals("changed", results.getJSONObject(1).getString("reason"));
    }

    @Test
    public void stays_open_when_a_ticked_change_is_refused_on_apply() throws Exception {
        trustCaller();
        Transaction t = TransactionBuilder.withDb(db).account(visa).amount(-500).dateTime(DateTime.fromTimestamp(T1)).create();
        SuggestionActivity activity = launch(CALLER, batch(add(-100, T2), delete(t, -500)));
        assertEquals("Apply (2)", ((Button) activity.findViewById(R.id.bApply)).getText().toString());

        // The transaction changes while the screen is open.
        t.fromAmount = -600;
        db.insertOrUpdate(t);
        ((Button) activity.findViewById(R.id.bApply)).performClick();
        ShadowLooper.idleMainLooper();

        assertFalse(activity.isFinishing());
        assertEquals(context.getString(R.string.suggestions_some_refused, 1, 1), ShadowToast.getTextOfLatestToast());
        JSONArray results = results(activity);
        assertEquals("applied", results.getJSONObject(0).getString("outcome"));
        assertEquals("invalid", results.getJSONObject(1).getString("outcome"));
        assertEquals(-600, db.getTransaction(t.id).fromAmount);
    }

    @Test
    public void a_batch_sent_again_does_not_offer_what_was_applied() throws Exception {
        trustCaller();
        String batch = batch(add(-100, T1), add(-200, T2));
        SuggestionActivity first = launch(CALLER, batch);
        ((CheckBox) row(first, 1).findViewById(R.id.check)).performClick();
        ((Button) first.findViewById(R.id.bApply)).performClick();
        ShadowLooper.idleMainLooper();
        assertTrue(first.isFinishing());
        assertAccountTotal(visa, -100);

        SuggestionActivity again = launch(CALLER, batch);
        CheckBox applied = row(again, 0).findViewById(R.id.check);
        assertFalse(applied.isEnabled());
        assertTrue(applied.isChecked());
        assertTrue(((TextView) row(again, 0).findViewById(R.id.date)).getText().toString().endsWith("applied"));
        assertEquals("Apply (1)", ((Button) again.findViewById(R.id.bApply)).getText().toString());
        ((Button) again.findViewById(R.id.bApply)).performClick();
        ShadowLooper.idleMainLooper();
        assertAccountTotal(visa, -300);
        JSONArray results = results(again);
        assertEquals("applied", results.getJSONObject(0).getString("outcome"));
        assertEquals("applied", results.getJSONObject(1).getString("outcome"));
    }

    @Test
    public void a_page_shows_every_field_and_ticks_its_change() {
        trustCaller();
        Transaction t = TransactionBuilder.withDb(db).account(visa).amount(-500).dateTime(DateTime.fromTimestamp(T1)).create();
        String edit = "{'op':'edit','reason':'On the statement','transaction':{'id':" + t.id + ",'expect':{'amount':-500,'datetime':"
                + T1 + ",'account':{'id':" + visa.id + ",'name':'Visa'}}},'set':{'amount':-700,'status':'RC'}}";
        SuggestionActivity activity = launch(CALLER, batch(edit, add(-200, T2)));

        View page = page(activity, 0);
        assertEquals("1 of 2", activity.getTitle().toString());
        // The new amount follows the old one, struck through.
        assertEquals("-5.00 S$  -7.00 S$", ((TextView) page.findViewById(R.id.amount)).getText().toString());
        ViewGroup fields = page.findViewById(R.id.fields);
        List<String> lines = new java.util.ArrayList<>();
        for (int f = 0; f < fields.getChildCount(); f++) {
            lines.add(fields.getChildAt(f).getContentDescription().toString());
        }
        assertTrue(lines.toString(), lines.contains("Status: Reconciled, was Unreconciled"));
        assertTrue(lines.toString(), lines.contains("Why: On the statement"));

        CheckBox include = activity.findViewById(R.id.include);
        assertTrue(include.isChecked());
        include.performClick();
        assertEquals("Apply (1)", ((Button) activity.findViewById(R.id.bApply)).getText().toString());

        ((ViewPager2) activity.findViewById(R.id.pager)).setCurrentItem(1, false);
        ShadowLooper.idleMainLooper();
        assertEquals("2 of 2", activity.getTitle().toString());
        assertTrue(include.isChecked());
    }

    @Test
    public void a_change_saved_from_the_form_is_reported_as_edited() throws Exception {
        trustCaller();
        SuggestionActivity activity = launch(CALLER, batch(add(-100, T1), add(-200, T2)));

        page(activity, 0);
        activity.findViewById(R.id.bEdit).performClick();
        Intent form = shadowOf(activity).getNextStartedActivity();
        assertNotNull(form);
        assertEquals(TransactionActivity.class.getName(), form.getComponent().getClassName());
        String key = form.getStringExtra(AbstractTransactionActivity.SUGGESTION_DRAFT_EXTRA);
        SuggestionDrafts.Draft draft = SuggestionDrafts.get(key);
        assertNotNull(draft);
        assertEquals(-100, draft.transaction.fromAmount);
        assertEquals(T1, draft.transaction.dateTime);

        // The user changes the amount in the form and saves it.
        Transaction saved = draft.transaction;
        saved.fromAmount = -150;
        long id = db.insertOrUpdate(saved);
        shadowOf(activity).receiveResult(form, Activity.RESULT_OK, new Intent().putExtra(TransactionColumns._id.name(), id));
        ShadowLooper.idleMainLooper();

        // Done: the page shows what was saved, with nothing left to tick or edit.
        assertEquals(View.GONE, activity.findViewById(R.id.page_bar).getVisibility());
        View page = page(activity, 0);
        assertEquals("-1.50 S$", ((TextView) page.findViewById(R.id.amount)).getText().toString());
        assertEquals(activity.getString(R.string.suggestions_applied_edited), ((TextView) page.findViewById(R.id.state)).getText().toString());
        activity.getOnBackPressedDispatcher().onBackPressed();
        ShadowLooper.idleMainLooper();
        assertEquals(View.GONE, activity.findViewById(R.id.detail_page).getVisibility());
        CheckBox check = row(activity, 0).findViewById(R.id.check);
        assertFalse(check.isEnabled());
        assertEquals("Apply (1)", ((Button) activity.findViewById(R.id.bApply)).getText().toString());
        JSONObject first = results(activity).getJSONObject(0);
        assertEquals("applied", first.getString("outcome"));
        assertEquals(id, first.getLong("transaction_id"));
        assertTrue(first.getBoolean("edited"));
    }

    @Test
    public void a_change_saved_from_the_form_as_suggested_is_not_edited() throws Exception {
        trustCaller();
        SuggestionActivity activity = launch(CALLER, batch(add(-100, T1)));
        page(activity, 0);
        activity.findViewById(R.id.bEdit).performClick();
        Intent form = shadowOf(activity).getNextStartedActivity();
        long id = db.insertOrUpdate(SuggestionDrafts.get(form.getStringExtra(AbstractTransactionActivity.SUGGESTION_DRAFT_EXTRA)).transaction);
        shadowOf(activity).receiveResult(form, Activity.RESULT_OK, new Intent().putExtra(TransactionColumns._id.name(), id));
        ShadowLooper.idleMainLooper();

        assertFalse(results(activity).getJSONObject(0).optBoolean("edited"));
        assertEquals(activity.getString(R.string.suggestions_applied), ((TextView) page(activity, 0).findViewById(R.id.state)).getText().toString());
    }

    @Test
    public void a_revised_batch_with_the_same_id_is_offered_again() throws Exception {
        trustCaller();
        SuggestionActivity first = launch(CALLER, batch(add(-100, T1)));
        ((Button) first.findViewById(R.id.bApply)).performClick();
        ShadowLooper.idleMainLooper();

        // Same id and count, but a different change: not the one that was applied.
        SuggestionActivity revised = launch(CALLER, batch(add(-300, T1)));
        assertTrue(((CheckBox) row(revised, 0).findViewById(R.id.check)).isEnabled());
        assertEquals("Apply (1)", ((Button) revised.findViewById(R.id.bApply)).getText().toString());
    }

    @Test
    public void two_open_copies_of_a_batch_apply_a_change_once() throws Exception {
        trustCaller();
        String batch = batch(add(-100, T1));
        SuggestionActivity first = launch(CALLER, batch);
        SuggestionActivity second = launch(CALLER, batch);
        ((Button) second.findViewById(R.id.bApply)).performClick();
        ShadowLooper.idleMainLooper();
        assertAccountTotal(visa, -100);

        ((Button) first.findViewById(R.id.bApply)).performClick();
        ShadowLooper.idleMainLooper();
        assertAccountTotal(visa, -100);
        assertEquals("applied", results(first).getJSONObject(0).getString("outcome"));
    }

    @Test
    public void the_way_out_reads_close_once_something_is_written() throws Exception {
        trustCaller();
        Transaction t = TransactionBuilder.withDb(db).account(visa).amount(-500).dateTime(DateTime.fromTimestamp(T1)).create();
        SuggestionActivity activity = launch(CALLER, batch(add(-100, T2), delete(t, -500)));
        Button cancel = activity.findViewById(R.id.bCancel);
        assertEquals(context.getString(R.string.cancel), cancel.getText().toString());

        t.fromAmount = -600;
        db.insertOrUpdate(t);
        ((Button) activity.findViewById(R.id.bApply)).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals(context.getString(R.string.close), cancel.getText().toString());
    }

    @Test
    public void the_form_does_not_save_over_a_newer_edit() {
        trustCaller();
        Transaction t = TransactionBuilder.withDb(db).account(visa).amount(-500).dateTime(DateTime.fromTimestamp(T1)).create();
        Transaction draft = db.getTransaction(t.id);
        draft.fromAmount = -700;
        draft.categoryId = CategoryBuilder.createDefaultHierarchy(db).get("A1").id;
        String key = SuggestionDrafts.put(draft, db.getTransaction(t.id));
        Intent intent = new Intent(context, TransactionActivity.class).putExtra(AbstractTransactionActivity.SUGGESTION_DRAFT_EXTRA, key);
        TransactionActivity form = Robolectric.buildActivity(TransactionActivity.class, intent).setup().get();
        ShadowLooper.idleMainLooper();

        // Someone changes the transaction while the form is open.
        t.fromAmount = -650;
        db.insertOrUpdate(t);
        form.findViewById(R.id.bSave).performClick();
        ShadowLooper.idleMainLooper();

        assertFalse(form.isFinishing());
        assertEquals(context.getString(R.string.suggestions_changed_meanwhile), ShadowToast.getTextOfLatestToast());
        assertEquals(-650, db.getTransaction(t.id).fromAmount);
    }

    @Test
    public void the_form_opens_with_the_suggested_values() {
        Transaction t = new Transaction();
        t.fromAccountId = visa.id;
        t.fromAmount = -4200;
        t.dateTime = T1;
        t.note = "Lunch";
        String key = SuggestionDrafts.put(t, null);
        Intent intent = new Intent(context, TransactionActivity.class).putExtra(AbstractTransactionActivity.SUGGESTION_DRAFT_EXTRA, key);
        TransactionActivity form = Robolectric.buildActivity(TransactionActivity.class, intent).setup().get();
        ShadowLooper.idleMainLooper();

        assertFalse(form.isFinishing());
        assertEquals(-4200, form.rateView.getFromAmount());
        assertEquals("Lunch", form.noteText.getText().toString());
        assertEquals(context.getString(R.string.cancel), ((Button) form.findViewById(R.id.bCancel)).getText().toString());
    }

    @Test
    public void a_form_whose_draft_is_gone_closes() {
        Intent intent = new Intent(context, TransactionActivity.class).putExtra(AbstractTransactionActivity.SUGGESTION_DRAFT_EXTRA, "gone");
        TransactionActivity form = Robolectric.buildActivity(TransactionActivity.class, intent).setup().get();
        assertTrue(form.isFinishing());
        assertNull(SuggestionDrafts.get("gone"));
    }
}
