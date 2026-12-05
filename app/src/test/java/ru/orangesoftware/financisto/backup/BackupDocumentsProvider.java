package ru.orangesoftware.financisto.backup;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.provider.DocumentsProvider;

import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowContentResolver;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import ru.orangesoftware.financisto.utils.MyPreferences;

public class BackupDocumentsProvider extends DocumentsProvider {

    private static final String AUTHORITY = "financisto.test.backups";
    private static final String ROOT = "backups";

    private final File directory;
    private final Map<String, String> mimeTypes = new HashMap<>();

    private BackupDocumentsProvider(File directory) {
        this.directory = directory;
    }

    static void install(Context context, File directory) {
        ProviderInfo info = new ProviderInfo();
        info.authority = AUTHORITY;
        info.exported = true;
        info.grantUriPermissions = true;
        info.readPermission = info.writePermission = "android.permission.MANAGE_DOCUMENTS";
        BackupDocumentsProvider provider = new BackupDocumentsProvider(directory);
        provider.attachInfo(context, info);
        ShadowContentResolver.registerProviderInternal(AUTHORITY, provider);

        Uri tree = DocumentsContract.buildTreeDocumentUri(AUTHORITY, ROOT);
        int permissions = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
        context.grantUriPermission(context.getPackageName(), tree, permissions | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        context.getContentResolver().takePersistableUriPermission(tree, permissions);
        MyPreferences.setDatabaseBackupFolderUri(context, tree.toString());
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor queryRoots(String[] projection) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean isChildDocument(String parentId, String documentId) {
        return ROOT.equals(parentId) && isFileName(documentId);
    }

    @Override
    public Cursor queryDocument(String documentId, String[] projection) {
        MatrixCursor cursor = new MatrixCursor(projection);
        if (ROOT.equals(documentId)) {
            addDocument(cursor, ROOT, Document.MIME_TYPE_DIR, Document.FLAG_DIR_SUPPORTS_CREATE);
        } else if (isFileName(documentId) && new File(directory, documentId).isFile()) {
            addFile(cursor, documentId);
        }
        return cursor;
    }

    @Override
    public Cursor queryChildDocuments(String parentId, String[] projection, String sortOrder) {
        MatrixCursor cursor = new MatrixCursor(projection);
        String[] children = directory.list();
        if (ROOT.equals(parentId) && children != null) {
            for (String child : children) {
                addFile(cursor, child);
            }
        }
        return cursor;
    }

    @Override
    public String createDocument(String parentId, String mimeType, String displayName) throws FileNotFoundException {
        if (!isChildDocument(parentId, displayName)) {
            throw new FileNotFoundException(displayName);
        }
        try {
            if (!new File(directory, displayName).createNewFile()) {
                throw new FileNotFoundException(displayName + " already exists");
            }
        } catch (IOException e) {
            FileNotFoundException error = new FileNotFoundException(displayName);
            error.initCause(e);
            throw error;
        }
        mimeTypes.put(displayName, mimeType);
        return displayName;
    }

    @Override
    public ParcelFileDescriptor openDocument(String documentId, String mode, CancellationSignal signal)
            throws FileNotFoundException {
        if (!isFileName(documentId)) {
            throw new FileNotFoundException(documentId);
        }
        return ParcelFileDescriptor.open(new File(directory, documentId), ParcelFileDescriptor.parseMode(mode));
    }

    private static boolean isFileName(String id) {
        return id.endsWith(".backup") && new File(id).getName().equals(id);
    }

    private void addFile(MatrixCursor cursor, String id) {
        addDocument(cursor, id, mimeTypes.getOrDefault(id, "text/plain"), Document.FLAG_SUPPORTS_WRITE);
    }

    private static void addDocument(MatrixCursor cursor, String id, String mimeType, int flags) {
        cursor.newRow()
                .add(Document.COLUMN_DOCUMENT_ID, id)
                .add(Document.COLUMN_DISPLAY_NAME, id)
                .add(Document.COLUMN_MIME_TYPE, mimeType)
                .add(Document.COLUMN_FLAGS, flags);
    }
    // Robolectric forwards legacy resolver queries straight to the provider. Android converts them
    // to the Bundle overload, which is the query entry point supported by DocumentsProvider.
    @Implements(ContentResolver.class)
    public static class ResolverShadow extends ShadowContentResolver {
        @Implementation
        @Override
        protected Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs,
                               String sortOrder) {
            if (AUTHORITY.equals(uri.getAuthority())) {
                DocumentsProvider provider = (DocumentsProvider) getProvider(uri);
                return provider.query(uri, projection, null, null);
            }
            return super.query(uri, projection, selection, selectionArgs, sortOrder);
        }
    }

}
