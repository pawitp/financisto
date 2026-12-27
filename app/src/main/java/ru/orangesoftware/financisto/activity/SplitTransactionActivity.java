package ru.orangesoftware.financisto.activity;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.model.Category;
import ru.orangesoftware.financisto.widget.RateLayoutView;


import ru.orangesoftware.financisto.icons.EntityIcon;

public class SplitTransactionActivity extends AbstractSplitActivity implements CategorySelector.CategorySelectorListener {

    private EditorChoices choices;
    RateLayoutView rateView;

    private CategorySelector<SplitTransactionActivity> categorySelector;

    public SplitTransactionActivity() {
        super(R.layout.split_fixed);
    }

    @Override
    protected void createAmountUI(LinearLayout amounts) {
        rateView = new RateLayoutView(this, x, amounts);
        rateView.createTransactionUI();
        rateView.setAmountFromChangeListener((oldAmount, newAmount) -> setUnsplitAmount(split.unsplitAmount - newAmount));
    }

    @Override
    protected void createChoicesUI(LinearLayout layout) {
        categorySelector.setEmptyResId(R.string.no_category);
        categorySelector.createDummyNode();
        choices = new EditorChoices(layout, R.string.category, R.id.category, 2, 4, item -> {
            if (item.id == categorySelector.getSelectedCategoryId()) categorySelector.clearCategory();
            else categorySelector.selectCategory(item.id);
        });
        choices.offerCreate(R.string.new_category, () -> categorySelector.onClick(R.id.category_add));
        refreshChoices();
    }

    private void refreshChoices() {
        choices.populate(db.getCategoriesList(false), usage.categories,
                c -> categorySelector.iconFor(c.id, EntityIcon.DEFAULT_CATEGORY));
        choices.select(categorySelector.getSelectedCategoryId());
    }

    @Override
    protected RateLayoutView amounts() {
        return rateView;
    }

    @Override
    protected void fetchData() {
        categorySelector = new CategorySelector<>(this, db, x);
        categorySelector.setListener(this);
        categorySelector.doNotShowSplitCategory();
        categorySelector.fetchCategories(false);
    }

    @Override
    protected void updateUI() {
        super.updateUI();
        categorySelector.selectCategory(split.categoryId);
        setAmount(split.fromAmount);
    }

    private static final String SPLIT_INCOME = "split_income";

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(SPLIT_INCOME, !rateView.isExpense());
    }

    @Override
    protected void onRestoreInstanceState(Bundle savedInstanceState) {
        super.onRestoreInstanceState(savedInstanceState);
        // A zero amount has no sign, so the saved split does not carry the direction.
        if (split.fromAmount == 0) {
            if (savedInstanceState.getBoolean(SPLIT_INCOME)) rateView.setIncome();
            else rateView.setExpense();
        }
    }

    @Override
    protected void readUI() {
        super.readUI();
        split.fromAmount = rateView.getFromAmount();
    }

    @Override
    protected boolean updateFromUI() {
        return checkSelectedCategory(categorySelector.getSelectedCategoryId()) && super.updateFromUI();
    }

    @Override
    public void onCategorySelected(Category category, boolean selectLast) {
        choices.select(category.id);
        if (category.isIncome()) {
            rateView.setIncome();
        } else if (category.id > 0) {
            rateView.setExpense();
        }
        split.categoryId = category.id;
    }

    private void setAmount(long amount) {
        rateView.selectSameCurrency(getCurrency());
        rateView.setFromAmount(amount);
    }

    @Override
    protected void onClick(View v, int id) {
        super.onClick(v, id);
        categorySelector.onClick(id);
    }

    @Override
    public void onSelectedId(int id, long selectedId) {
        super.onSelectedId(id, selectedId);
        categorySelector.onSelectedId(id, selectedId);
    }

    @Override
    protected void onResult(int requestCode, int resultCode, Intent data) {
        super.onResult(requestCode, resultCode, data);
        categorySelector.onResult(requestCode, resultCode, data);
        if (requestCode == R.id.category_add && resultCode == RESULT_OK) refreshChoices();
    }


    @Override
    protected void onDestroy() {
        if (categorySelector != null) categorySelector.onDestroy();
        super.onDestroy();
    }
}
