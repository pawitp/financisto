/*
 * Copyright (c) 2012 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 */

package ru.orangesoftware.financisto.activity;

import ru.orangesoftware.financisto.icons.EntityIcon;

import android.app.Activity;
import android.util.LongSparseArray;
import ru.orangesoftware.financisto.adapter.CategoryFilterAdapter;
import ru.orangesoftware.financisto.adapter.CategoryListAdapter;
import android.content.Intent;
import android.text.InputType;
import android.view.View;
import android.widget.*;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.db.DatabaseHelper;
import ru.orangesoftware.financisto.model.*;
import ru.orangesoftware.financisto.utils.ArrUtils;
import ru.orangesoftware.financisto.utils.Utils;

import java.util.*;

import static java.util.Objects.requireNonNull;
import static ru.orangesoftware.financisto.model.Category.NO_CATEGORY_ID;

public class CategorySelector<A extends AbstractActivity> {

    private final A activity;
    private final DatabaseAdapter db;
    private final ActivityLayout x;

    private ActivityLayout.FilterNode filterNode;
    private TextView categoryText;
    private AutoCompleteTextView autoCompleteTextView;
    private CategoryFilterAdapter autoCompleteAdapter;
    private final List<Category> categoryList = new ArrayList<>();
    private CategoryListAdapter categoryAdapter;
    private boolean fetchAll;

    private long selectedCategoryId = NO_CATEGORY_ID;
    private CategorySelectorListener listener;
    private boolean showSplitCategory = true;
    private boolean multiSelect, useMultiChoicePlainSelector;
    private final long excludingSubTreeId;
    private List<Category> categories = Collections.emptyList();
    private int emptyResId;

    private boolean initAutocomplete = true;

    public CategorySelector(A activity, DatabaseAdapter db, ActivityLayout x) {
        this(activity, db, x, -1);
    }

    public CategorySelector(A activity, DatabaseAdapter db, ActivityLayout x, long exclSubTreeId) {
        this.activity = activity;
        this.db = db;
        this.x = x;
        this.excludingSubTreeId = exclSubTreeId;
    }


    public void setListener(CategorySelectorListener listener) {
        this.listener = listener;
    }

    public void doNotShowSplitCategory() {
        this.showSplitCategory = false;
    }

    public void initMultiSelect() {
        this.multiSelect = true;
        EntityIcon.loadCategories(db, icons);
        this.categories = db.getCategoriesList(true);
        this.doNotShowSplitCategory();

    }

    public void setUseMultiChoicePlainSelector() {
        this.useMultiChoicePlainSelector = true;
    }

    public void setEmptyResId(int emptyResId) {
        this.emptyResId = emptyResId;
    }

    public List<Category> getCategories() {
        return categories;
    }

    public String getCheckedTitles() {
        return MyEntitySelector.getCheckedTitles(categories);
    }

    public String getCheckedIdsAsStr() {
        return MyEntitySelector.getCheckedIdsAsStr(categories);
    }

    public String[] getCheckedCategoryLeafs() {
        LinkedList<String> res = new LinkedList<>();
        for (Category c : categories) {
            if (c.checked) {
                if (c.id == NO_CATEGORY_ID) { // special case as it must include only itself
                    res.add("0");
                    res.add("0");
                } else {
                    res.add(String.valueOf(c.left));
                    res.add(String.valueOf(c.right));
                }
            }
        }
        return ArrUtils.strListToArr(res);
    }

    private final LongSparseArray<EntityIcon> icons = new LongSparseArray<>();

    EntityIcon iconFor(long categoryId, EntityIcon fallback) {
        return icons.get(categoryId, fallback);
    }

    public void fetchCategories(boolean fetchAll) {
        if (!multiSelect) {
            this.fetchAll = fetchAll;
            categoryList.clear();
            categoryList.addAll(queryCategories());
            EntityIcon.loadCategories(db, icons);
            categoryAdapter = new CategoryListAdapter(
                    activity, R.layout.select_dialog_singlechoice_item, categoryList, icons);
        }
    }

    private List<Category> queryCategories() {
        if (fetchAll) {
            return db.getAllCategoriesList();
        } else if (excludingSubTreeId > 0) {
            return db.getCategoriesWithoutSubtreeAsList(excludingSubTreeId);
        } else {
            return db.getCategoriesList(true);
        }
    }

    public TextView createNode(LinearLayout layout, SelectorType type) {
        switch (type) {
            case TRANSACTION: {
                if (emptyResId <= 0) setEmptyResId(R.string.no_category);
                filterNode = x.addCategoryNodeForTransaction(layout, emptyResId);
                break;
            }
            case PARENT:
            case SPLIT:
            case TRANSFER: {
                if (emptyResId <= 0) setEmptyResId(R.string.no_category);
                filterNode = x.addCategoryNodeForTransfer(layout, emptyResId);
                break;
            }
            case FILTER: {
                if (emptyResId <= 0) setEmptyResId(R.string.no_filter);
                filterNode = x.addCategoryNodeForFilter(layout, emptyResId);
                break;
            }
            default:
                throw new IllegalArgumentException("unknown type: " + type);
        }
        categoryText = filterNode.textView;
        autoCompleteTextView = filterNode.autoCompleteTextView;
        return categoryText;
    }

    private void initAutoCompleteFilter() {
        if (initAutocomplete) {
            autoCompleteAdapter = new CategoryFilterAdapter(activity, db.getCategoriesList(false), icons);
            autoCompleteTextView.setInputType(InputType.TYPE_CLASS_TEXT
                    | InputType.TYPE_TEXT_FLAG_CAP_WORDS
                    | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                    | InputType.TYPE_TEXT_VARIATION_FILTER);
            autoCompleteTextView.setThreshold(1);
            autoCompleteTextView.setOnFocusChangeListener((view, hasFocus) -> {
                if (hasFocus) {
                    autoCompleteTextView.setAdapter(requireNonNull(autoCompleteAdapter));
                    autoCompleteTextView.selectAll();
                }
            });
            autoCompleteTextView.setOnItemClickListener((parent, view, position, id) -> {
                activity.onSelectedId(R.id.category, id);
            });
            initAutocomplete = false;
        }
    }

    public void createDummyNode() {
        categoryText = new EditText(activity);
    }

    public void onClick(int id) {
        if (id == R.id.category) {
            if (isListPick()) {
                pickCategory();
            } else {
                showFilter();
            }
        } else if (id == R.id.category_show_list) {
            pickCategory();
        } else if (id == R.id.category_add) {
            addCategory();
        } else if (id == R.id.category_split) {
            selectCategory(Category.SPLIT_CATEGORY_ID);
        } else if (id == R.id.category_clear) {
            clearCategory();
        } else if (id == R.id.category_show_filter) {
            showFilter();
        } else if (id == R.id.category_close_filter) {
            filterNode.hideFilter();
        }
    }

    private void showFilter() {
        initAutoCompleteFilter();
        filterNode.showFilter();
    }

    private boolean isListPick() {
        return true;
    }

    private void addCategory() {
        Intent intent = new Intent(activity, CategoryActivity.class);
        activity.startForResult(intent, R.id.category_add);
    }

    private void pickCategory() {
        if (isMultiSelect()) {
            x.selectMultiChoice(activity, R.id.category, R.string.categories, categories,
                    item -> EntityIcon.label(activity, icons.get(item.getId()), item.getTitle()));
        } else if (activity instanceof AbstractTransactionActivity || activity instanceof AbstractSplitActivity
                || !CategorySelectorFragment.pickCategory(activity, multiSelect, selectedCategoryId, excludingSubTreeId, showSplitCategory)) {
            x.selectItemId(activity, R.id.category, R.string.category, categoryAdapter,
                    MyEntity.indexOf(categoryList, selectedCategoryId));

        }
    }

    void clearCategory() {
        categoryText.setText(emptyResId);
        EntityIcon.bind(categoryText, null);
        selectedCategoryId = NO_CATEGORY_ID;
        for (MyEntity e : categories) e.setChecked(false);
        showHideMinusBtn(false);
        if (listener != null) listener.onCategorySelected(Category.noCategory(), false);
    }

    public void onSelectedId(int id, long selectedId) {
        onSelectedId(id, selectedId, true);
    }

    public void onSelectedId(int id, long selectedId, boolean selectLast) {
        if (id == R.id.category) {
            selectCategory(selectedId, selectLast);
        }
    }

    public void onSelected(int id, List<? extends MultiChoiceItem> ignore) {
        if (id == R.id.category) fillCategoryInUI();
    }

    public void fillCategoryInUI() {
        String selected = getCheckedTitles();
        if (Utils.isEmpty(selected)) {
            clearCategory();
        } else {
            categoryText.setText(selected);
            Category single = null;
            for (Category c : categories) {
                if (!c.checked) continue;
                if (single != null) {
                    single = null;
                    break;
                }
                single = c;
            }
            EntityIcon.bind(categoryText, single == null ? null : icons.get(single.id));
            showHideMinusBtn(true);
        }
        if (filterNode != null) {
            filterNode.hideFilter();
        }
    }

    public long getSelectedCategoryId() {
        return selectedCategoryId;
    }

    public void selectCategory(long categoryId) {
        selectCategory(categoryId, true);
    }

    public void selectCategory(long categoryId, boolean selectLast) {
        if (multiSelect) {
            updateCheckedEntities("" + categoryId);
            selectedCategoryId = categoryId;
            fillCategoryInUI();
            if (listener != null) listener.onCategorySelected(null, false);
        } else {
            if (selectedCategoryId != categoryId) {
                Category category = db.getCategoryWithParent(categoryId);
                if (category != null) {
                    categoryText.setText(Category.getTitle(category.title, category.level));
                    EntityIcon.bind(categoryText, icons.get(categoryId));
                    showHideMinusBtn(true);
                }
                selectedCategoryId = categoryId;
                if (listener != null) listener.onCategorySelected(category, selectLast);
            }
            if (filterNode != null) {
                filterNode.hideFilter();
            }
        }
    }

    public void updateCheckedEntities(String checkedCommaIds) {
        MyEntitySelector.updateCheckedEntities(this.categories, checkedCommaIds);
    }

    public void updateCheckedEntities(String[] checkedIds) {
        MyEntitySelector.updateCheckedEntities(this.categories, checkedIds);
    }

    public void updateCheckedEntities(List<Long> checkedIds) {
        for (Long id : checkedIds) {
            for (MyEntity e : categories) {
                if (e.id == id) {
                    e.checked = true;
                    break;
                }
            }
        }
    }

    private void showHideMinusBtn(boolean show) {
        ImageView minusBtn = (ImageView) categoryText.getTag(R.id.bMinus);
        if (minusBtn != null) minusBtn.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    void refreshCategories() {
        EntityIcon.loadCategories(db, icons);
        if (categoryAdapter != null) {
            List<Category> categories = queryCategories();
            categoryAdapter.setNotifyOnChange(false);
            categoryAdapter.clear();
            categoryAdapter.addAll(categories);
            categoryAdapter.notifyDataSetChanged();
        }
        if (autoCompleteAdapter != null) {
            autoCompleteAdapter.setCategories(db.getCategoriesList(false));
        }
    }

    public void onResult(int requestCode, int resultCode, Intent data) {
        if (resultCode == Activity.RESULT_OK) {
            if (requestCode == R.id.category_add) {
                refreshCategories();
                long categoryId = data.getLongExtra(DatabaseHelper.CategoryColumns._id.name(), -1);
                if (categoryId != -1) {
                    selectCategory(categoryId);
                }
            } else if (requestCode == R.id.category_pick) {
                long categoryId = data.getLongExtra(CategorySelectorFragment.SELECTED_CATEGORY_ID, 0);
                selectCategory(categoryId);
            }
        }
    }

    public boolean isSplitCategorySelected() {
        return Category.isSplit(selectedCategoryId);
    }

    // todo.mb: it seems not much sense in it, better do it in single place - activity.onSelectedId
    public interface CategorySelectorListener {
        void onCategorySelected(Category category, boolean selectLast);
    }

    public boolean isMultiSelect() {
        return multiSelect || useMultiChoicePlainSelector;
    }

    public void onDestroy() {
        autoCompleteAdapter = null;
    }

    public enum SelectorType {
        TRANSACTION, SPLIT, TRANSFER, FILTER, PARENT
    }
}
