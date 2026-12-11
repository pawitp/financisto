package ru.orangesoftware.financisto.utils;

import static ru.orangesoftware.financisto.model.Category.isSplit;
import static ru.orangesoftware.financisto.utils.Utils.isNotEmpty;

/**
 * Created by IntelliJ IDEA.
 * User: Denis Solonenko
 * Date: 7/19/11 7:53 PM
 */
public class TransactionTitleUtils {

    public static String generateTransactionTitle(StringBuilder sb, String note, long categoryId, String category) {
        sb.setLength(0);
        if (isSplit(categoryId)) {
            return isNotEmpty(note) ? "[...] " + note : category;
        }
        if (isNotEmpty(category)) {
            if (isNotEmpty(note)) {
                sb.append(category).append(" (").append(note).append(")");
                return sb.toString();
            } else {
                return category;
            }
        } else {
            return isNotEmpty(note) ? note : "";
        }
    }

}
