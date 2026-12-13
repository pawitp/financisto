package ru.orangesoftware.financisto.activity;

import ru.orangesoftware.financisto.databinding.EntityBinding;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;

import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.db.DatabaseHelper;
import ru.orangesoftware.financisto.icons.EntityIcon;
import ru.orangesoftware.financisto.icons.IconPicker;
import ru.orangesoftware.financisto.model.MyEntity;
import ru.orangesoftware.financisto.model.Project;

public abstract class MyEntityActivity<T extends MyEntity> extends BaseActivity {

    private EntityBinding binding;
    private IconPicker icons;
	
	public static final String ENTITY_ID_EXTRA = "entityId";

    private final Class<T> clazz;

	private DatabaseAdapter db;	

	private T entity;

    protected MyEntityActivity(Class<T> clazz) {
        try {
            this.clazz = clazz;
            this.entity = clazz.getDeclaredConstructor().newInstance();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

		@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		binding = EntityBinding.inflate(getLayoutInflater(), findViewById(android.R.id.content), false);
		setContentView(binding.getRoot());

		CheckBox activityCheckBox = binding.isActive;
		activityCheckBox.setChecked(true);

		db = new DatabaseAdapter(this);
		db.open();
		
		Button bOK = binding.buttons.bOK;
		bOK.setOnClickListener(arg0 -> {
			EditText title = binding.title;
            entity.title = title.getText().toString();
			entity.isActive = activityCheckBox.isChecked();
            if (entity instanceof Project project) project.iconStyle = icons.choice();
            long id = db.saveOrUpdate(entity);
            Intent intent = new Intent();
            intent.putExtra(DatabaseHelper.EntityColumns.ID, id);
            setResult(RESULT_OK, intent);
            finish();
        });

		Button bCancel = binding.buttons.bCancel;
		bCancel.setOnClickListener(arg0 -> {
            setResult(RESULT_CANCELED);
            finish();
        });
		
		Intent intent = getIntent();
		if (intent != null) {
			long id = intent.getLongExtra(ENTITY_ID_EXTRA, -1);
			if (id != -1) {
				entity = db.load(clazz, id);
				editEntity();
			}
		}
        if (entity instanceof Project project) {
            icons = new IconPicker(binding.iconPicker, binding.title, project.iconStyle, savedInstanceState,
                    () -> EntityIcon.DEFAULT_PROJECT);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (icons != null) icons.saveState(outState);
    }

    private void editEntity() {
		EditText title = binding.title;
		title.setText(entity.title);
		CheckBox activityCheckBox = binding.isActive;
		activityCheckBox.setChecked(entity.isActive);
	}
}
