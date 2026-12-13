package ru.orangesoftware.financisto.sync;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.Map;

import ru.orangesoftware.financisto.db.AbstractDbTest;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Attribute;
import ru.orangesoftware.financisto.model.Category;
import ru.orangesoftware.financisto.model.Project;
import ru.orangesoftware.financisto.model.Transaction;
import ru.orangesoftware.financisto.model.TransactionStatus;
import ru.orangesoftware.financisto.test.AccountBuilder;
import ru.orangesoftware.financisto.test.AttributeBuilder;
import ru.orangesoftware.financisto.test.CategoryBuilder;
import ru.orangesoftware.financisto.test.DateTime;
import ru.orangesoftware.financisto.test.TransactionBuilder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class SyncEngineTest extends AbstractDbTest {

    private final FakeSyncServer server = new FakeSyncServer();
    private SQLiteDatabase phone;
    private File copyFile;
    private SQLiteDatabase copy;

    /** No Android Keystore under Robolectric: a reversible stand-in. */
    static final SecretBox PLAIN = new SecretBox() {
        @Override
        String encrypt(String plain) {
            return "sealed:" + plain;
        }

        @Override
        String decrypt(String sealed) throws GeneralSecurityException {
            if (!sealed.startsWith("sealed:")) {
                throw new GeneralSecurityException("not sealed");
            }
            return sealed.substring("sealed:".length());
        }

        @Override
        void destroy() {
        }
    };

    @Before
    public void setUp() throws Exception {
        super.setUp();
        SecretBox.setForTesting(PLAIN);
        SyncAuth.invalidateAccessToken();
        SyncSettings.prefs(context).edit().clear().commit();
        server.start();
        phone = db.db();
        SyncEngine.checkedOff = false;
        copyFile = new File(context.getCacheDir(), "server-copy.db");
    }

    @After
    public void tearDown() {
        if (copy != null) {
            copy.close();
        }
        try {
            server.stop();
        } catch (IOException ignored) {
        }
        SecretBox.setForTesting(null);
        super.tearDown();
    }

    private void signIn() {
        SyncSettings.signedIn(context, server.config(), "sealed:refresh-0");
        SyncEngine.enable(context, phone);
    }

    private void sync() throws IOException {
        new SyncEngine(context, SyncHttp.get(), phone).run();
    }

    private void assertServerCopyMatches() throws Exception {
        if (copy != null) {
            copy.close();
        }
        copy = server.applyTo(copyFile);
        assertEquals(FakeSyncServer.dump(phone), FakeSyncServer.dump(copy));
    }

    private long logSize() {
        return SyncLog.count(phone);
    }

    @Test
    public void iconChangesAndResetReachServer() throws Exception {
        Account account = AccountBuilder.createDefault(db);
        Category category = CategoryBuilder.createDefaultHierarchy(db).get("A");
        Project project = db.findOrInsertEntityByTitle(Project.class, "Project A");
        signIn();
        sync();
        assertServerCopyMatches();
        account.iconStyle = "pie_chart:olive";
        category.iconStyle = "restaurant:peach";
        project.iconStyle = "flight:orange";
        db.saveAccount(account);
        db.insertOrUpdate(category);
        db.saveOrUpdate(project);
        sync();
        assertServerCopyMatches();
        account.iconStyle = null;
        category.iconStyle = null;
        project.iconStyle = null;
        db.saveAccount(account);
        db.insertOrUpdate(category);
        db.saveOrUpdate(project);
        sync();
        assertServerCopyMatches();
    }

    @Test
    public void the_first_sync_sends_a_full_copy_without_the_log() throws Exception {
        Account a = AccountBuilder.createDefault(db);
        TransactionBuilder.withDb(db).account(a).amount(-1000).create();
        signIn();

        sync();

        assertEquals(1, server.snapshots);
        assertEquals(0, server.batches);
        assertServerCopyMatches();
        try (Cursor c = copy.rawQuery("SELECT name FROM sqlite_master WHERE name LIKE 'sync_log%'", null)) {
            assertFalse("the copy has no log table or triggers", c.moveToFirst());
        }
        assertEquals(0, logSize());
        assertEquals(server.seq, SyncSettings.getAckedSeq(context));
        assertNull(SyncSettings.getLastError(context));
        assertTrue(SyncSettings.getLastSync(context) > 0);
    }

    @Test
    public void later_changes_go_as_batches_and_the_copy_keeps_matching() throws Exception {
        Account a = AccountBuilder.createDefault(db);
        Map<String, Category> categories = CategoryBuilder.createDefaultHierarchy(db);
        signIn();
        sync();

        // inserts, an update, a split with attributes, a delete
        Attribute attr = AttributeBuilder.withDb(db).createTextAttribute("Receipt");
        Transaction t1 = TransactionBuilder.withDb(db).account(a).amount(-1000).dateTime(DateTime.date(2026, 12, 1)).create();
        Transaction t2 = TransactionBuilder.withDb(db).account(a).amount(-2500).category(categories.get("A1")).create();
        Transaction split = TransactionBuilder.withDb(db).account(a).amount(-300)
                .withSplit(categories.get("A1"), -100)
                .withSplit(categories.get("B"), -200, "note", null, AttributeBuilder.attributeValue(attr, "x"))
                .create();
        db.updateTransactionStatus(t1.id, TransactionStatus.RC);
        db.deleteTransaction(t2.id);
        assertTrue(logSize() > 0);

        sync();

        assertEquals(1, server.snapshots);
        assertTrue(server.batches >= 1);
        assertEquals(0, logSize());
        assertServerCopyMatches();

        // a category moved in the tree rewrites other categories' positions
        Category c = new Category();
        c.title = "New";
        db.insertOrUpdate(c, java.util.Collections.emptyList());
        db.deleteTransaction(split.id);
        sync();
        assertServerCopyMatches();
    }

    @Test
    public void a_large_log_goes_in_several_batches() throws Exception {
        Account a = AccountBuilder.createDefault(db);
        signIn();
        sync();
        for (int i = 0; i < SyncEngine.PAGE / 2 + 10; i++) {
            TransactionBuilder.withDb(db).account(a).amount(-i).create();
        }

        sync();

        assertTrue("batches: " + server.batches, server.batches >= 2);
        assertServerCopyMatches();
    }

    @Test
    public void the_server_asking_for_a_full_copy_starts_a_new_epoch() throws Exception {
        Account a = AccountBuilder.createDefault(db);
        signIn();
        sync();
        String firstEpoch = server.epoch;
        TransactionBuilder.withDb(db).account(a).amount(-1).create();
        server.conflictsToSend = 1;

        sync();

        assertEquals(2, server.snapshots);
        assertNotEquals(firstEpoch, server.epoch);
        assertEquals(server.epoch, SyncSettings.getEpoch(context));
        assertServerCopyMatches();
    }

    @Test
    public void a_restore_sends_a_full_copy() throws Exception {
        AccountBuilder.createDefault(db);
        signIn();
        sync();

        SyncEngine.onDatabaseReplaced(context, phone);
        assertEquals(0, logSize());
        sync();

        assertEquals(2, server.snapshots);
        assertServerCopyMatches();
    }

    @Test
    public void missing_triggers_are_put_back_and_force_a_full_copy() throws Exception {
        Account a = AccountBuilder.createDefault(db);
        signIn();
        sync();
        String epoch = SyncSettings.getEpoch(context);
        // as an upgrade script that rebuilds the table would
        phone.execSQL("DROP TRIGGER sync_log_transactions_i");
        TransactionBuilder.withDb(db).account(a).amount(-1).create();

        SyncEngine.onDatabaseOpen(context, phone);

        assertTrue(SyncLog.isComplete(phone));
        assertTrue("the next run starts a new epoch", SyncSettings.isRepairNeeded(context));
        sync();
        assertNotEquals(epoch, SyncSettings.getEpoch(context));
        assertFalse(SyncSettings.isRepairNeeded(context));
        assertEquals(2, server.snapshots);
        assertServerCopyMatches();
    }

    @Test
    public void a_database_upgrade_sends_a_full_copy() throws Exception {
        AccountBuilder.createDefault(db);
        signIn();
        sync();
        SyncSettings.prefs(context).edit().putInt("schema", phone.getVersion() - 1).commit();

        sync();

        assertEquals(2, server.snapshots);
        assertEquals(phone.getVersion(), server.schema);
    }

    @Test
    public void with_nothing_changed_only_the_status_is_checked_now_and_then() throws Exception {
        AccountBuilder.createDefault(db);
        signIn();
        sync();
        int requests = server.web.getRequestCount();

        sync();
        assertEquals("one status check", requests + 1, server.web.getRequestCount());
        assertEquals(1, server.statusChecks);
        sync();
        assertEquals("no more until it is due", requests + 1, server.web.getRequestCount());
        assertEquals(1, server.snapshots);
    }

    @Test
    public void a_server_that_lost_its_copy_gets_a_full_copy_at_the_status_check() throws Exception {
        AccountBuilder.createDefault(db);
        signIn();
        sync();
        sync();
        assertEquals(1, server.statusChecks);
        server.reset();

        sync();
        assertEquals("not due yet", 1, server.snapshots);
        SyncSettings.setLastStatusCheck(context, 0);  // as Sync now does
        sync();

        assertEquals(2, server.snapshots);
        assertServerCopyMatches();
    }

    @Test
    public void another_device_owning_the_copy_stops_sync_until_sign_in_takes_it_over() throws Exception {
        Account a = AccountBuilder.createDefault(db);
        signIn();
        sync();
        server.device = "another-phone";
        TransactionBuilder.withDb(db).account(a).amount(-1).create();

        try {
            sync();
            fail();
        } catch (SyncAuth.SignInRequiredException expected) {
        }
        assertTrue(SyncSettings.needsSignIn(context));
        assertTrue(SyncSettings.getLastError(context).contains("Another device"));
        assertFalse("nothing is logged meanwhile", SyncLog.isInstalled(phone));
        SyncEngine.onDatabaseOpen(context, phone);
        assertFalse(SyncLog.isInstalled(phone));

        signIn();
        assertTrue(SyncSettings.isTakeover(context));
        sync();

        assertEquals(SyncSettings.getDevice(context), server.device);
        assertFalse(SyncSettings.isTakeover(context));
        assertEquals(2, server.snapshots);
        assertServerCopyMatches();
        // an ordinary full copy (not after sign-in) may not take over
        server.device = "another-phone";
        SyncSettings.startNewEpoch(context, phone.getVersion());
        try {
            sync();
            fail();
        } catch (SyncAuth.SignInRequiredException expected) {
        }
    }

    @Test
    public void a_new_epoch_is_recorded_before_the_log_is_cleared() throws Exception {
        Account a = AccountBuilder.createDefault(db);
        signIn();
        sync();
        String epoch = SyncSettings.getEpoch(context);
        TransactionBuilder.withDb(db).account(a).amount(-1).create();
        // The process dies after the new epoch is recorded, before the log is cleared:
        SyncSettings.startNewEpoch(context, phone.getVersion());

        sync();

        assertNotEquals(epoch, server.epoch);
        assertEquals(2, server.snapshots);
        assertEquals(0, logSize());
        assertServerCopyMatches();
    }

    @Test
    public void the_refresh_token_rotates_and_the_resource_is_sent() throws Exception {
        AccountBuilder.createDefault(db);
        signIn();

        sync();

        assertEquals("refresh-0", server.lastRefreshToken);
        assertEquals("https://finance.example.com", server.lastResource);
        assertEquals("sealed:refresh-1", SyncSettings.getEncryptedRefreshToken(context));
        assertEquals("Bearer access-1", server.lastAuthorization);
    }

    @Test
    public void a_refused_access_token_is_renewed_once() throws Exception {
        AccountBuilder.createDefault(db);
        signIn();
        server.unauthorizedToSend = 1;

        sync();

        assertEquals(2, server.refreshes);
        assertEquals(1, server.snapshots);
    }

    @Test
    public void a_refused_refresh_token_stops_sync_until_sign_in() throws Exception {
        AccountBuilder.createDefault(db);
        signIn();
        server.refuseRefresh = true;

        try {
            sync();
            fail();
        } catch (SyncAuth.SignInRequiredException expected) {
        }

        assertTrue(SyncSettings.needsSignIn(context));
        assertNotNull(SyncSettings.getLastError(context));
        assertFalse("nothing is logged until the user signs in", SyncLog.isInstalled(phone));
        int requests = server.web.getRequestCount();
        sync();
        assertEquals("no more attempts", requests, server.web.getRequestCount());
        assertFalse(SyncEngine.hasPending(context, phone));
    }

    @Test
    public void signing_out_removes_the_log_and_triggers() throws Exception {
        signIn();
        assertTrue(SyncLog.isComplete(phone));

        SyncEngine.disable(context, phone);

        assertFalse(SyncLog.isInstalled(phone));
        assertFalse(SyncSettings.isEnabled(context));
        assertNull(SyncSettings.getEncryptedRefreshToken(context));
    }

    @Test
    public void with_sync_off_a_restored_log_is_removed_on_open() throws Exception {
        SyncLog.ensureInstalled(phone);
        assertTrue(SyncLog.isInstalled(phone));

        SyncEngine.onDatabaseOpen(context, phone);

        assertFalse(SyncLog.isInstalled(phone));
    }

    @Test
    public void the_log_records_keys_of_child_tables() throws Exception {
        signIn();
        Account a = AccountBuilder.createDefault(db);
        Attribute attr = AttributeBuilder.withDb(db).createTextAttribute("Receipt");
        Transaction t = TransactionBuilder.withDb(db).account(a).amount(-5).create();
        SyncLog.clear(phone);
        phone.execSQL("INSERT INTO transaction_attribute (transaction_id, attribute_id, value) VALUES (?, ?, 'v')",
                new Object[]{t.id, attr.id});

        SyncLog.Page page = SyncLog.read(phone, 0, 100);

        assertEquals(1, page.keys.size());
        assertEquals("transaction_attribute", page.keys.get(0).table);
        assertEquals(t.id, page.keys.get(0).values[0]);
    }

    // ---- sign-in ----

    @Test
    public void sign_in_uses_pkce_and_checks_the_answer() throws Exception {
        Uri page = SyncAuth.beginSignIn(context, SyncHttp.get(), server.serverUrl());

        assertEquals(server.web.url("/issuer/authorize").toString(), page.buildUpon().clearQuery().build().toString());
        assertEquals("code", page.getQueryParameter("response_type"));
        assertEquals("financisto", page.getQueryParameter("client_id"));
        assertEquals(context.getPackageName() + ":/oauth2redirect", page.getQueryParameter("redirect_uri"));
        assertEquals("S256", page.getQueryParameter("code_challenge_method"));
        assertEquals("https://finance.example.com", page.getQueryParameter("resource"));
        assertEquals("offline_access", page.getQueryParameter("scope"));
        String state = page.getQueryParameter("state");
        assertEquals(SyncAuth.codeChallenge(SyncSettings.getPendingVerifier(context)), page.getQueryParameter("code_challenge"));

        Uri wrongState = redirect().appendQueryParameter("state", "other").appendQueryParameter("code", "good-code").build();
        try {
            SyncAuth.completeSignIn(context, SyncHttp.get(), wrongState);
            fail();
        } catch (IOException expected) {
        }
        assertFalse(SyncSettings.isEnabled(context));

        Uri wrongIssuer = redirect().appendQueryParameter("state", state).appendQueryParameter("code", "good-code")
                .appendQueryParameter("iss", "https://evil.example.com").build();
        try {
            SyncAuth.completeSignIn(context, SyncHttp.get(), wrongIssuer);
            fail();
        } catch (IOException expected) {
        }
        assertFalse(SyncSettings.isEnabled(context));
    }

    @Test
    public void sign_in_completes_and_keeps_the_refresh_token_sealed() throws Exception {
        Uri page = SyncAuth.beginSignIn(context, SyncHttp.get(), server.serverUrl());
        Uri answer = redirect().appendQueryParameter("state", page.getQueryParameter("state"))
                .appendQueryParameter("code", "good-code")
                .appendQueryParameter("iss", server.issuer()).build();

        SyncAuth.completeSignIn(context, SyncHttp.get(), answer);

        assertTrue(SyncSettings.isEnabled(context));
        assertEquals("sealed:refresh-1", SyncSettings.getEncryptedRefreshToken(context));
        assertEquals("https://finance.example.com", server.lastResource);
        assertNull(SyncSettings.getPendingState(context));
        assertEquals(server.serverUrl(), SyncSettings.getConfig(context).serverUrl);
    }

    @Test
    public void addresses_must_be_https_except_loopback() {
        try {
            SyncServerConfig.parseServerUrl("http://finance.example.com");
            fail();
        } catch (IOException expected) {
        }
        try {
            assertEquals("https://finance.example.com/", SyncServerConfig.parseServerUrl("finance.example.com").toString());
            assertEquals("https://example.com/sync/", SyncServerConfig.parseServerUrl(" https://example.com/sync ").toString());
            assertEquals("http://127.0.0.1:8080/", SyncServerConfig.parseServerUrl("http://127.0.0.1:8080").toString());
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private Uri.Builder redirect() {
        return Uri.parse(context.getPackageName() + ":/oauth2redirect").buildUpon();
    }
}
