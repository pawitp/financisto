package ru.orangesoftware.financisto.activity;

import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.XmlResourceParser;

import androidx.test.core.app.ApplicationProvider;
import androidx.viewpager2.widget.ViewPager2;

import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowAppTask;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowToast;
import org.xmlpull.v1.XmlPullParser;

import java.util.ArrayList;
import java.util.List;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.db.AbstractDbTest;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.test.AccountBuilder;
import ru.orangesoftware.financisto.test.CategoryBuilder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ShortcutsTest extends AbstractDbTest {

    private static final String ANDROID = "http://schemas.android.com/apk/res/android";

    @Test
    public void the_launcher_activity_offers_the_shortcuts() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        ActivityInfo main = context.getPackageManager().getActivityInfo(
                new ComponentName(context, MainActivity.class), PackageManager.GET_META_DATA);
        assertNotNull(main.metaData);
        assertTrue(main.metaData.containsKey("android.app.shortcuts"));
    }

    @Test
    public void each_shortcut_opens_an_exported_form_of_this_app() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        List<Intent> intents = shortcutIntents(context);
        assertEquals(2, intents.size());
        assertEquals(TransactionActivity.class.getName(), intents.get(0).getComponent().getClassName());
        assertEquals(TransferActivity.class.getName(), intents.get(1).getComponent().getClassName());
        for (Intent intent : intents) {
            // the launcher starts it from another app
            assertEquals(context.getPackageName(), intent.getComponent().getPackageName());
            ActivityInfo info = context.getPackageManager().getActivityInfo(intent.getComponent(), 0);
            assertTrue(info.exported);
            assertTrue(intent.getBooleanExtra(AbstractTransactionActivity.FROM_SHORTCUT_EXTRA, false));
        }
    }

    @Test
    public void saving_a_form_from_a_shortcut_goes_on_to_the_blotter() throws Exception {
        Account account = AccountBuilder.createDefault(db);
        // the first shortcut, New transaction; New transfer saves through the same code
        Intent intent = shortcutIntents(ApplicationProvider.getApplicationContext()).get(0)
                .putExtra(AbstractTransactionActivity.ACCOUNT_ID_EXTRA, account.id);
        AbstractTransactionActivity form = Robolectric.buildActivity(formClass(intent), intent).setup().get();
        ShadowLooper.idleMainLooper();
        form.categorySelector.selectCategory(CategoryBuilder.createDefaultHierarchy(db).get("A1").id);
        form.findViewById(R.id.bSave).performClick();
        ShadowLooper.idleMainLooper();

        assertTrue(form.isFinishing());
        Intent next = Shadows.shadowOf(form).getNextStartedActivity();
        assertNotNull(next);
        assertEquals(MainActivity.class.getName(), next.getComponent().getClassName());
        assertEquals("blotter", next.getStringExtra(MainActivity.EXTRA_TAB));
        assertTrue((next.getFlags() & Intent.FLAG_ACTIVITY_CLEAR_TOP) != 0);
    }

    @Test
    public void a_screen_left_open_over_the_tabs_comes_back_instead_of_the_blotter() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        ActivityManager.RecentTaskInfo info = new ActivityManager.RecentTaskInfo();
        info.baseActivity = new ComponentName(context, MainActivity.class);
        info.topActivity = new ComponentName(context, TransactionActivity.class);
        ActivityManager.AppTask mainTask = ShadowAppTask.newInstance();
        Shadows.shadowOf(mainTask).setTaskInfo(info);
        Shadows.shadowOf(context.getSystemService(ActivityManager.class)).setAppTasks(List.of(mainTask));

        Account account = AccountBuilder.createDefault(db);
        Intent intent = shortcutIntents(context).get(0)
                .putExtra(AbstractTransactionActivity.ACCOUNT_ID_EXTRA, account.id);
        AbstractTransactionActivity form = Robolectric.buildActivity(formClass(intent), intent).setup().get();
        ShadowLooper.idleMainLooper();
        form.categorySelector.selectCategory(CategoryBuilder.createDefaultHierarchy(db).get("A1").id);
        form.findViewById(R.id.bSave).performClick();
        ShadowLooper.idleMainLooper();

        assertTrue(form.isFinishing());
        assertNull(Shadows.shadowOf(form).getNextStartedActivity());
        assertEquals(context.getString(R.string.transaction_saved), ShadowToast.getTextOfLatestToast());
    }

    @Test
    public void recents_starting_the_task_over_opens_the_startup_tab() {
        Intent intent = new Intent(ApplicationProvider.getApplicationContext(), MainActivity.class)
                .putExtra(MainActivity.EXTRA_TAB, "blotter")
                .addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY);
        MainActivity activity = Robolectric.buildActivity(MainActivity.class, intent).setup().get();
        ViewPager2 pager = activity.findViewById(R.id.pager);
        assertEquals(0, pager.getCurrentItem());
    }

    @Test
    public void saving_a_form_opened_in_the_app_only_closes_it() {
        Account account = AccountBuilder.createDefault(db);
        Intent intent = new Intent(ApplicationProvider.getApplicationContext(), TransactionActivity.class)
                .putExtra(AbstractTransactionActivity.ACCOUNT_ID_EXTRA, account.id);
        TransactionActivity form = Robolectric.buildActivity(TransactionActivity.class, intent).setup().get();
        ShadowLooper.idleMainLooper();
        form.categorySelector.selectCategory(CategoryBuilder.createDefaultHierarchy(db).get("A1").id);
        form.findViewById(R.id.bSave).performClick();
        ShadowLooper.idleMainLooper();

        assertTrue(form.isFinishing());
        assertNull(Shadows.shadowOf(form).getNextStartedActivity());
    }

    @Test
    public void the_main_screen_opens_on_the_tab_it_is_sent_to() {
        Intent intent = new Intent(ApplicationProvider.getApplicationContext(), MainActivity.class)
                .putExtra(MainActivity.EXTRA_TAB, "blotter");
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class, intent).setup();
        ViewPager2 pager = controller.get().findViewById(R.id.pager);
        assertEquals(1, pager.getCurrentItem());

        // already open on another tab: it switches
        pager.setCurrentItem(3, false);
        ShadowLooper.idleMainLooper();
        controller.pause().stop();
        controller.newIntent(intent);
        controller.restart().start().resume();
        ShadowLooper.idleMainLooper();
        assertEquals(1, pager.getCurrentItem());
    }

    @Test
    public void a_shortcut_opens_an_empty_form() throws Exception {
        AccountBuilder.createDefault(db);
        for (Intent intent : shortcutIntents(ApplicationProvider.getApplicationContext())) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            AbstractTransactionActivity activity = Robolectric.buildActivity(formClass(intent), intent).setup().get();
            ShadowLooper.idleMainLooper();
            assertFalse(activity.isFinishing());
            assertEquals(0, activity.rateView.getFromAmount());
        }
    }

    private static Class<? extends AbstractTransactionActivity> formClass(Intent intent) throws ClassNotFoundException {
        return Class.forName(intent.getComponent().getClassName()).asSubclass(AbstractTransactionActivity.class);
    }

    private static List<Intent> shortcutIntents(Context context) throws Exception {
        List<Intent> intents = new ArrayList<>();
        try (XmlResourceParser parser = context.getResources().getXml(R.xml.shortcuts)) {
            for (int event = parser.next(); event != XmlPullParser.END_DOCUMENT; event = parser.next()) {
                if (event == XmlPullParser.START_TAG && parser.getName().equals("intent")) {
                    Intent intent = new Intent(parser.getAttributeValue(ANDROID, "action"));
                    intent.setClassName(parser.getAttributeValue(ANDROID, "targetPackage"),
                            parser.getAttributeValue(ANDROID, "targetClass"));
                    intents.add(intent);
                } else if (event == XmlPullParser.START_TAG && parser.getName().equals("extra")) {
                    intents.get(intents.size() - 1).putExtra(parser.getAttributeValue(ANDROID, "name"),
                            parser.getAttributeBooleanValue(ANDROID, "value", false));
                }
            }
        }
        return intents;
    }
}
