package ru.orangesoftware.financisto.screenshots;

import android.app.Activity;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.PopupWindow;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.activity.PickerRowTest;
import ru.orangesoftware.financisto.activity.PieChartActivity;
import ru.orangesoftware.financisto.view.ActionPopup;

import static org.junit.Assume.assumeTrue;

/**
 * Renders the new screens to PNG for design review. Skipped unless FINANCISTO_SCREENSHOTS names an
 * output directory.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp-xhdpi")
public class NewUiScreenshots {

    private File out;

    @Before
    public void setUp() {
        String dir = System.getenv("FINANCISTO_SCREENSHOTS");
        assumeTrue(dir != null);
        out = new File(dir);
        out.mkdirs();
    }

    @Test
    public void dark() throws IOException {
        RuntimeEnvironment.setQualifiers("+night");
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        renderAll("dark");
    }

    @Test
    public void light() throws IOException {
        RuntimeEnvironment.setQualifiers("+notnight");
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
        renderAll("light");
    }

    /** A grid capped to the room beside its row, which scrolls and is cut below a row's icons. */
    @Test
    @Config(qualifiers = "w780dp-h360dp-xhdpi")
    public void capped() throws IOException {
        renderCapped("land");
    }

    @Test
    public void large_font() throws IOException {
        RuntimeEnvironment.setFontScale(2f);
        renderCapped("font200");
    }

    private void renderCapped(String name) throws IOException {
        RuntimeEnvironment.setQualifiers("+night");
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        Activity host = Robolectric.buildActivity(PickerRowTest.ThemedActivity.class).setup().get();
        FrameLayout root = new FrameLayout(host);
        View row = new View(host);
        row.setBackgroundColor(0x33888888);
        float d = host.getResources().getDisplayMetrics().density;
        FrameLayout.LayoutParams rowLp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, (int) (60 * d));
        rowLp.topMargin = (int) (40 * d);
        root.addView(row, rowLp);
        host.setContentView(root);
        ShadowLooper.idleMainLooper();
        popup(host, "dark_capped_" + name, row, new ActionPopup(host)
                .add(R.drawable.ic_action_info, R.string.info)
                .add(R.drawable.ic_action_list, R.string.blotter)
                .add(R.drawable.ic_action_edit, R.string.edit)
                .add(R.drawable.ic_action_add, R.string.transaction)
                .add(R.drawable.ic_action_transfer, R.string.transfer)
                .add(R.drawable.ic_action_tick, R.string.balance)
                .add(R.drawable.ic_action_flash, R.string.delete_old_transactions)
                .add(R.drawable.ic_action_lock_closed, R.string.close_account)
                .add(R.drawable.ic_action_trash, R.string.delete_account));
    }

    private void renderAll(String theme) throws IOException {
        Activity host = Robolectric.buildActivity(PickerRowTest.ThemedActivity.class).setup().get();
        // a list row near the top and a button in the bottom bar, as anchors
        FrameLayout root = new FrameLayout(host);
        View row = new View(host);
        row.setBackgroundColor(0x33888888);
        float d = host.getResources().getDisplayMetrics().density;
        FrameLayout.LayoutParams rowLp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, (int) (80 * d));
        rowLp.topMargin = (int) (60 * d);
        root.addView(row, rowLp);
        View button = new View(host);
        button.setBackgroundColor(0x33888888);
        FrameLayout.LayoutParams buttonLp = new FrameLayout.LayoutParams((int) (56 * d), (int) (56 * d));
        buttonLp.gravity = android.view.Gravity.BOTTOM | android.view.Gravity.START;
        root.addView(button, buttonLp);
        host.setContentView(root);
        ShadowLooper.idleMainLooper();
        popup(host, theme + "_popup_account", row, new ActionPopup(host)
                .add(R.drawable.ic_action_info, R.string.info)
                .add(R.drawable.ic_action_list, R.string.blotter)
                .add(R.drawable.ic_action_edit, R.string.edit)
                .add(R.drawable.ic_action_add, R.string.transaction)
                .add(R.drawable.ic_action_transfer, R.string.transfer)
                .add(R.drawable.ic_action_tick, R.string.balance)
                .add(R.drawable.ic_action_flash, R.string.delete_old_transactions)
                .add(R.drawable.ic_action_lock_closed, R.string.close_account)
                .add(R.drawable.ic_action_trash, R.string.delete_account));
        popup(host, theme + "_popup_transaction", row, new ActionPopup(host)
                .add(R.drawable.ic_action_info, R.string.info)
                .add(R.drawable.ic_action_edit, R.string.edit)
                .add(R.drawable.ic_action_trash, R.string.delete)
                .add(R.drawable.ic_action_copy, R.string.duplicate)
                .add(R.drawable.ic_action_tick, R.string.unreconcile)
                .add(R.drawable.ic_action_double_tick, R.string.reconcile));
        popup(host, theme + "_popup_add", button, new ActionPopup(host)
                .add(R.drawable.ic_action_add, R.string.transaction)
                .add(R.drawable.ic_action_transfer, R.string.transfer)
                .add(R.drawable.ic_action_template, R.string.template));
        popup(host, theme + "_popup_unsplit", row, new ActionPopup(host)
                .add(R.drawable.ic_action_add, R.string.transaction)
                .add(R.drawable.ic_action_transfer, R.string.transfer)
                .add(R.drawable.ic_action_money, R.string.unsplit_adjust_amount)
                .add(R.drawable.ic_action_split_evenly, R.string.unsplit_adjust_evenly)
                .add(R.drawable.ic_action_add_to_last, R.string.unsplit_adjust_last));

        Activity pie = Robolectric.buildActivity(PieChartActivity.class, PieChartActivity.intent(
                ApplicationProvider.getApplicationContext(), "By Category", "Dec 1, 2026 – Dec 31, 2026", 0,
                new String[]{"Salary", "Groceries", "Rent", "Transport", "Restaurants", "Utilities", "Interest", "Gifts"},
                new long[]{520000, -64000, -180000, -21000, -33000, -18500, 1200, -9000}, false)).setup().get();
        save(pie.getWindow().getDecorView(), theme + "_pie");
        pie.findViewById(R.id.income).performClick();
        ShadowLooper.idleMainLooper();
        save(pie.getWindow().getDecorView(), theme + "_pie_income");
        Activity few = Robolectric.buildActivity(PieChartActivity.class, PieChartActivity.intent(
                ApplicationProvider.getApplicationContext(),
                new String[]{"Salary", "Rent", "Groceries", "Restaurants", "Transport"},
                new long[]{300000, -120000, -64000, -33000, -21000})).setup().get();
        save(few.getWindow().getDecorView(), theme + "_pie_five");
        Activity empty = Robolectric.buildActivity(PieChartActivity.class, PieChartActivity.intent(
                ApplicationProvider.getApplicationContext(), new String[0], new long[0])).setup().get();
        save(empty.getWindow().getDecorView(), theme + "_pie_empty");
    }

    private void popup(Activity host, String name, View anchor, ActionPopup popup) throws IOException {
        popup.show(anchor);
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS);
        PopupWindow window = popup.getPopup();
        View popupRoot = window.getContentView().getRootView();
        WindowManager.LayoutParams lp = (WindowManager.LayoutParams) popupRoot.getLayoutParams();
        popupRoot.measure(View.MeasureSpec.makeMeasureSpec(window.getWidth(), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(window.getHeight(), View.MeasureSpec.EXACTLY));
        popupRoot.layout(0, 0, window.getWidth(), window.getHeight());
        View hostView = host.getWindow().getDecorView();
        Bitmap b = Bitmap.createBitmap(hostView.getWidth(), hostView.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        hostView.draw(c);
        c.save();
        c.translate(lp.x, lp.y);
        popupRoot.draw(c);
        c.restore();
        write(b, name);
        window.dismiss();
        ShadowLooper.idleMainLooper();
    }

    private void save(View v, String name) throws IOException {
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        write(b, name);
    }

    private void write(Bitmap b, String name) throws IOException {
        try (FileOutputStream fos = new FileOutputStream(new File(out, name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, fos);
        }
    }

}
