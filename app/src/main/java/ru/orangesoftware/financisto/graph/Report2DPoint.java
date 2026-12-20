package ru.orangesoftware.financisto.graph;

import java.time.YearMonth;

import ru.orangesoftware.financisto.model.PeriodValue;

/**
 * Point data to plot in Report 2D charts.
 * @author Abdsandryk
 */
public class Report2DPoint {

	protected PeriodValue pointData;

	/**
	 * Default constructor.
	 * @param month The month of reference.
	 * @param value The result value in the reference month.
	 */
	public Report2DPoint(YearMonth month, double value) {
		this.pointData = new PeriodValue(month, value);
	}

	/**
	 * Default constructor.
	 * @param pv PeriodValue object.
	 */
	public Report2DPoint(PeriodValue pv) {
		this.pointData = pv;
	}

	/**
	 * @return The PeriodValue point data.
	 */
	public PeriodValue getPointData() {
		return pointData;
	}

}
