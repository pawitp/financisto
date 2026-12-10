package ru.orangesoftware.financisto.utils;

import static ru.orangesoftware.financisto.model.Category.isSplit;
import static ru.orangesoftware.financisto.utils.Utils.isNotEmpty;

/**
 * Created by IntelliJ IDEA.
 * User: Denis Solonenko
 * Date: 7/19/11 7:53 PM
 */
public class TransactionTitleUtils {

    public static String generateTransactionTitle(StringBuilder sb, String note, String location, long categoryId, String category) {
        String secondPart = joinAdditionalFields(sb, note, location);
        if (isSplit(categoryId)) {
            return isNotEmpty(secondPart) ? "[...] " + secondPart : category;
        }
        if (isNotEmpty(category)) {
            if (isNotEmpty(secondPart)) {
                sb.append(category).append(" (").append(secondPart).append(")");
                return sb.toString();
            } else {
                return category;
            }
        } else {
            return secondPart;
        }
    }

    private static String joinAdditionalFields(StringBuilder sb, String note, String location) {
        sb.setLength(0);
        append(sb, location);
        append(sb, note);
        String secondPart = sb.toString();
        sb.setLength(0);
        return secondPart;
    }

    private static void append(StringBuilder sb, String s) {
        if (isNotEmpty(s)) {
            if (sb.length() > 0) {
                sb.append(": ");
            }
            sb.append(s);
        }
    }

}
