/*******************************************************************************
 * Copyright (c) 2010 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 *
 * Contributors:
 *     Denis Solonenko - initial API and implementation
 *     Abdsandryk - identifying credit card payments
 ******************************************************************************/
package ru.orangesoftware.financisto.model;

import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.NonNull;

import ru.orangesoftware.financisto.db.DatabaseHelper.TransactionColumns;
import ru.orangesoftware.financisto.db.DatabaseHelper.BlotterColumns;

import javax.persistence.*;

import java.util.Collection;
import java.time.Instant;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Entity
@Table(name = "transactions")
public class Transaction extends TransactionBase implements Parcelable {

    private static final String SPLIT_BLOB = "SPLIT_BLOB";

    @Column(name = "category_id")
    public long categoryId;

    @Column(name = "project_id")
    public long projectId;

    @Column(name = "location_id")
    public long locationId;

    @Column(name = "from_account_id")
    public long fromAccountId;

    @Column(name = "to_account_id")
    public long toAccountId;

    @Column(name = "payee_id")
    public long payeeId;

    @Column(name = "blob_key")
    public String blobKey;

    @Column(name = "original_currency_id")
    public long originalCurrencyId;

    @Transient
    public Map<Long, String> categoryAttributes;

    @Transient
    public List<Transaction> splits;

    @Transient
    public long unsplitAmount;

    public Transaction() {
    }

    public ContentValues toValues() {
        ContentValues values = new ContentValues();
        values.put(TransactionColumns.parent_id.name(), parentId);
        values.put(TransactionColumns.category_id.name(), categoryId);
        values.put(TransactionColumns.project_id.name(), projectId);
        values.put(TransactionColumns.datetime.name(), dateTime);
        values.put(TransactionColumns.location_id.name(), locationId);
        values.put(TransactionColumns.provider.name(), provider);
        values.put(TransactionColumns.accuracy.name(), accuracy);
        values.put(TransactionColumns.latitude.name(), latitude);
        values.put(TransactionColumns.longitude.name(), longitude);
        values.put(TransactionColumns.from_account_id.name(), fromAccountId);
        values.put(TransactionColumns.to_account_id.name(), toAccountId);
        values.put(TransactionColumns.payee_id.name(), payeeId);
        values.put(TransactionColumns.note.name(), note);
        values.put(TransactionColumns.from_amount.name(), fromAmount);
        values.put(TransactionColumns.to_amount.name(), toAmount);
        values.put(TransactionColumns.original_currency_id.name(), originalCurrencyId);
        values.put(TransactionColumns.original_from_amount.name(), originalFromAmount);
        values.put(TransactionColumns.is_template.name(), isTemplate);
        values.put(TransactionColumns.template_name.name(), templateName);
        values.put(TransactionColumns.recurrence.name(), recurrence);
        values.put(TransactionColumns.notification_options.name(), notificationOptions);
        values.put(TransactionColumns.status.name(), status.name());
        values.put(TransactionColumns.attached_picture.name(), attachedPicture);
        values.put(TransactionColumns.is_ccard_payment.name(), isCCardPayment);
        values.put(TransactionColumns.last_recurrence.name(), lastRecurrence);
        values.put(TransactionColumns.blob_key.name(), blobKey);
        return values;
    }

    public void toIntentAsSplit(Intent intent) {
        intent.putExtra(SPLIT_BLOB, (Parcelable) this);
    }

    public static Transaction fromIntentAsSplit(Intent intent) {
        return intent.getParcelableExtra(SPLIT_BLOB, Transaction.class);
    }

    // A transaction goes into an intent or saved state with all its fields, its splits and its
    // category attributes. A field added to the class must be added here too.

    @Override
    public void writeToParcel(@NonNull Parcel out, int flags) {
        out.writeLong(id);
        out.writeLong(parentId);
        out.writeLong(dateTime);
        out.writeString(provider);
        out.writeFloat(accuracy);
        out.writeDouble(longitude);
        out.writeDouble(latitude);
        out.writeString(note);
        out.writeLong(originalFromAmount);
        out.writeLong(fromAmount);
        out.writeLong(toAmount);
        out.writeInt(isTemplate);
        out.writeString(templateName);
        out.writeString(recurrence);
        out.writeString(notificationOptions);
        out.writeString(status != null ? status.name() : null);
        out.writeString(attachedPicture);
        out.writeInt(isCCardPayment);
        out.writeLong(lastRecurrence);
        out.writeLong(updatedOn);
        out.writeString(remoteKey);
        out.writeLong(categoryId);
        out.writeLong(projectId);
        out.writeLong(locationId);
        out.writeLong(fromAccountId);
        out.writeLong(toAccountId);
        out.writeLong(payeeId);
        out.writeString(blobKey);
        out.writeLong(originalCurrencyId);
        if (categoryAttributes == null) {
            out.writeInt(-1);
        } else {
            out.writeInt(categoryAttributes.size());
            for (Map.Entry<Long, String> e : categoryAttributes.entrySet()) {
                out.writeLong(e.getKey());
                out.writeString(e.getValue());
            }
        }
        out.writeTypedList(splits);
        out.writeLong(unsplitAmount);
    }

    private Transaction(Parcel in) {
        id = in.readLong();
        parentId = in.readLong();
        dateTime = in.readLong();
        provider = in.readString();
        accuracy = in.readFloat();
        longitude = in.readDouble();
        latitude = in.readDouble();
        note = in.readString();
        originalFromAmount = in.readLong();
        fromAmount = in.readLong();
        toAmount = in.readLong();
        isTemplate = in.readInt();
        templateName = in.readString();
        recurrence = in.readString();
        notificationOptions = in.readString();
        String statusName = in.readString();
        status = statusName != null ? TransactionStatus.valueOf(statusName) : null;
        attachedPicture = in.readString();
        isCCardPayment = in.readInt();
        lastRecurrence = in.readLong();
        updatedOn = in.readLong();
        remoteKey = in.readString();
        categoryId = in.readLong();
        projectId = in.readLong();
        locationId = in.readLong();
        fromAccountId = in.readLong();
        toAccountId = in.readLong();
        payeeId = in.readLong();
        blobKey = in.readString();
        originalCurrencyId = in.readLong();
        int attributes = in.readInt();
        if (attributes >= 0) {
            categoryAttributes = new HashMap<>();
            for (int i = 0; i < attributes; i++) {
                long key = in.readLong();
                categoryAttributes.put(key, in.readString());
            }
        }
        splits = in.createTypedArrayList(CREATOR);
        unsplitAmount = in.readLong();
    }

    @Override
    public int describeContents() {
        return 0;
    }

    public static final Creator<Transaction> CREATOR = new Creator<>() {
        @Override
        public Transaction createFromParcel(Parcel in) {
            return new Transaction(in);
        }

        @Override
        public Transaction[] newArray(int size) {
            return new Transaction[size];
        }
    };

    public static Transaction fromBlotterCursor(Cursor c) {
        long id = c.getLong(BlotterColumns._id.ordinal());
        Transaction t = new Transaction();
        t.id = id;
        t.parentId = c.getLong(BlotterColumns.parent_id.ordinal());
        t.fromAccountId = c.getLong(BlotterColumns.from_account_id.ordinal());
        t.toAccountId = c.getLong(BlotterColumns.to_account_id.ordinal());
        t.categoryId = c.getLong(BlotterColumns.category_id.ordinal());
        t.projectId = c.getLong(BlotterColumns.project_id.ordinal());
        t.payeeId = c.getLong(BlotterColumns.payee_id.ordinal());
        t.note = c.getString(BlotterColumns.note.ordinal());
        t.fromAmount = c.getLong(BlotterColumns.from_amount.ordinal());
        t.toAmount = c.getLong(BlotterColumns.to_amount.ordinal());
        t.dateTime = c.getLong(BlotterColumns.datetime.ordinal());
        t.originalCurrencyId = c.getLong(BlotterColumns.original_currency_id.ordinal());
        t.originalFromAmount = c.getLong(BlotterColumns.original_from_amount.ordinal());
        t.locationId = c.getLong(BlotterColumns.location_id.ordinal());
//		t.provider = c.getString(BlotterColumns.provider.ordinal());
//		t.accuracy = c.getFloat(BlotterColumns.accuracy.ordinal());
//		t.latitude = c.getDouble(BlotterColumns.latitude.ordinal());
//		t.longitude = c.getDouble(BlotterColumns.longitude.ordinal());
        t.isTemplate = c.getInt(BlotterColumns.is_template.ordinal());
        t.templateName = c.getString(BlotterColumns.template_name.ordinal());
        t.recurrence = c.getString(BlotterColumns.recurrence.ordinal());
        t.notificationOptions = c.getString(BlotterColumns.notification_options.ordinal());
        t.status = TransactionStatus.valueOf(c.getString(BlotterColumns.status.ordinal()));
        t.attachedPicture = c.getString(BlotterColumns.attached_picture.ordinal());
        t.isCCardPayment = c.getInt(BlotterColumns.is_ccard_payment.ordinal());
        t.lastRecurrence = c.getLong(BlotterColumns.last_recurrence.ordinal());
        return t;
    }

    public boolean isTransfer() {
        return toAccountId > 0;
    }

    public boolean isSplitParent() {
        return categoryId == Category.SPLIT_CATEGORY_ID;
    }

    /**
     * Split children always take the parent's account, so a transfer split pointing to that account
     * would become a transfer from an account to itself.
     */
    public static boolean hasTransferSplitToAccount(Collection<Transaction> splits, long accountId) {
        if (splits != null) {
            for (Transaction split : splits) {
                if (split.isTransfer() && split.toAccountId == accountId) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public Transaction clone() {
        try {
            return (Transaction) super.clone();
        } catch (CloneNotSupportedException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append(Instant.ofEpochMilli(dateTime)).append(":");
        sb.append("FA(").append(fromAccountId).append(")->").append(fromAmount).append(",");
        sb.append("TA(").append(toAccountId).append(")->").append(toAmount);
        return sb.toString();
    }

}
