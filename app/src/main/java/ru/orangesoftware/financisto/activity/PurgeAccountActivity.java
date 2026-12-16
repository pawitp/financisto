/*
 * Copyright (c) 2012 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 */

package ru.orangesoftware.financisto.activity;

import ru.orangesoftware.financisto.databinding.PurgeAccountBinding;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import ru.orangesoftware.financisto.dialog.BusyJobListener;
import ru.orangesoftware.financisto.jobs.JobListener;
import ru.orangesoftware.financisto.jobs.Jobs;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.wdullaer.materialdatetimepicker.date.DatePickerDialog;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.backup.DatabaseExport;
import ru.orangesoftware.financisto.datetime.DateUtils;
import ru.orangesoftware.financisto.model.Account;

import static ru.orangesoftware.financisto.activity.UiUtils.applyTheme;

/**
 * Created by IntelliJ IDEA.
 * User: denis.solonenko
 * Date: 6/12/12 11:14 PM
 */
public class PurgeAccountActivity extends AbstractActivity {

    private PurgeAccountBinding binding;

    public static final String ACCOUNT_ID = "ACCOUNT_ID";

    private Account account;
    private LocalDateTime date;

    private LinearLayout layout;
    private CheckBox databaseBackup;
    private TextView dateText;
    private DateTimeFormatter df;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = PurgeAccountBinding.inflate(getLayoutInflater(), findViewById(android.R.id.content), false);
        setContentView(binding.getRoot());

        df = DateUtils.getLongDateFormat(this);

        layout = binding.layout;
        date = LocalDateTime.now().minusYears(1).minusDays(1);

        Button bOk = binding.buttons.bOK;
        bOk.setOnClickListener(view -> deleteOldTransactions());

        Button bCancel = binding.buttons.bCancel;
        bCancel.setOnClickListener(view -> {
            setResult(RESULT_CANCELED);
            finish();
        });

        loadAccount();
        if (account == null) {
            return;
        }
        createNodes();
        setDateText();
        Jobs.of(this).observe(PURGE, this, new BusyJobListener<>(this, this,
                getString(R.string.purge_account_in_progress), null, new JobListener<Exception>() {
            @Override
            public void onSuccess(Exception backupFailure) {
                if (backupFailure != null) {
                    Toast.makeText(PurgeAccountActivity.this, R.string.purge_account_unable_to_do_backup, Toast.LENGTH_LONG).show();
                } else {
                    setResult(RESULT_OK);
                    finish();
                }
            }

            @Override
            public void onFailure(Throwable error) {
                Log.e("Financisto", "Unable to purge the account", error);
                new MaterialAlertDialogBuilder(PurgeAccountActivity.this)
                        .setTitle(R.string.fail)
                        .setMessage(String.valueOf(error))
                        .setPositiveButton(R.string.ok, null)
                        .show();
            }
        }));
    }

    private void deleteOldTransactions() {
        new MaterialAlertDialogBuilder(this)
            .setTitle(R.string.purge_account_confirm_title)
            .setMessage(getString(R.string.purge_account_confirm_message, new Object[]{account.title, getDateString()}))
            .setPositiveButton(R.string.ok, (dialogInterface, i) -> purge())
            .setNegativeButton(R.string.cancel, null)
            .show();
    }

    private void loadAccount() {
        Intent intent = getIntent();
        if (intent == null) {
            Toast.makeText(this, "No account specified", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        long accountId = intent.getLongExtra(ACCOUNT_ID, -1);
        if (accountId <= 0) {
            Toast.makeText(this, "Invalid account specified", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        account = db.getAccount(accountId);
        if (account == null) {
            Toast.makeText(this, "No account found", Toast.LENGTH_SHORT).show();
            finish();
        }
    }

    private void createNodes() {
        x.addInfoNode(layout, 0, R.string.account, account.title);
        x.addInfoNode(layout, 0, R.string.warning, R.string.purge_account_date_summary);
        dateText = x.addInfoNode(layout, R.id.date, R.string.date, "?");
        databaseBackup = x.addCheckboxNode(layout, R.id.backup, R.string.database_backup, R.string.purge_account_backup_database, true);
    }

    @Override
    protected void onClick(View v, int id) {
        if (id == R.id.date) {
            DatePickerDialog dialog = DatePickerDialog.newInstance(
                    (view, year, monthOfYear, dayOfMonth) -> {
                        date = date.with(LocalDate.of(year, monthOfYear + 1, dayOfMonth));
                        setDateText();
                    },
                    date.getYear(),
                    date.getMonthValue() - 1,
                    date.getDayOfMonth()
            );
            applyTheme(this, dialog);
            dialog.show(getSupportFragmentManager(), "DatePickerDialog");
        } else if (id == R.id.backup) {
            databaseBackup.setChecked(!databaseBackup.isChecked());
        }
    }

    private void setDateText() {
        dateText.setText(getDateString());
    }

    private String getDateString() {
        return df.format(date);
    }

    private static final String PURGE = "purge";

    /** Backs up the database if asked, then deletes the account's transactions before the date. */
    private void purge() {
        long accountId = account.id;
        long before = DateUtils.toMillis(date);
        boolean backUp = databaseBackup.isChecked();
        Jobs.of(this).start(PURGE, job -> {
            DatabaseAdapter db = job.db();
            if (backUp) {
                try {
                    new DatabaseExport(job.context(), db.db(), true).export();
                } catch (Exception e) {
                    Log.e("Financisto", "Unexpected error", e);
                    return e;
                }
            }
            db.purgeAccountAtDate(db.getAccount(accountId), before);
            return null;
        });
    }

}
