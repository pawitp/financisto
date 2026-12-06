package ru.orangesoftware.financisto.adapter;

import android.content.Context;
import android.database.Cursor;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

/**
 * {@link ItemListAdapter} over the rows of a cursor; item ids come from its {@code _id} column.
 * The adapter doesn't own the cursor: whoever creates it closes it.
 */
public abstract class CursorItemAdapter<VH extends RecyclerView.ViewHolder> extends ItemListAdapter<VH> {

    private Cursor cursor;
    private int idColumn = -1;

    protected CursorItemAdapter(Context context, Cursor cursor) {
        super(context);
        setCursor(cursor);
    }

    private void setCursor(Cursor cursor) {
        this.cursor = cursor;
        this.idColumn = cursor != null ? cursor.getColumnIndex("_id") : -1;
    }

    /** Shows another cursor's rows. The old cursor isn't closed. */
    public void changeCursor(Cursor cursor) {
        setCursor(cursor);
        notifyDataSetChanged();
    }

    public Cursor getCursor() {
        return cursor;
    }

    @Override
    public int getItemCount() {
        return cursor == null || cursor.isClosed() ? 0 : cursor.getCount();
    }

    /** The cursor, moved to the position. */
    @Override
    public Cursor getItem(int position) {
        return cursor != null && cursor.moveToPosition(position) ? cursor : null;
    }

    @Override
    public long getItemId(int position) {
        return idColumn >= 0 && cursor.moveToPosition(position) ? cursor.getLong(idColumn) : RecyclerView.NO_ID;
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        if (!cursor.moveToPosition(position)) {
            throw new IllegalStateException("Can't move cursor to position " + position);
        }
        bind(holder, cursor);
    }

    protected abstract void bind(VH holder, Cursor cursor);

}
