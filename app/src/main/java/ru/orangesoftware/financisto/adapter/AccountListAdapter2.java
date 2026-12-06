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
package ru.orangesoftware.financisto.adapter;

import java.time.format.DateTimeFormatter;

import android.content.Context;
import android.database.Cursor;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.AccountType;
import ru.orangesoftware.financisto.model.CardIssuer;
import ru.orangesoftware.financisto.datetime.DateUtils;
import ru.orangesoftware.financisto.model.ElectronicPaymentType;
import ru.orangesoftware.financisto.utils.MyPreferences;
import ru.orangesoftware.financisto.utils.Utils;
import ru.orangesoftware.orb.EntityManager;


public class AccountListAdapter2 extends CursorItemAdapter<AccountListAdapter2.AccountListItemHolder> {

    private final Utils u;
    private DateTimeFormatter df;
    private boolean isShowAccountLastTransactionDate;

    public AccountListAdapter2(Context context, Cursor c) {
        super(context, c);
        this.u = new Utils(context);
        this.df = DateUtils.getShortDateFormat(context);
        this.isShowAccountLastTransactionDate = MyPreferences.isShowAccountLastTransactionDate(context);
    }

    @Override
    protected AccountListItemHolder createHolder(@NonNull ViewGroup parent, int viewType) {
        return new AccountListItemHolder(inflater.inflate(R.layout.account_list_item, parent, false));
    }

    @Override
    protected void bind(AccountListItemHolder v, Cursor cursor) {
        Account a = EntityManager.loadFromCursor(cursor, Account.class);

        v.centerView.setText(a.title);

        AccountType type = AccountType.valueOf(a.type);
        if (type.isCard && a.cardIssuer != null) {
            CardIssuer cardIssuer = CardIssuer.valueOf(a.cardIssuer);
            v.iconView.setImageResource(cardIssuer.iconId);
        } else if (type.isElectronic && a.cardIssuer != null) {
            ElectronicPaymentType paymentType = ElectronicPaymentType.valueOf(a.cardIssuer);
            v.iconView.setImageResource(paymentType.iconId);
        } else {
            v.iconView.setImageResource(type.iconId);
        }
        if (a.isActive) {
            v.iconView.getDrawable().mutate().setAlpha(0xFF);
            v.iconOverView.setVisibility(View.INVISIBLE);
        } else {
            v.iconView.getDrawable().mutate().setAlpha(0x77);
            v.iconOverView.setVisibility(View.VISIBLE);
        }

        StringBuilder sb = new StringBuilder();
        if (!Utils.isEmpty(a.issuer)) {
            sb.append(a.issuer);
        }
        if (!Utils.isEmpty(a.number)) {
            sb.append(" #").append(a.number);
        }
        if (sb.length() == 0) {
            sb.append(context.getString(type.titleId));
        }
        v.topView.setText(sb.toString());

        long date = a.creationDate;
        if (isShowAccountLastTransactionDate && a.lastTransactionDate > 0) {
            date = a.lastTransactionDate;
        }
        v.bottomView.setText(DateUtils.format(df, date));

        long amount = a.totalAmount;
        if (type == AccountType.CREDIT_CARD && a.limitAmount != 0) {
            long limitAmount = Math.abs(a.limitAmount);
            long balance = limitAmount + amount;
            long balancePercentage = 10000 * balance / limitAmount;
            u.setAmountText(v.rightView, a.currency, amount, false);
            u.setAmountText(v.rightCenterView, a.currency, balance, false);
            v.rightView.setVisibility(View.VISIBLE);
            v.progressBar.setMax(10000);
            v.progressBar.setProgress((int) balancePercentage);
            v.progressBar.setVisibility(View.VISIBLE);
        } else {
            u.setAmountText(v.rightCenterView, a.currency, amount, false);
            v.rightView.setVisibility(View.GONE);
            v.progressBar.setVisibility(View.GONE);
        }
    }

    static class AccountListItemHolder extends RecyclerView.ViewHolder {
        ImageView iconView;
        ImageView iconOverView;
        TextView topView;
        TextView centerView;
        TextView bottomView;
        TextView rightCenterView;
        TextView rightView;
        ProgressBar progressBar;

        AccountListItemHolder(View view) {
            super(view);
            iconView = view.findViewById(R.id.icon);
            iconOverView = view.findViewById(R.id.active_icon);
            topView = view.findViewById(R.id.top);
            centerView = view.findViewById(R.id.center);
            bottomView = view.findViewById(R.id.bottom);
            rightCenterView = view.findViewById(R.id.right_center);
            rightView = view.findViewById(R.id.right);
            rightView.setVisibility(View.GONE);
            progressBar = view.findViewById(R.id.progress);
            progressBar.setVisibility(View.GONE);
        }

    }


}
