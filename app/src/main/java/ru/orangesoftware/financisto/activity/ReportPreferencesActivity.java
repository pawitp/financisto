package ru.orangesoftware.financisto.activity;

/*******************************************************************************
 * Copyright (c) 2010 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 *
 * Contributors:
 *     Abdsandryk Souza
 *     Rodrigo Sousa
 *******************************************************************************/

import android.app.AlertDialog;
import android.content.Context;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;

import java.util.Collection;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.utils.CurrencyCache;
import ru.orangesoftware.financisto.utils.MyPreferences;
import ru.orangesoftware.financisto.utils.PreferenceUtils;

public class ReportPreferencesActivity extends AppCompatActivity {

	@Override
	protected void attachBaseContext(Context base) {
		super.attachBaseContext(MyPreferences.switchLocale(base));
	}

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		if (savedInstanceState == null) {
			getSupportFragmentManager().beginTransaction()
					.replace(android.R.id.content, new ReportPreferencesFragment())
					.commit();
		}
	}

	public static class ReportPreferencesFragment extends PreferenceFragmentCompat {

		private static final String KEY_REFERENCE_CURRENCY = "report_reference_currency";

		@Override
		public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
			setPreferencesFromResource(R.xml.report_preferences, rootKey);
			PreferenceUtils.removeIconSpace(getPreferenceScreen());
			Preference pReportReferenceCurrency = findPreference(KEY_REFERENCE_CURRENCY);
			if (pReportReferenceCurrency != null) {
				pReportReferenceCurrency.setOnPreferenceClickListener(this::showChoiceList);
			}
		}

		/**
		 * Popup currencies options.
		 */
		private boolean showChoiceList(Preference preference) {
			String selectedCurrencyTitle = MyPreferences.getReferenceCurrencyTitle(requireContext());
			Collection<Currency> currenciesList = CurrencyCache.getAllCurrencies();
			String[] currencies = new String[currenciesList.size()];
			int selectedIndex = -1;
			int i = 0;
			for (Currency c : currenciesList) {
				if (c.title.equals(selectedCurrencyTitle)) {
					selectedIndex = i;
				}
				currencies[i++] = c.title;
			}
			int[] selected = {selectedIndex};
			new AlertDialog.Builder(requireContext())
					.setTitle(R.string.report_reference_currency)
					.setSingleChoiceItems(currencies, selectedIndex, (dialog, which) -> selected[0] = which)
					.setPositiveButton(R.string.ok, (dialog, which) -> {
						if (selected[0] >= 0 && preference.callChangeListener(currencies[selected[0]])) {
							preference.getSharedPreferences().edit()
									.putString(KEY_REFERENCE_CURRENCY, currencies[selected[0]])
									.apply();
						}
					})
					.show();
			return true;
		}
	}
}
