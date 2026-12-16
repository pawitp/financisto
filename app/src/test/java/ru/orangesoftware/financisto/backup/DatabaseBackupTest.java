/*
 * Copyright (c) 2012 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 */

package ru.orangesoftware.financisto.backup;

import android.content.Context;
import android.content.pm.PackageInfo;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.robolectric.annotation.Config;

import java.io.BufferedReader;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.export.AbstractImportExportTest;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Category;
import ru.orangesoftware.financisto.model.MyLocation;
import ru.orangesoftware.financisto.model.Project;
import ru.orangesoftware.financisto.model.TransactionInfo;
import ru.orangesoftware.financisto.test.CategoryBuilder;
import ru.orangesoftware.financisto.test.DateTime;
import ru.orangesoftware.financisto.test.TransactionBuilder;
import ru.orangesoftware.financisto.utils.Utils;

import static org.hamcrest.core.StringContains.containsString;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.junit.Assert.*;

@Config(shadows = BackupDocumentsProvider.ResolverShadow.class)
public class DatabaseBackupTest extends AbstractImportExportTest {

    @Rule
    public final TemporaryFolder backupFolder = new TemporaryFolder();

    Account a1;
    private Map<String, Category> categoriesMap;

    @Override
    public void setUp() throws Exception {
        super.setUp();
        BackupDocumentsProvider.install(getContext(), backupFolder.getRoot());
        a1 = createFirstAccount();
        categoriesMap = CategoryBuilder.createDefaultHierarchy(db);
        TransactionBuilder.withDb(db).dateTime(DateTime.date(2011, 8, 3).at(22, 34, 55, 10))
                .account(a1).amount(-123456).category(categoriesMap.get("AA1")).payee("P1").location("Home").project("P1").note("My note").create();
    }

    @Test
    public void iconChoicesSurviveBackup() throws Exception {
        a1.iconStyle = "show_chart:blue";
        db.saveAccount(a1);
        Category category = db.getCategoryWithParent(categoriesMap.get("AA1").id);
        category.iconStyle = "train:aqua";
        db.insertOrUpdate(category);
        Project project = db.getAllProjectsList(false).get(0);
        project.iconStyle = "flight:orange";
        db.saveOrUpdate(project);
        String file = backupDatabase(true);
        restoreDatabase(file);
        assertEquals("show_chart:blue", db.getAccount(a1.id).iconStyle);
        assertEquals("train:aqua", db.getCategoryWithParent(category.id).iconStyle);
        assertEquals("flight:orange", db.getProject(project.id).iconStyle);
    }

    @Test
    public void system_entities_have_their_names_after_a_restore() throws Exception {
        String file = backupDatabase(false);
        restoreDatabase(file);
        assertEquals(getContext().getString(R.string.split), db.getCategoryWithParent(Category.SPLIT_CATEGORY_ID).title);
        assertEquals(getContext().getString(R.string.no_category), db.getCategoryWithParent(Category.NO_CATEGORY_ID).title);
        assertEquals(getContext().getString(R.string.no_project), db.getProject(Project.NO_PROJECT_ID).title);
        assertEquals(getContext().getString(R.string.current_location), db.get(MyLocation.class, MyLocation.CURRENT_LOCATION_ID).title);
    }

    @Test
    public void should_backup_and_restore_total_amount_for_accounts() throws Exception {
        // given
        String backupFile = backupDatabase(false);
        String backupContent = fileAsString(backupFile);
        long expectedTotalAmount = db.getAccount(a1.id).totalAmount;
        assertThat(backupContent, containsString("total_amount:" + expectedTotalAmount));
        // when
        restoreDatabase(backupFile);
        // then
        List<Account> accounts = db.getAllAccountsList();
        assertEquals(1, accounts.size());
        assertEquals(expectedTotalAmount, accounts.get(0).totalAmount);
    }

    @Test
    public void should_restore_database_from_plain_text() throws Exception {
        String fileName = backupDatabase(false);
        assertHeader(fileName, false);
        restoreDatabase(fileName);
        assertAccounts();
    }

    @Test
    public void should_restore_database_from_gzipped_text() throws Exception {
        String fileName = backupDatabase(true);
        assertHeader(fileName, true);
        restoreDatabase(fileName);
        assertAccounts();
    }

    @Test
    public void should_keep_existing_data_when_backup_is_missing_end_marker() throws Exception {
        String fileName = "truncated.backup";
        Path file = backupFolder.getRoot().toPath().resolve(fileName);
        Files.write(file, "PACKAGE:ru.orangesoftware.financisto\n#START\n".getBytes(StandardCharsets.UTF_8));

        assertThrows(EOFException.class, () -> restoreDatabase(fileName));
        assertExistingTransaction();
    }

    @Test
    public void should_keep_existing_data_when_gzip_trailer_is_truncated() throws Exception {
        String fileName = backupDatabase(true);
        Path file = backupFolder.getRoot().toPath().resolve(fileName);
        byte[] compressedBackup = Files.readAllBytes(file);
        Files.write(file, Arrays.copyOf(compressedBackup, compressedBackup.length - 1));
        Account newAccount = createSecondAccount();

        assertThrows(IOException.class, () -> restoreDatabase(fileName));
        assertNotNull(db.getAccount(newAccount.id));
        assertExistingTransaction();
    }

    @Test
    public void rejectsMalformedBackupsWithoutReplacingData() throws Exception {
        String header = "PACKAGE:" + getContext().getPackageName() + "\n#START\n";
        for (String content : new String[]{"#END", header + "#END",
                header + "$ENTITY:running_balance\n_id:1\n$$\n#END",
                header + "$ENTITY:account\n_id:1\n$ENTITY:account\n_id:2\n$$\n#END"}) {
            Files.writeString(backupFolder.getRoot().toPath().resolve("bad.backup"), content);
            assertThrows(IOException.class, () -> restoreDatabase("bad.backup"));
            assertExistingTransaction();
        }
    }

    @Test
    public void rollsBackDuplicateRows() throws Exception {
        String name = backupDatabase(false);
        String backup = fileAsString(name);
        String account = backup.substring(backup.indexOf("$ENTITY:account"), backup.indexOf("$$") + 2);
        Files.writeString(backupFolder.getRoot().toPath().resolve(name), backup.replace("#END", account + "\n#END"));
        Account added = createSecondAccount();
        assertThrows(android.database.sqlite.SQLiteException.class, () -> restoreDatabase(name));
        assertNotNull(db.getAccount(added.id));
        assertExistingTransaction();
    }

    @Test
    public void rollsBackFailedBalanceRebuild() throws Exception {
        String name = backupDatabase(false);
        Account added = createSecondAccount();
        db.db().execSQL("CREATE TEMP TRIGGER fail_rebuild BEFORE INSERT ON running_balance " +
                "BEGIN SELECT RAISE(ABORT, 'repair failed'); END");
        assertThrows(android.database.sqlite.SQLiteException.class, () -> restoreDatabase(name));
        assertNotNull(db.getAccount(added.id));
        assertExistingTransaction();
    }

    private void assertExistingTransaction() {
        assertEquals("My Cash Account", db.getAccount(a1.id).title);
        List<TransactionInfo> transactions = db.getTransactionsForAccount(a1.id);
        assertEquals(1, transactions.size());
        assertEquals(-123456, transactions.get(0).fromAmount);
    }

    private String backupDatabase(boolean useGzip) throws Exception {
        Context context = getContext();
        DatabaseExport databaseExport = new DatabaseExport(context, db.db(), useGzip);
        return databaseExport.export();
    }

    private void restoreDatabase(String fileName) throws IOException {
        Context context = getContext();
        DatabaseImport databaseImport = DatabaseImport.createFromFileBackup(context, db, fileName);
        databaseImport.importDatabase();
    }

    private void assertHeader(String fileName, boolean useGzip) throws Exception {
        try (BufferedReader br = createFileReader(fileName, useGzip)) {
            PackageInfo pi = Utils.getPackageInfo(getContext());
            assertEquals("PACKAGE:" + pi.packageName, br.readLine());
            assertEquals("VERSION_CODE:" + pi.getLongVersionCode(), br.readLine());
            assertEquals("VERSION_NAME:" + pi.versionName, br.readLine());
            assertEquals("DATABASE_VERSION:" + db.db().getVersion(), br.readLine());
            assertEquals("FORMAT:2", br.readLine());
            assertEquals("#START", br.readLine());
        }

    }

    private BufferedReader createFileReader(String fileName, boolean useGzip) throws IOException {
        File file = new File(backupFolder.getRoot(), fileName);
        InputStream in = new FileInputStream(file);
        if (useGzip) {
            in = new GZIPInputStream(in);
        }
        InputStreamReader r = new InputStreamReader(in, StandardCharsets.UTF_8);
        return new BufferedReader(r);
    }

    private void assertAccounts() {
        List<Account> accounts = db.getAllAccountsList();
        assertEquals(1, accounts.size());
        assertEquals("My Cash Account", accounts.get(0).title);
        assertEquals("AAA\nBBB:CCC", accounts.get(0).note);
    }

    private String fileAsString(String backupFile) throws IOException {
        byte[] bytes = Files.readAllBytes(backupFolder.getRoot().toPath().resolve(backupFile));
        return new String(bytes, StandardCharsets.UTF_8);
    }

}
