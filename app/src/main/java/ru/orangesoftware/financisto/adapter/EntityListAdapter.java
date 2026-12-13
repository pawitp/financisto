package ru.orangesoftware.financisto.adapter;

import ru.orangesoftware.financisto.databinding.EntityListItemBinding;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.icons.EntityIcon;
import ru.orangesoftware.financisto.model.MyEntity;
import ru.orangesoftware.financisto.model.Project;

public class EntityListAdapter<T extends MyEntity> extends ItemListAdapter<EntityListAdapter.Holder> {

    private List<T> entities;

    public EntityListAdapter(Context context, List<T> entities) {
        super(context);
        this.entities = entities;
    }

    public void setEntities(List<T> entities) {
        this.entities = entities;
        notifyDataSetChanged();
    }

    @Override
    public int getItemCount() {
        return entities.size();
    }

    @Override
    public T getItem(int i) {
        return entities.get(i);
    }

    @Override
    public long getItemId(int i) {
        return getItem(i).id;
    }

    @Override
    protected Holder createHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(EntityListItemBinding.inflate(inflater, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        MyEntity e = getItem(position);
        holder.title.setText(e.title);
        if (e instanceof Project project) EntityIcon.bind(holder.title, EntityIcon.project(project));
        holder.icon.setImageResource(e.isActive ? R.drawable.entity_active_icon : R.drawable.entity_inactive_icon);
    }

    static class Holder extends RecyclerView.ViewHolder {

        final ImageView icon;
        final TextView title;

        Holder(EntityListItemBinding b) {
            super(b.getRoot());
            icon = b.icon;
            title = b.line1;
        }
    }

}
