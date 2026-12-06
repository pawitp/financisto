package ru.orangesoftware.financisto.adapter;

import ru.orangesoftware.financisto.databinding.SummaryEntityListItemBinding;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.utils.SummaryEntityEnum;

public class SummaryEntityListAdapter extends ItemListAdapter<SummaryEntityListAdapter.Holder> {

    private final SummaryEntityEnum[] entities;

    public SummaryEntityListAdapter(Context context, SummaryEntityEnum[] entities) {
        super(context);
        this.entities = entities;
    }

    @Override
    public int getItemCount() {
        return entities.length;
    }

    @Override
    public SummaryEntityEnum getItem(int position) {
        return entities[position];
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    protected Holder createHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(SummaryEntityListItemBinding.inflate(inflater, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        SummaryEntityEnum r = entities[position];
        h.title.setText(r.getTitleId());
        h.label.setText(r.getSummaryId());
        if (r.getIconId() > 0) {
            h.icon.setImageResource(r.getIconId());
            h.icon.setColorFilter(ContextCompat.getColor(context, R.color.ui_icon));
        } else {
            h.icon.setImageDrawable(null);
        }
    }

    static final class Holder extends RecyclerView.ViewHolder {

        final ImageView icon;
        final TextView title;
        final TextView label;

        Holder(SummaryEntityListItemBinding b) {
            super(b.getRoot());
            icon = b.icon;
            title = b.line1;
            label = b.label;
        }
    }

}
