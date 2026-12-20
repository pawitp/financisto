package ru.orangesoftware.financisto.model;

import static ru.orangesoftware.financisto.db.DatabaseHelper.V_BLOTTER_FOR_ACCOUNT_WITH_SPLITS;

import android.content.Context;
import android.database.Cursor;

import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import ru.orangesoftware.financisto.datetime.DateUtils;
import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.db.DatabaseHelper.TransactionColumns;
import ru.orangesoftware.financisto.db.TransactionsTotalCalculator;
import ru.orangesoftware.financisto.db.UnableToCalculateRateException;
import ru.orangesoftware.financisto.rates.ExchangeRateProvider;
import ru.orangesoftware.financisto.utils.MyPreferences;

/**
 * Report data builder that considers filters in a given period.
 * @author Rodrigo
 * @author Abdsandryk
 */
public class ReportDataByPeriod {
	
	protected Context context;
	
	/*
	 * Period identifiers	 
	 */
	public static final int LAST_QUARTER_PERIOD = 3;
	public static final int LAST_HALF_YEAR_PERIOD = 6;
	public static final int LAST_9_MONTHS_PERIOD = 9;
	public static final int LAST_YEAR_PERIOD = 12;
	public static final int DEFAULT_PERIOD = 6;
	
	/**
	 * The number of months in the report period
	 */
	private int periodLength;
	
	/**
	 * First month of the report period
	 */
	private YearMonth startDate;
	
	/**
	 * The minimum monthly result in the report
	 */
	private double min = Double.POSITIVE_INFINITY;
	
	/**
	 * The maximum monthly result in the report
	 */
	private double max = Double.NEGATIVE_INFINITY;
	
	/**
	 * The absolute minimum monthly result in the report (modulus) 
	 */
	private double absMin = Double.POSITIVE_INFINITY;
	
	/**
	 * The absolute maximum monthly result in the report (modulus)
	 */
	private double absMax = Double.NEGATIVE_INFINITY;
	
	/**
	 * The minimum monthly result in the report
	 */
	private double minNonNull = Double.POSITIVE_INFINITY;
	
	/**
	 * The maximum monthly result in the report
	 */
	private double maxNonNull = Double.NEGATIVE_INFINITY;
	
	/**
	 * The absolute minimum monthly result in the report, excluding null values (zero)
	 */
	private double absMinNonNull = Double.POSITIVE_INFINITY;
	
	/**
	 * The absolute maximum monthly result in the report, excluding null values (zero)
	 */
	private double absMaxNonNull = Double.NEGATIVE_INFINITY;
	
	/**
	 * The sum of monthly results in the report
	 */
	private double sum = 0;
	
	/**
	 * The mean of monthly results in the report
	 */
	private double mean = 0;
	
	/**
	 * The mean of monthly results in the report, excluding months with null value (zero)
	 */
	private double meanNonNull = 0;
	
	/**
	 * The data points of the report (period x monthly result)
	 */
	private List<PeriodValue> values = new ArrayList<PeriodValue>();

	/**
	 * The first amount that could not be converted for want of an exchange rate
	 */
	private TotalError rateError;
	
	/**
	 * Monthly totals of the transactions whose filter column (account, category or project) is one
	 * of the given ids, in the given currency. Amounts in other currencies are converted at the rate
	 * on their date; one without a rate is left out and noted in {@link #getRateError()}. Like the
	 * other reports it counts split parts (not their parents) and both halves of a transfer, and
	 * leaves out transfers unless the preferences include them and accounts that are not included in
	 * totals. An account's own chart has all of its money in and out: transfers too, and whether
	 * or not the account is included in totals.
	 *
	 * @param startDate The first month of the report period
	 * @param periodLength The number of months in the report period
	 * @param currency The currency of the totals
	 * @param filterColumn The filtering column: from_account_id, category_id or project_id
	 * @param filterId The ids to match in the filtering column
	 * @param db Database adapter to query data
	 * @param rates Exchange rates, asked for only when an amount is in another currency
	 */
	public ReportDataByPeriod(Context context, YearMonth startDate, int periodLength, Currency currency, String filterColumn, int[] filterId,
							  DatabaseAdapter db, Supplier<ExchangeRateProvider> rates) {
		this.context = context;
		this.periodLength = periodLength;
		this.startDate = startDate;
		fillEmptyList(startDate, periodLength);

		StringBuilder where = new StringBuilder("category_id != -1 and datetime >= ? and datetime < ? and ")
				.append(filterColumn).append(" in (");
		List<String> args = new ArrayList<>();
		args.add(String.valueOf(DateUtils.startOfDay(startDate.atDay(1))));
		args.add(String.valueOf(DateUtils.startOfDay(startDate.plusMonths(periodLength).atDay(1))));
		for (int i = 0; i < filterId.length; i++) {
			where.append(i == 0 ? "?" : ",?");
			args.add(String.valueOf(filterId[i]));
		}
		where.append(")");
		boolean accountChart = TransactionColumns.from_account_id.name().equals(filterColumn);
		if (!accountChart) {
			where.append(" and from_account_is_include_into_totals = 1");
			if (!MyPreferences.isIncludeTransfersIntoReports(context)) {
				where.append(" and is_transfer = 0");
			}
		}
		// the columns TransactionsTotalCalculator.getAmountFromCursor reads, in its order
		String[] columns = {"datetime", "from_account_currency_id", "from_amount", "to_account_currency_id", "to_amount",
				"original_currency_id", "original_from_amount", "is_transfer"};
		double[] totals = new double[periodLength];
		try (Cursor c = db.db().query(V_BLOTTER_FOR_ACCOUNT_WITH_SPLITS, columns, where.toString(),
				args.toArray(new String[0]), null, null, "datetime")) {
			while (c.moveToNext()) {
				int month = (int) ChronoUnit.MONTHS.between(startDate, YearMonth.from(DateUtils.toLocalDate(c.getLong(0))));
				if (month < 0 || month >= periodLength) continue;
				try {
					// an amount in the chart's currency needs no rates (getAmountFromCursor returns it first)
					ExchangeRateProvider r = c.getLong(1) == currency.id ? null : rates.get();
					totals[month] += TransactionsTotalCalculator.getAmountFromCursor(db, c, currency, r, 0).doubleValue();
				} catch (UnableToCalculateRateException e) {
					if (rateError == null) rateError = TotalError.atDateRateError(e.fromCurrency, e.datetime);
				}
			}
		}
		for (int i = 0; i < periodLength; i++) {
			values.set(i, new PeriodValue(startDate.plusMonths(i), Math.round(totals[i])));
		}
		calculateStatistics();
	}

	/**
	 * @param filterId The id to match in the filtering column
	 * @see #ReportDataByPeriod(Context, YearMonth, int, Currency, String, int[], DatabaseAdapter, Supplier)
	 */
	public ReportDataByPeriod(Context context, YearMonth startDate, int periodLength, Currency currency, String filterColumn, int filterId,
							  DatabaseAdapter db, Supplier<ExchangeRateProvider> rates) {
		this(context, startDate, periodLength, currency, filterColumn, new int[]{filterId}, db, rates);
	}

	/** The first amount left out for want of an exchange rate, or null if every amount was converted. */
	public TotalError getRateError() {
		return rateError;
	}

	/**
	 * Fill the list of periodValues with the corresponding month and 0 for value.
	 * 
	 * @param startDate The first month of the period
	 * @param periodLength The number of months in the report period
	 */
	private void fillEmptyList(YearMonth startDate, int periodLength) {
		for(int index=0; index<periodLength; index++) {
			PeriodValue periodValue = new PeriodValue(startDate.plusMonths(index), 0);
			values.add(periodValue);
		}		
	}

	/** Min, max, sum and means of the monthly totals. */
	private void calculateStatistics() {
		// Generating statistics
		max = values.get(0).getValue();
		min = values.get(0).getValue();
		absMax = Math.abs(values.get(0).getValue());
		absMin = Math.abs(values.get(0).getValue());
		minNonNull = Double.POSITIVE_INFINITY;
		maxNonNull = Double.NEGATIVE_INFINITY;
		absMinNonNull = Double.POSITIVE_INFINITY;
		absMaxNonNull = Double.NEGATIVE_INFINITY;
		mean = 0;
		sum = 0;
		double res = 0;
		double absRes = 0;
		int nonNull = 0;

		for (int i=0; i<values.size(); i++) {
			res = values.get(i).getValue();
			absRes = Math.abs(res);
			if (res!=0) {
				nonNull++;
				maxNonNull = res>maxNonNull?res:maxNonNull;
				minNonNull = res<minNonNull?res:minNonNull;
				absMaxNonNull = absRes>absMaxNonNull?absRes:absMaxNonNull;
				absMinNonNull = absRes<absMinNonNull?absRes:absMinNonNull;
			}
			max = max>res?max:res;
			min = min<res?min:res;
			mean += res;
			absMax = absMax>absRes?absMax:absRes;
			absMin = absMin<absRes?absMin:absRes;
		}
		sum = mean;
		mean = sum/values.size();
		meanNonNull = sum/nonNull;
		if (nonNull==0) {
			// no date to plot - set data to display statistics
			minNonNull = 0;
			maxNonNull = 0;
			absMinNonNull = 0;
			absMaxNonNull = 0;
			meanNonNull = 0;
		}
	}
	
	/**
	 * @return The list of data points (month period and value)
	 */
	public List<PeriodValue> getPeriodValues() {
		return this.values;
	}

	/**
	 * @return The maximum monthly result in the report
	 */
	public double getMaxValue() {
		return max;
	}
	
	/**
	 * @return The absolute maximum monthly result in the report (modulus)
	 */
	public double getAbsoluteMaxValue() {
		return absMax;
	}
	
	/**
	 * @return  The maximum monthly result in the report (modulus), excluding null values (zero)
	 */
	public double getMaxExcludingNulls() {
		return maxNonNull;
	}
	
	/**
	 * @return  The absolute maximum monthly result in the report (modulus), excluding null values (zero)
	 */
	public double getAbsoluteMaxExcludingNulls() {
		return absMaxNonNull;
	}

	/**
	 * @return The mean of monthly results in the report
	 */
	public double getMean() {
		return mean;
	}
	
	/**
	 * @return The mean of monthly results in the report, excluding months with null values (zero)
	 */
	public double getMeanExcludingNulls() {
		return meanNonNull;
	}

	/**
	 * @return The minimum monthly result in the report
	 */
	public double getMinValue() {
		return min;
	}

	/**
	 * @return  The absolute minimum monthly result in the report (modulus)
	 */
	public double getAbsoluteMinValue() {
		return absMin;
	}
	
	/**
	 * @return  The minimum monthly result in the report (modulus), excluding null values (zero)
	 */
	public double getMinExcludingNulls() {
		return minNonNull;
	}
	
	/**
	 * @return  The absolute minimum monthly result in the report (modulus), excluding null values (zero)
	 */
	public double getAbsoluteMinExcludingNulls() {
		return absMinNonNull;
	}
	
	/**
	 * @return The sum of monthly results in the report
	 */
	public double getSum() {
		return sum;
	}	

}
