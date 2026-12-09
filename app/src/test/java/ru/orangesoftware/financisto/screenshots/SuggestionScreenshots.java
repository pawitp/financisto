package ru.orangesoftware.financisto.screenshots;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.activity.AbstractTransactionActivity;
import ru.orangesoftware.financisto.activity.SuggestionActivity;
import ru.orangesoftware.financisto.activity.TransactionActivity;
import ru.orangesoftware.financisto.db.AbstractDbTest;
import ru.orangesoftware.financisto.db.DatabaseHelper.TransactionColumns;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Category;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.model.Transaction;
import ru.orangesoftware.financisto.suggest.SuggestionDrafts;
import ru.orangesoftware.financisto.suggest.TrustedApps;
import ru.orangesoftware.financisto.test.AccountBuilder;
import ru.orangesoftware.financisto.test.CurrencyBuilder;
import ru.orangesoftware.financisto.test.DateTime;
import ru.orangesoftware.financisto.test.TransactionBuilder;

import static org.junit.Assume.assumeTrue;
import static org.robolectric.Shadows.shadowOf;

/**
 * Renders the suggested-changes screens to PNG for design review: the review list, the allow
 * prompt and the transaction form filled in from a suggestion, in both themes. Skipped unless
 * FINANCISTO_SCREENSHOTS names an output directory.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp-xhdpi")
public class SuggestionScreenshots extends AbstractDbTest {

    private static final String CALLER = "com.example.assistant";

    private File out;
    /** Every activity a test starts, destroyed afterwards: one left alive would be recreated by the next test's theme. */
    private final List<ActivityController<?>> controllers = new ArrayList<>();
    private Account visa;
    private Account bank;
    private Category food;
    private Category transport;
    private Transaction grab;
    private Transaction starbucks;
    private Transaction lotus;
    private Transaction lotusAgain;
    private Transaction taxi;

    @Before
    public void setUp() throws Exception {
        String dir = System.getenv("FINANCISTO_SCREENSHOTS");
        assumeTrue(dir != null);
        out = new File(dir);
        out.mkdirs();
        super.setUp();

        Currency thb = CurrencyBuilder.withDb(db).title("Thai Baht").name("THB").symbol("฿").makeDefault().create();
        CurrencyBuilder.withDb(db).title("US Dollar").name("USD").symbol("$").create();
        visa = AccountBuilder.withDb(db).title("KBank Visa").currency(thb).create();
        bank = AccountBuilder.withDb(db).title("KBank Savings").currency(thb).create();
        food = category("Food");
        transport = category("Transport");
        category("Shopping");
        grab = expense(-12000, 1, 9, 15, "Grab", transport);
        starbucks = expense(-15500, 2, 8, 40, "Starbucks", food);
        lotus = expense(-35000, 2, 18, 5, "Lotus's", food);
        lotusAgain = expense(-35000, 2, 18, 5, "Lotus's", food);
        taxi = expense(-9000, 4, 22, 30, "Taxi", transport);

        PackageInfo info = new PackageInfo();
        info.packageName = CALLER;
        info.applicationInfo = new ApplicationInfo();
        info.applicationInfo.packageName = CALLER;
        info.applicationInfo.nonLocalizedLabel = "Assistant";
        info.signingInfo = new SigningInfo();
        shadowOf(info.signingInfo).setSignatures(new Signature[]{new Signature(new byte[]{0x30, 0x42, 0x17, 0x5c, 0x6a, 0x21, 0x7f, 0x03})});
        shadowOf(context.getPackageManager()).installPackage(info);
    }

    private Category category(String title) {
        Category c = new Category();
        c.title = title;
        c.id = db.insertOrUpdate(c, Collections.emptyList());
        return c;
    }

    private static long at(int day, int hour, int minute) {
        return DateTime.date(2026, 11, day).at(hour, minute, 0, 0).asLong();
    }

    private Transaction expense(long amount, int day, int hour, int minute, String payee, Category category) {
        return TransactionBuilder.withDb(db).account(visa).amount(amount).dateTime(DateTime.fromTimestamp(at(day, hour, minute)))
                .payee(payee).category(category).create();
    }

    private String ref(Account a) {
        return "{'id':" + a.id + ",'name':'" + a.title + "'}";
    }

    private String ref(Category c) {
        return "{'id':" + c.id + ",'name':'" + c.title + "'}";
    }

    private String target(Transaction t, long amount) {
        return "{'id':" + t.id + ",'expect':{'amount':" + amount + ",'datetime':" + t.dateTime + ",'account':" + ref(visa) + "}}";
    }

    private String statement() {
        String[] changes = {
                "{'op':'add','reason':'Card notification 3 Nov 12:10','set':{'account':" + ref(visa) + ",'amount':-8500,'datetime':"
                        + at(3, 12, 10) + ",'category':" + ref(food) + ",'payee':'7-Eleven'}}",
                "{'op':'add','reason':'Charged in US dollars; the statement gives no time','set':{'account':" + ref(visa) + ",'amount':-129900,'datetime':"
                        + at(4, 12, 0) + ",'time_estimated':true,'payee':'Shopee','original':{'currency':'USD','amount':-3600}}}",
                "{'op':'add','reason':'Card payment from savings','set':{'account':" + ref(bank) + ",'to_account':" + ref(visa)
                        + ",'amount':-500000,'datetime':" + at(5, 9, 0) + "}}",
                "{'op':'edit','reason':'Matches the statement','transaction':" + target(grab, grab.fromAmount) + ",'set':{'status':'RC'}}",
                "{'op':'edit','reason':'Statement says 08:52, coffee','transaction':" + target(starbucks, starbucks.fromAmount)
                        + ",'set':{'datetime':" + at(2, 8, 52) + ",'status':'RC','note':'Coffee with Nok'}}",
                "{'op':'delete','reason':'Entered twice; the statement has one','transaction':" + target(lotusAgain, lotusAgain.fromAmount) + "}",
                "{'op':'edit','reason':'Statement says 95.00','transaction':" + target(taxi, -8000) + ",'set':{'amount':-9500}}",
                "{'op':'add','set':{'account':" + ref(visa) + ",'amount':-100,'datetime':" + at(6, 10, 0) + ",'project':'Trip'}}",
        };
        return ("{'v':1,'id':'s1','title':'KBank Visa statement, Nov 2026','changes':[" + String.join(",", changes) + "]}")
                .replace('\'', '"');
    }

    private SuggestionActivity review(String suggestion) {
        Intent intent = new Intent(SuggestionActivity.ACTION).setClassName(context, SuggestionActivity.class.getName())
                .putExtra(SuggestionActivity.EXTRA_SUGGESTION, suggestion);
        ActivityController<SuggestionActivity> controller = Robolectric.buildActivity(SuggestionActivity.class, intent);
        shadowOf(controller.get()).setCallingPackage(CALLER);
        controllers.add(controller);
        controller.setup();
        ShadowLooper.idleMainLooper();
        return controller.get();
    }

    @After
    public void destroyActivities() {
        for (ActivityController<?> c : controllers) {
            try {
                c.pause().stop().destroy();
            } catch (RuntimeException ignored) {
                // already finished or destroyed
            }
        }
        ShadowLooper.idleMainLooper();
    }

    private void theme(boolean dark) {
        RuntimeEnvironment.setQualifiers(dark ? "+night" : "+notnight");
        AppCompatDelegate.setDefaultNightMode(dark ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
    }

    @Test
    public void dark() throws IOException {
        theme(true);
        renderAll("dark");
    }

    @Test
    public void light() throws IOException {
        theme(false);
        renderAll("light");
    }

    /** The whole list on one tall page. */
    @Test
    @Config(qualifiers = "w360dp-h1500dp-xhdpi")
    public void full_list() throws IOException {
        theme(true);
        TrustedApps.trust(context, CALLER, TrustedApps.certificates(context, CALLER));
        save(review(statement()), "dark_list_full");
    }

    @Test
    public void large_font() throws IOException {
        RuntimeEnvironment.setFontScale(1.5f);
        theme(false);
        TrustedApps.trust(context, CALLER, TrustedApps.certificates(context, CALLER));
        SuggestionActivity activity = review(statement());
        save(activity, "light_list_font150");
        ((RecyclerView) activity.findViewById(R.id.list)).findViewHolderForAdapterPosition(4).itemView.performClick();
        ShadowLooper.idleMainLooper();
        save(activity, "light_page5_font150");
    }

    /** The allow prompt; not just the latest dialog, which another test class may have left behind. */
    private Dialog trustDialog() {
        String allow = context.getString(R.string.suggestions_allow);
        List<Dialog> dialogs = new ArrayList<>(ShadowDialog.getShownDialogs());
        Collections.reverse(dialogs);
        for (Dialog d : dialogs) {
            if (d.isShowing() && d instanceof androidx.appcompat.app.AlertDialog) {
                android.widget.Button button = ((androidx.appcompat.app.AlertDialog) d).getButton(android.content.DialogInterface.BUTTON_POSITIVE);
                if (button != null && allow.contentEquals(button.getText())) {
                    return d;
                }
            }
        }
        throw new AssertionError("no allow prompt shown");
    }

    private void renderAll(String theme) throws IOException {
        // The first time: the allow prompt.
        SuggestionActivity first = review(statement());
        saveWithDialog(first, trustDialog(), theme + "_allow");
        first.finish();

        TrustedApps.trust(context, CALLER, TrustedApps.certificates(context, CALLER));
        SuggestionActivity activity = review(statement());
        save(activity, theme + "_list");

        // A page for each kind of change, opened from its row and reached by swiping.
        RecyclerView list = activity.findViewById(R.id.list);
        list.findViewHolderForAdapterPosition(0).itemView.performClick();
        ShadowLooper.idleMainLooper();
        ViewPager2 pager = activity.findViewById(R.id.pager);
        int[] shown = {0, 1, 2, 3, 4, 5, 6, 7};
        for (int position : shown) {
            pager.setCurrentItem(position, false);
            ShadowLooper.idleMainLooper();
            save(activity, theme + "_page" + (position + 1));
        }

        // An addition (7-Eleven) edited in the form and saved from there.
        pager.setCurrentItem(3, false);
        ShadowLooper.idleMainLooper();
        activity.findViewById(R.id.bEdit).performClick();
        Intent form = shadowOf(activity).getNextStartedActivity();
        String key = form.getStringExtra(AbstractTransactionActivity.SUGGESTION_DRAFT_EXTRA);
        ActivityController<TransactionActivity> formController = Robolectric.buildActivity(TransactionActivity.class, form);
        controllers.add(formController);
        Activity formActivity = formController.setup().get();
        ShadowLooper.idleMainLooper();
        save(formActivity, theme + "_form");
        // Saved as the form saves it, creating the new payee.
        SuggestionDrafts.Draft draft = SuggestionDrafts.get(key);
        Transaction saved = draft.transaction;
        if (draft.newPayee != null) {
            saved.payeeId = db.findOrInsertEntityByTitle(ru.orangesoftware.financisto.model.Payee.class, draft.newPayee).id;
        }
        long id = db.insertOrUpdate(saved);
        shadowOf(activity).receiveResult(form, Activity.RESULT_OK, new Intent().putExtra(TransactionColumns._id.name(), id));
        ShadowLooper.idleMainLooper();
        save(activity, theme + "_page4_applied");
        activity.getOnBackPressedDispatcher().onBackPressed();
        ShadowLooper.idleMainLooper();
        save(activity, theme + "_list_after_form");
    }

    private void save(Activity activity, String name) throws IOException {
        View v = activity.getWindow().getDecorView();
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        write(b, name);
    }

    /** The screen, dimmed, with the dialog centred over it as the window manager would place it. */
    private void saveWithDialog(Activity activity, Dialog dialog, String name) throws IOException {
        View host = activity.getWindow().getDecorView();
        Bitmap b = Bitmap.createBitmap(host.getWidth(), host.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        host.draw(c);
        c.drawColor(0x99000000);
        View d = dialog.getWindow().getDecorView();
        float density = activity.getResources().getDisplayMetrics().density;
        int width = host.getWidth() - Math.round(2 * 24 * density);
        d.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(host.getHeight(), View.MeasureSpec.AT_MOST));
        d.layout(0, 0, d.getMeasuredWidth(), d.getMeasuredHeight());
        c.save();
        c.translate((host.getWidth() - d.getMeasuredWidth()) / 2f, (host.getHeight() - d.getMeasuredHeight()) / 2f);
        d.draw(c);
        c.restore();
        write(b, name);
    }

    private void write(Bitmap b, String name) throws IOException {
        try (FileOutputStream fos = new FileOutputStream(new File(out, "suggest_" + name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, fos);
        }
    }
}
