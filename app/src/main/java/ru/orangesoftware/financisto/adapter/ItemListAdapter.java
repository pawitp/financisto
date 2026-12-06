package ru.orangesoftware.financisto.adapter;

import android.content.Context;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

/**
 * RecyclerView adapter for the app's lists, with ListView-style item click and long-click
 * callbacks that receive the view, the position and the item id.
 */
public abstract class ItemListAdapter<VH extends RecyclerView.ViewHolder> extends RecyclerView.Adapter<VH> {

    public interface OnItemClickListener {
        void onItemClick(View view, int position, long id);
    }

    public interface OnItemLongClickListener {
        boolean onItemLongClick(View view, int position, long id);
    }

    protected final Context context;
    protected final LayoutInflater inflater;
    private final int itemBackground;
    private OnItemClickListener onItemClickListener;
    private OnItemLongClickListener onItemLongClickListener;

    protected ItemListAdapter(Context context) {
        this.context = context;
        this.inflater = LayoutInflater.from(context);
        TypedValue value = new TypedValue();
        context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, value, true);
        this.itemBackground = value.resourceId;
    }

    public void setOnItemClickListener(OnItemClickListener listener) {
        this.onItemClickListener = listener;
    }

    public void setOnItemLongClickListener(OnItemLongClickListener listener) {
        this.onItemLongClickListener = listener;
    }

    /** The item shown at the position, for the list's click handlers. */
    public abstract Object getItem(int position);

    @Override
    public abstract long getItemId(int position);

    protected abstract VH createHolder(@NonNull ViewGroup parent, int viewType);

    @NonNull
    @Override
    public final VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        VH holder = createHolder(parent, viewType);
        View view = holder.itemView;
        if (view.getForeground() == null) {
            // pressed feedback, which ListView drew with its selector; in the foreground so
            // it shows over backgrounds that binding sets, such as a selected row's
            view.setForeground(context.getDrawable(itemBackground));
        }
        view.setOnClickListener(v -> {
            int position = holder.getBindingAdapterPosition();
            if (position != RecyclerView.NO_POSITION && onItemClickListener != null) {
                onItemClickListener.onItemClick(v, position, getItemId(position));
            }
        });
        view.setOnLongClickListener(v -> {
            int position = holder.getBindingAdapterPosition();
            return position != RecyclerView.NO_POSITION && onItemLongClickListener != null
                    && onItemLongClickListener.onItemLongClick(v, position, getItemId(position));
        });
        return holder;
    }

}
