package ru.orangesoftware.financisto.adapter;

import android.content.Context;
import androidx.core.content.ContextCompat;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.utils.EntityEnum;

public class EntityEnumAdapter<T extends EntityEnum> extends BaseAdapter {

    private final Context context;
    private final T[] values;
    private final boolean tint;
    private final boolean logoTile;

    public EntityEnumAdapter(Context context, T[] values, boolean tint) {
        this(context, values, tint, false);
    }

    /**
     * @param logoTile draw the icons on a light tile, for brand logos made for light backgrounds
     */
    public EntityEnumAdapter(Context context, T[] values, boolean tint, boolean logoTile) {
        this.values = values;
        this.context = context;
        this.tint = tint;
        this.logoTile = logoTile;
    }

    /**
     * Puts a brand logo on a light tile so that it stays visible on dark surfaces.
     */
    public static void applyLogoTile(ImageView icon) {
        int padding = Math.round(3 * icon.getResources().getDisplayMetrics().density);
        icon.setBackgroundResource(R.drawable.ui_logo_tile);
        icon.setPadding(padding, padding, padding, padding);
    }

    @Override
    public int getCount() {
        return values.length;
    }

    @Override
    public T getItem(int i) {
        return values[i];
    }

    @Override
    public long getItemId(int i) {
        return i;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View view = EntityEnumViewHolder.create(context, convertView, parent);
        EntityEnumViewHolder holder = (EntityEnumViewHolder) view.getTag();
        T v = values[position];
        holder.icon.setImageResource(v.getIconId());
        if (tint) {
            holder.icon.setColorFilter(ContextCompat.getColor(context, R.color.ui_icon));
        }
        if (logoTile) {
            applyLogoTile(holder.icon);
        }
        holder.title.setText(v.getTitleId());
        return view;
    }

    private static final class EntityEnumViewHolder {

        public final ImageView icon;
        public final TextView title;

        private EntityEnumViewHolder(ImageView icon, TextView title) {
            this.icon = icon;
            this.title = title;
        }

        private static View create(Context context, View convertView, ViewGroup parent) {
            if (convertView == null) {
                LayoutInflater inflater = (LayoutInflater) context.getSystemService(Context.LAYOUT_INFLATER_SERVICE);
                View view = inflater.inflate(R.layout.entity_enum_list_item, parent, false);
                view.setTag(create(view));
                return view;
            } else {
                return convertView;
            }
        }

        private static EntityEnumViewHolder create(View convertView) {
            ImageView icon = convertView.findViewById(R.id.icon);
            TextView title = convertView.findViewById(R.id.line1);
            EntityEnumViewHolder holder = new EntityEnumViewHolder(icon, title);
            convertView.setTag(holder);
            return holder;
        }
    }

}
