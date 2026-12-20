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
package ru.orangesoftware.financisto.graph;

import ru.orangesoftware.financisto.R;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.View;

public class GraphWidget extends View {

	private final int zeroColor;
	private final int zeroLineColor;

	private final int positiveColor;
	private final int negativeColor;	
	private final int positiveLineColor = Color.argb(255, 124, 198, 35);
	private final int negativeLineColor = Color.argb(255, 239, 156, 0);	
	
	private GraphUnit unit;
    private android.graphics.drawable.Drawable icon;

	private long maxAmount;
	private long maxAmountWidth;

	public GraphWidget(Context context) {
		super(context);		
		Resources r = context.getResources();
		positiveColor = r.getColor(R.color.positive_amount, null);
		negativeColor = r.getColor(R.color.negative_amount, null);
		zeroColor = r.getColor(R.color.zero_amount, null);
		zeroLineColor = zeroColor;		
	}

	public void setUnit(GraphUnit unit, long maxAmount, long maxAmountWidth) {
		this.unit = unit;
        icon = unit.icon == null ? null : unit.icon.drawable(getContext());
		this.maxAmount = maxAmount;
		this.maxAmountWidth = maxAmountWidth;
		requestLayout();
		invalidate();
	}

	@Override
	protected void onDraw(Canvas canvas) {
		if (unit == null) {
			return;
		}
		GraphStyle style = this.unit.style;
		int x = getPaddingLeft()+style.indent;
		int y = getPaddingTop();
		int w = getWidth()-getPaddingLeft()-getPaddingRight()-style.indent;
		GraphUnit u = this.unit;
		String name = u.name;
		// The name row is as tall as the icon; the icon and the capitals of the name share its centre
		int rowHeight = nameRowHeight(style);
		int textX = x;
		if (icon != null) {
			// Material icons leave 2/24 of their box empty on each side: start the glyph where the bars start
			int inset = rowHeight / 12;
			icon.setBounds(x - inset, y, x - inset + rowHeight, y + rowHeight);
			icon.draw(canvas);
			textX += rowHeight - inset + style.textDy;
		}
		canvas.drawText(name, textX, y + (rowHeight + style.nameHeight) / 2f, style.namePaint);
		y += rowHeight + style.textDy;
		for (Amount a : u) {
			long amount = a.amount;
			int lineWidth = Math.max(1, (int)(1.0*Math.abs(amount)/maxAmount*(w-style.textDy-maxAmountWidth)));
			style.linePaint.setColor(amount == 0 ? zeroLineColor : (amount > 0 ? positiveLineColor : negativeLineColor));
			canvas.drawRect(x, y, x+lineWidth, y+style.lineHeight, style.linePaint);
			style.amountPaint.setColor(amount == 0 ? zeroColor : (amount > 0 ? positiveColor : negativeColor));
			canvas.drawText(a.getAmountText(), 
					x+lineWidth+style.textDy+a.amountTextWidth/2, 
					y+style.lineHeight/2+style.amountHeight/2, 
					style.amountPaint);
			y += style.lineHeight+style.dy;
		}
	}

	@Override
	protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
		if (unit == null) {
			setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), 0);
			return;
		}
		GraphStyle style = this.unit.style;
		int specWidth = MeasureSpec.getSize(widthMeasureSpec);
		int h = 0;
		h += nameRowHeight(style) + style.textDy;
		h += (style.lineHeight+style.dy)*unit.size();
		setMeasuredDimension(specWidth, getPaddingTop()+h+getPaddingBottom());
	}

	private static int nameRowHeight(GraphStyle style) {
		return style.nameHeight + 2 * style.textDy;
	}

}
