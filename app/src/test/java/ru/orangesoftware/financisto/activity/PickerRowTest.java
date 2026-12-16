package ru.orangesoftware.financisto.activity;

import android.app.Dialog;
import android.graphics.Paint;
import android.os.Bundle;
import android.text.Spanned;
import android.text.style.ImageSpan;
import android.view.View;
import android.widget.AbsListView;
import android.widget.CheckedTextView;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ListAdapter;
import android.widget.ListView;

import androidx.appcompat.app.AppCompatActivity;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

import java.util.Arrays;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.icons.EntityIcon;
import ru.orangesoftware.financisto.icons.IconColor;
import ru.orangesoftware.financisto.icons.IconPicker;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.model.Project;
import ru.orangesoftware.financisto.model.TransactionStatus;
import ru.orangesoftware.financisto.utils.EnumUtils;
import ru.orangesoftware.financisto.utils.TransactionUtils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Picker dialogs show a radio button on each row, so the current choice is visible. The rows used to borrow
 * the spinner dropdown row, which only drew a radio under the old platform theme.
 */
@RunWith(RobolectricTestRunner.class)
public class PickerRowTest {

    public static class ThemedActivity extends AppCompatActivity {
        @Override
        protected void onCreate(Bundle savedInstanceState) {
            setTheme(R.style.AppTheme);
            super.onCreate(savedInstanceState);
        }
    }

    private AppCompatActivity activity;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(ThemedActivity.class).setup().get();
    }

    @Test
    public void project_picker_keeps_radio_and_clears_icon_on_no_project() {
        Project project = new Project();
        project.id = 1;
        project.title = "Project A";
        project.iconStyle = "flight:orange";
        ListAdapter adapter = TransactionUtils.createProjectAdapter(activity, Arrays.asList(project, Project.noProject()));
        ListView parent = new ListView(activity);
        CheckedTextView row = (CheckedTextView) adapter.getView(0, null, parent);
        assertNotNull(row.getCompoundDrawablesRelative()[0]);
        Spanned text = (Spanned) row.getText();
        assertEquals(1, text.getSpans(0, text.length(), ImageSpan.class).length);
        row = (CheckedTextView) adapter.getView(1, row, parent);
        assertEquals(Project.noProject().title, row.getText().toString());
        assertNotNull(row.getCompoundDrawablesRelative()[0]);
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-mdpi")
    public void icon_palette_fits_narrow_screens_and_saves_selected_color() {
        LinearLayout layout = new LinearLayout(activity);
        activity.setContentView(layout);
        IconPicker picker = new IconPicker(layout, new EditText(activity), "wallet:blue", null,
                () -> EntityIcon.DEFAULT_CATEGORY);
        layout.getChildAt(0).performClick();
        Dialog dialog = ShadowDialog.getLatestDialog();
        GridLayout colors = dialog.findViewById(R.id.colors);
        colors.measure(View.MeasureSpec.makeMeasureSpec(288, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        colors.layout(0, 0, colors.getMeasuredWidth(), colors.getMeasuredHeight());
        assertEquals(IconColor.values().length, colors.getChildCount());
        for (IconColor color : IconColor.values()) {
            View swatch = colors.findViewWithTag(color);
            assertTrue(swatch.getWidth() >= 48 && swatch.getHeight() >= 48);
            assertEquals(activity.getString(color.label), swatch.getContentDescription());
            swatch.performClick();
            assertTrue(swatch.isSelected());
        }
        colors.findViewWithTag(IconColor.MAGENTA).performClick();
        dialog.findViewById(R.id.done).performClick();
        assertEquals("wallet:magenta", picker.choice());
    }

    private static Account account(long id, String title, String type) {
        Account a = new Account();
        a.id = id;
        a.title = title;
        a.type = type;
        return a;
    }

    @Test
    public void account_picker_rows_have_a_radio() {
        ListAdapter adapter = TransactionUtils.createAccountAdapter(activity,
                Arrays.asList(account(1, "Bank", "BANK"), account(2, "Cash", "CASH")));
        // an icon, a space and the title
        assertRadioRows(adapter, "\uFFFC\u2002Bank", "\uFFFC\u2002Cash");
        assertEquals("the item id is the account's", 2, adapter.getItemId(1));
    }

    @Test
    public void account_icon_precedes_title_and_preserves_the_radio() {
        ListAdapter adapter = TransactionUtils.createAccountAdapter(activity,
                Arrays.asList(account(1, "Account A", "ELECTRONIC")));
        CheckedTextView row = (CheckedTextView) adapter.getView(0, null, new ListView(activity));
        Spanned label = (Spanned) row.getText();
        ImageSpan[] icons = label.getSpans(0, 1, ImageSpan.class);
        assertEquals(1, icons.length);
        Paint paint = row.getPaint();
        Paint.FontMetricsInt font = paint.getFontMetricsInt();
        Paint.FontMetricsInt span = new Paint.FontMetricsInt();
        icons[0].getSize(paint, label, 0, 1, span);
        assertTrue(span.descent - span.ascent >= icons[0].getDrawable().getBounds().height());
        assertEquals("Icon and label share a vertical center",
                (font.ascent + font.descent) / 2f, (span.ascent + span.descent) / 2f, 0.5f);
        assertTrue(label.toString().endsWith("Account A"));
        assertNotNull(row.getCompoundDrawablesRelative()[0]);
    }

    @Test
    public void currency_picker_rows_have_a_radio() {
        Currency usd = new Currency();
        usd.id = 1;
        usd.name = "USD";
        usd.title = "US Dollar";
        Currency eur = new Currency();
        eur.id = 2;
        eur.name = "EUR";
        eur.title = "Euro";
        ListAdapter adapter = TransactionUtils.createCurrencyAdapter(activity, Arrays.asList(usd, eur));
        assertRadioRows(adapter, usd.toString(), eur.toString());
    }

    @Test
    public void status_picker_rows_have_a_radio() {
        ListAdapter adapter = EnumUtils.createDropDownAdapter(activity, TransactionStatus.values());
        assertEquals(TransactionStatus.values().length, adapter.getCount());
        assertRadioRows(adapter, activity.getString(TransactionStatus.values()[0].getTitleId()),
                activity.getString(TransactionStatus.values()[1].getTitleId()));
    }

    /** Lays the adapter out as the single-choice dialog does, with the second row chosen. */
    private void assertRadioRows(ListAdapter adapter, String first, String second) {
        ListView list = new ListView(activity);
        list.setChoiceMode(AbsListView.CHOICE_MODE_SINGLE);
        list.setAdapter(adapter);
        list.setItemChecked(1, true);
        list.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY));
        list.layout(0, 0, 1080, 2000);

        CheckedTextView row0 = (CheckedTextView) list.getChildAt(0);
        CheckedTextView row1 = (CheckedTextView) list.getChildAt(1);
        assertEquals(first, row0.getText().toString());
        assertEquals(second, row1.getText().toString());
        assertNotNull("radio drawn at the start of the row", row0.getCompoundDrawablesRelative()[0]);
        assertFalse(row0.isChecked());
        assertTrue("the current choice is checked", row1.isChecked());
    }

}
