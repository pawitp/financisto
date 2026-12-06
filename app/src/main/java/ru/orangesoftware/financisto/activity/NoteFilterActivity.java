/*******************************************************************************
 * Copyright (c) 2010 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 *
 * Contributors:
 *     Denis Solonenko - initial API and implementation
 ******************************************************************************/
package ru.orangesoftware.financisto.activity;

import ru.orangesoftware.financisto.databinding.NoteFilterBinding;
import android.app.Activity;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.blotter.BlotterFilter;
import ru.orangesoftware.financisto.filter.Criteria;
import ru.orangesoftware.financisto.filter.WhereFilter;
import ru.orangesoftware.financisto.utils.MyPreferences;

public class NoteFilterActivity extends BaseActivity {

    private NoteFilterBinding binding;

    public static final String NOTE_CONTAINING = "note_containing";

    private EditText edNoteContaining;

        @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = NoteFilterBinding.inflate(getLayoutInflater(), findViewById(android.R.id.content), false);
        setContentView(binding.getRoot());

        Intent intent = getIntent();

        edNoteContaining = binding.edNoteContaining;

        Button bOk = binding.buttons.bOK;
        bOk.setOnClickListener(v -> {
            Intent data = new Intent();

            String r = edNoteContaining.getText().toString();
            data.putExtra(NOTE_CONTAINING, "%" + r.replace(" ", "%") + "%");
            setResult(RESULT_OK, data);
            finish();
        });

        Button bCancel = binding.buttons.bCancel;
        bCancel.setOnClickListener(v -> {
            setResult(RESULT_CANCELED);
            finish();
        });

        Button bNoFilter = binding.bNoFilter;
        bNoFilter.setOnClickListener(v -> {
            setResult(RESULT_FIRST_USER);
            finish();
        });

        if (intent == null) {
            edNoteContaining.setText("");
        } else {
            WhereFilter filter = WhereFilter.fromIntent(intent);
            Criteria c = filter.get(BlotterFilter.NOTE);
            if (c != null) {
                String v = c.getStringValue();
                edNoteContaining.setText(v.substring(1, v.length() - 1).replace("%", " "));
            }
        }
    }
}
