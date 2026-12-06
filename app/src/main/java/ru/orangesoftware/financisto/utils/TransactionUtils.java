package ru.orangesoftware.financisto.utils;

import ru.orangesoftware.financisto.R;
import android.content.Context;
import android.database.Cursor;
import android.widget.ArrayAdapter;
import android.widget.ListAdapter;
import android.widget.SimpleCursorAdapter;

import androidx.annotation.NonNull;

import java.util.List;

import ru.orangesoftware.financisto.adapter.CategoryListAdapter;
import ru.orangesoftware.financisto.adapter.MyEntityAdapter;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.db.DatabaseHelper.AccountColumns;
import ru.orangesoftware.financisto.db.MyEntityManager;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.model.MyEntity;
import ru.orangesoftware.financisto.model.MyLocation;
import ru.orangesoftware.financisto.model.Payee;
import ru.orangesoftware.financisto.model.Project;

public class TransactionUtils {

	public static ListAdapter createAccountAdapter(Context context, Cursor accountCursor) {
		return new SimpleCursorAdapter(context, R.layout.select_dialog_singlechoice_item, accountCursor, 
				new String[]{"e_"+AccountColumns.TITLE}, new int[]{android.R.id.text1}, 0);		
	}

    public static ListAdapter createAccountMultiChoiceAdapter(Context context, Cursor accountCursor) {
        return new SimpleCursorAdapter(context, android.R.layout.simple_list_item_multiple_choice, accountCursor,
                new String[]{"e_"+AccountColumns.TITLE}, new int[]{android.R.id.text1}, 0);
    }

	public static SimpleCursorAdapter createCurrencyAdapter(Context context, Cursor currencyCursor) {
		return new SimpleCursorAdapter(context, R.layout.select_dialog_singlechoice_item, currencyCursor, 
				new String[]{"e_name"}, new int[]{android.R.id.text1}, 0);		
	}

	public static ListAdapter createCategoryAdapter(DatabaseAdapter db, Context context, Cursor categoryCursor) {
		return new CategoryListAdapter(db, context, R.layout.select_dialog_singlechoice_item, categoryCursor);
	}

	public static ListAdapter createCategoryMultiChoiceAdapter(DatabaseAdapter db, Context context, Cursor categoryCursor) {
		return new CategoryListAdapter(db, context, android.R.layout.simple_list_item_multiple_choice, categoryCursor);
	}

	public static ListAdapter createProjectAdapter(Context context, List<Project> projects) {
		return new MyEntityAdapter<>(context, R.layout.select_dialog_singlechoice_item, android.R.id.text1, projects);
	}

    public static ListAdapter createPayeeAdapter(Context context, List<Payee> payees) {
        return new MyEntityAdapter<>(context, R.layout.select_dialog_singlechoice_item, android.R.id.text1, payees);
    }

    public static ListAdapter createCurrencyAdapter(Context context, List<Currency> currencies) {
        return new MyEntityAdapter<>(context, R.layout.select_dialog_singlechoice_item, android.R.id.text1, currencies);
    }

    public static SimpleCursorAdapter createPayeeAutoCompleteAdapter(Context context, final MyEntityManager db) {
        return new FilterSimpleCursorAdapter<MyEntityManager, Payee>(context, db, Payee.class) {
            @Override
            Cursor filterRows(CharSequence constraint) {
                return db.filterActiveEntities(Payee.class, constraint.toString());
            }

            @Override
            Cursor getAllRows() {
                return db.filterActiveEntities(Payee.class, null);
            }
        };
    }

    public static SimpleCursorAdapter createProjectAutoCompleteAdapter(Context context, final MyEntityManager db) {
        return new FilterSimpleCursorAdapter<>(context, db, Project.class);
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

    public static FilterEntityAdapter<Payee> payeeFilterAdapter(Context context, MyEntityManager em) {
	    return new FilterEntityAdapter<>(context, em.getAllActivePayeeList());
    }

    public static FilterEntityAdapter<Project> projectFilterAdapter(Context context, MyEntityManager em) {
        return new FilterEntityAdapter<>(context, em.getAllActiveProjectsList());
    }

    public static class FilterEntityAdapter<E extends MyEntity> extends ArrayAdapter<E> {
        FilterEntityAdapter(@NonNull Context context, @NonNull List<E> objects) {
            super(context, android.R.layout.simple_dropdown_item_1line, android.R.id.text1, objects);
        }
    }
}
