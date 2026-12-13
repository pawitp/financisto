package ru.orangesoftware.financisto.utils;

import ru.orangesoftware.financisto.icons.EntityIcon;

import ru.orangesoftware.financisto.R;
import android.content.Context;
import android.database.Cursor;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ListAdapter;
import android.widget.TextView;
import android.widget.SimpleCursorAdapter;

import androidx.annotation.NonNull;

import java.util.List;

import ru.orangesoftware.financisto.adapter.MyEntityAdapter;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.db.DatabaseHelper.AccountColumns;
import ru.orangesoftware.financisto.db.MyEntityManager;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.model.MyEntity;
import ru.orangesoftware.financisto.model.MyLocation;
import ru.orangesoftware.financisto.model.Project;

public class TransactionUtils {

	public static ListAdapter createAccountAdapter(Context context, Cursor accountCursor) {
		SimpleCursorAdapter adapter = new SimpleCursorAdapter(context, R.layout.select_dialog_singlechoice_item, accountCursor,
				new String[]{"e_"+AccountColumns.TITLE}, new int[]{android.R.id.text1}, 0);
        adapter.setViewBinder((view, cursor, column) -> {
            int type = cursor.getColumnIndex("e_type");
            int style = cursor.getColumnIndex("e_icon_style");
            EntityIcon icon = type < 0 ? null : EntityIcon.resolve(style < 0 ? null : cursor.getString(style),
                    EntityIcon.accountDefault(cursor.getString(type)));
            ((TextView) view).setText(EntityIcon.label(context, icon, cursor.getString(column)));
            return true;
        });
        return adapter;
	}

	public static SimpleCursorAdapter createCurrencyAdapter(Context context, Cursor currencyCursor) {
		return new SimpleCursorAdapter(context, R.layout.select_dialog_singlechoice_item, currencyCursor, 
				new String[]{"e_name"}, new int[]{android.R.id.text1}, 0);		
	}

	public static ListAdapter createProjectAdapter(Context context, List<Project> projects) {
		return new ProjectAdapter(context, R.layout.select_dialog_singlechoice_item, projects);
	}

    public static ListAdapter createCurrencyAdapter(Context context, List<Currency> currencies) {
        return new MyEntityAdapter<>(context, R.layout.select_dialog_singlechoice_item, android.R.id.text1, currencies);
    }

    public static SimpleCursorAdapter createCategoryFilterAdapter(Context context, final DatabaseAdapter db) {
        return new FilterSimpleCursorAdapter<DatabaseAdapter, MyLocation>(context, db, MyLocation.class, "title"){
            @Override
            Cursor getAllRows() {
                return db.getCategories(false);
            }

            @Override
            Cursor filterRows(CharSequence constraint) {
                return db.filterCategories(constraint);
            }
        };
    }

    static class FilterSimpleCursorAdapter<T extends MyEntityManager, E extends MyEntity> extends SimpleCursorAdapter {
        private final T db;
        private final String filterColumn;
        private final Class<E> entityClass;


        FilterSimpleCursorAdapter(Context context, final T db, Class<E> entityClass) {
            this(context, db, entityClass, "e_title");
        }
        
        FilterSimpleCursorAdapter(Context context, final T db, Class<E> entityClass, String filterColumn) {
            super(context, android.R.layout.simple_dropdown_item_1line, null, new String[]{filterColumn}, new int[]{android.R.id.text1}, 0);
            this.db = db;
            this.filterColumn = filterColumn;
            this.entityClass = entityClass;
        }

        @Override
        public CharSequence convertToString(Cursor cursor) {
            return cursor.getString(cursor.getColumnIndex(filterColumn));
        }

        @Override
        public Cursor runQueryOnBackgroundThread(CharSequence constraint) {
            if (constraint == null || StringUtil.isEmpty(constraint.toString())) {
                return getAllRows();
            } else {
                return filterRows(constraint);
            }
        }

        Cursor filterRows(CharSequence constraint) {
            return db.filterActiveEntities(entityClass, constraint.toString());
        }

        Cursor getAllRows() {
            return db.filterActiveEntities(entityClass, null);
        }
    }

    public static ProjectAdapter projectFilterAdapter(Context context, MyEntityManager em) {
        return new ProjectAdapter(context, android.R.layout.simple_dropdown_item_1line, em.getAllActiveProjectsList());
    }

    public static class ProjectAdapter extends MyEntityAdapter<Project> {
        ProjectAdapter(Context context, int resource, List<Project> projects) {
            super(context, resource, android.R.id.text1, projects);
        }

        @NonNull
        @Override
        public View getView(int position, View convertView, @NonNull ViewGroup parent) {
            View row = super.getView(position, convertView, parent);
            TextView title = row.findViewById(android.R.id.text1);
            title.setText(EntityIcon.label(getContext(), EntityIcon.project(getItem(position)), title.getText()));
            return row;
        }
    }
}
