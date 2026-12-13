package ru.orangesoftware.financisto.activity;

import ru.orangesoftware.financisto.icons.IconPicker;
import ru.orangesoftware.financisto.icons.EntityIcon;

import ru.orangesoftware.financisto.databinding.CategoryBinding;
import ru.orangesoftware.financisto.databinding.CategoryTitleBinding;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ToggleButton;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.db.DatabaseHelper.CategoryColumns;
import ru.orangesoftware.financisto.model.Category;

import static ru.orangesoftware.financisto.activity.CategorySelector.SelectorType.PARENT;
import static ru.orangesoftware.financisto.utils.Utils.checkEditText;
import static ru.orangesoftware.financisto.utils.Utils.text;

public class CategoryActivity extends AbstractActivity implements CategorySelector.CategorySelectorListener {

    private CategoryBinding binding;

    public static final String CATEGORY_ID_EXTRA = "categoryId";

    private ToggleButton incomeExpenseButton;

    private EditText categoryTitle;


    private IconPicker icons;
    private Category category = new Category(-1);

    private CategorySelector parentCatSelector;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = CategoryBinding.inflate(getLayoutInflater(), findViewById(android.R.id.content), false);
        setContentView(binding.getRoot());

        categoryTitle = new EditText(this);
        categoryTitle.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        categoryTitle.setSingleLine();

        Intent intent = getIntent();
        if (intent != null) {
            long id = intent.getLongExtra(CATEGORY_ID_EXTRA, -1);
            if (id != -1) {
                category = db.getCategoryWithParent(id);
            }
        }

        parentCatSelector = initParentCategorySelector();

        LinearLayout titleLayout = new LinearLayout(this);
        LayoutInflater layoutInflater = LayoutInflater.from(this);
        CategoryTitleBinding title = CategoryTitleBinding.inflate(layoutInflater, titleLayout);
        incomeExpenseButton = title.toggle;
        // The button shows only a minus or plus; screen readers say the type instead of "on"/"off".
        incomeExpenseButton.setOnCheckedChangeListener((button, isChecked) -> announceType(isChecked));
        announceType(incomeExpenseButton.isChecked());
        categoryTitle = title.primary;
        LinearLayout layout = binding.layout;
        x.addEditNode(layout, R.string.title, titleLayout);
        icons = new IconPicker(layout, categoryTitle, category.iconStyle, savedInstanceState,
                () -> parentCatSelector.iconFor(category.getParentId(),
                        EntityIcon.DEFAULT_CATEGORY));

        Button bOk = binding.buttons.bOK;
        bOk.setOnClickListener(view -> {
            if (checkEditText(categoryTitle, "title", true, 100)) {
                category.title = text(categoryTitle);
                category.iconStyle = icons.choice();
                setCategoryType(category);
                long id = db.insertOrUpdate(category);
                Intent data = new Intent();
                data.putExtra(CategoryColumns._id.name(), id);
                setResult(RESULT_OK, data);
                finish();
            }
        });

        Button bCancel = binding.buttons.bCancel;
        bCancel.setOnClickListener(view -> {
            setResult(RESULT_CANCELED, null);
            finish();
        });

        editCategory();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        icons.saveState(outState);
    }

    private CategorySelector initParentCategorySelector() {
        final CategorySelector res = new CategorySelector<>(this, db, x, category.id);
        LinearLayout layout = binding.layout;
        res.createNode(layout, PARENT);
        res.setListener(this);
        res.fetchCategories(false);
        res.doNotShowSplitCategory();
        return res;
    }

    private void setCategoryType(Category category) {
        if (category.getParentId() > 0) {
            category.copyTypeFromParent();
        } else {
            if (incomeExpenseButton.isChecked()) {
                category.makeThisCategoryIncome();
            } else {
                category.makeThisCategoryExpense();
            }
        }
    }

    private void announceType(boolean income) {
        incomeExpenseButton.setStateDescription(getString(income ? R.string.income : R.string.expense));
    }

    private void editCategory() {
        categoryTitle.setText(category.title);
        parentCatSelector.selectCategory(category.getParentId(), false);
    }

    private void updateIncomeExpenseType() {
        if (category.getParentId() > 0) {
            if (category.parent.isIncome()) {
                incomeExpenseButton.setChecked(true);
            } else {
                incomeExpenseButton.setChecked(false);
            }
            incomeExpenseButton.setEnabled(false);
        } else {
            incomeExpenseButton.setChecked(category.isIncome());
            incomeExpenseButton.setEnabled(true);
        }
    }

    @Override
    protected void onClick(final View v, final int id) {
        if (id == R.id.category || id == R.id.category_show_filter || id == R.id.category_close_filter || id == R.id.category_show_list) {
            parentCatSelector.onClick(R.id.category);
        }
    }

    @Override
    public void onSelectedId(int id, long selectedId) {
        if (id == R.id.category) {
            parentCatSelector.selectCategory(selectedId);
        }
    }

    private void selectParentCategory(Category c) {
        if (c != null) {
            category.parent = c;
        }
        updateIncomeExpenseType();
        if (icons != null) icons.refresh();
    }

    @Override
    protected void onResult(int requestCode, int resultCode, Intent data) {
        super.onResult(requestCode, resultCode, data);
        if (resultCode == RESULT_OK && requestCode == R.id.category_pick) {
            parentCatSelector.onResult(requestCode, resultCode, data);
        }
    }


    @Override
    public void onCategorySelected(Category parent, boolean selectLast) {
        if (parent.id != category.id) {
            selectParentCategory(parent);
        }
    }
}
