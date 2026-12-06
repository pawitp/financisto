package ru.orangesoftware.financisto.screenshots;

import android.app.Activity;
import android.app.Dialog;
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
import ru.orangesoftware.financisto.view.ActionSheet;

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

    private void renderAll(String theme) throws IOException {
        Activity host = Robolectric.buildActivity(PickerRowTest.ThemedActivity.class).setup().get();
        sheet(host, theme + "_sheet_account", new ActionSheet(host).setTitle("Credit card")
                .add(R.drawable.ic_action_info, R.string.info)
                .add(R.drawable.ic_action_list, R.string.blotter)
                .add(R.drawable.ic_action_edit, R.string.edit)
                .add(R.drawable.ic_action_add, R.string.transaction)
                .add(R.drawable.ic_action_transfer, R.string.transfer)
                .add(R.drawable.ic_action_tick, R.string.balance)
                .add(R.drawable.ic_action_lock_closed, R.string.close_account)
                .addDestructive(R.drawable.ic_action_flash, R.string.delete_old_transactions)
                .addDestructive(R.drawable.ic_action_trash, R.string.delete_account));
        sheet(host, theme + "_sheet_transaction", new ActionSheet(host).setTitle("Groceries \u00b7 \u221245.20 \u20ac")
                .add(R.drawable.ic_action_info, R.string.info)
                .add(R.drawable.ic_action_edit, R.string.edit)
                .add(R.drawable.ic_action_copy, R.string.duplicate)
                .add(R.drawable.ic_action_tick, R.string.unreconcile)
                .add(R.drawable.ic_action_double_tick, R.string.reconcile)
                .addDestructive(R.drawable.ic_action_trash, R.string.delete));
        sheet(host, theme + "_sheet_add", new ActionSheet(host)
                .add(R.drawable.ic_action_add, R.string.transaction)
                .add(R.drawable.ic_action_transfer, R.string.transfer)
                .add(R.drawable.ic_action_template, R.string.template));
        sheet(host, theme + "_sheet_unsplit", new ActionSheet(host).setTitle(
                        host.getString(R.string.unsplit_amount) + ": \u221212.50 \u20ac")
                .add(R.drawable.ic_action_add, R.string.transaction)
                .add(R.drawable.ic_action_transfer, R.string.transfer)
                .add(R.drawable.ic_action_money, R.string.unsplit_adjust_amount)
                .add(R.drawable.ic_action_list, R.string.unsplit_adjust_evenly)
                .add(R.drawable.ic_action_arrow_left_bottom, R.string.unsplit_adjust_last));
        Activity pie = Robolectric.buildActivity(PieChartActivity.class, PieChartActivity.intent(
                ApplicationProvider.getApplicationContext(),
                new String[]{"Salary", "Groceries", "Rent", "Transport", "Restaurants", "Utilities", "Interest", "Gifts"},
                new long[]{520000, -64000, -180000, -21000, -33000, -18500, 1200, -9000})).setup().get();
        save(pie.getWindow().getDecorView(), theme + "_pie");
        Activity few = Robolectric.buildActivity(PieChartActivity.class, PieChartActivity.intent(
                ApplicationProvider.getApplicationContext(),
                new String[]{"Salary", "Rent", "Groceries", "Restaurants", "Transport"},
                new long[]{300000, -120000, -64000, -33000, -21000})).setup().get();
        save(few.getWindow().getDecorView(), theme + "_pie_five");
        Activity empty = Robolectric.buildActivity(PieChartActivity.class, PieChartActivity.intent(
                ApplicationProvider.getApplicationContext(), new String[0], new long[0])).setup().get();
        save(empty.getWindow().getDecorView(), theme + "_pie_empty");
    }

    private void sheet(Activity host, String name, ActionSheet sheet) throws IOException {
        sheet.show();
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS);
        Dialog d = sheet.getDialog();
        View hostView = host.getWindow().getDecorView();
        View sheetView = d.getWindow().getDecorView();
        int w = hostView.getWidth(), h = hostView.getHeight();
        sheetView.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        sheetView.layout(0, 0, w, h);
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        hostView.draw(c);
        c.drawColor(0x52000000); // the modal scrim
        sheetView.draw(c);
        write(b, name);
        d.dismiss();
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
