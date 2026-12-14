package ru.orangesoftware.financisto.widget;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Editable;
import android.text.Spanned;
import android.text.style.ReplacementSpan;

/** Draw a comma after a digit without inserting a character into the numeric input. */
final class ThousandsSeparator extends ReplacementSpan {
    static void apply(Editable digits) {
        for (ThousandsSeparator span : digits.getSpans(0, digits.length(), ThousandsSeparator.class)) {
            digits.removeSpan(span);
        }
        for (int i = digits.length() - 4; i >= 0; i -= 3) {
            digits.setSpan(new ThousandsSeparator(), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    @Override
    public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt metrics) {
        return Math.round(paint.measureText(text, start, end) + paint.measureText(","));
    }

    @Override
    public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top,
                     int baseline, int bottom, Paint paint) {
        canvas.drawText(text, start, end, x, baseline, paint);
        canvas.drawText(",", x + paint.measureText(text, start, end), baseline, paint);
    }
}
