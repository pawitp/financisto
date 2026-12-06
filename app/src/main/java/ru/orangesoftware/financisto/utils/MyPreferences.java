package ru.orangesoftware.financisto.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.app.LocaleManager;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.preference.PreferenceManager;
import android.os.LocaleList;

import java.util.Collection;

import ru.orangesoftware.financisto.export.ImportExportException;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.rates.ExchangeRateProvider;
import ru.orangesoftware.financisto.rates.ExchangeRateProviderFactory;

public class MyPreferences {

    private static final String DROPBOX_AUTH_TOKEN = "dropbox_auth_token";
    private static final String DROPBOX_AUTHORIZE = "dropbox_authorize";
    private static final String ENTITY_SELECTOR_LIST = "list";
    private static final String ENTITY_SELECTOR_FILTER = "filter";

    public enum AccountSortOrder {
        SORT_ORDER_ASC("sortOrder", true),
        SORT_ORDER_DESC("sortOrder", false),
        NAME("title", true),
        LAST_TRANSACTION_ASC("lastTransactionDate", true),
        LAST_TRANSACTION_DESC("lastTransactionDate", false);

        public final String property;
        public final boolean asc;

        AccountSortOrder(String property, boolean asc) {
            this.property = property;
            this.asc = asc;
        }
    }

    public enum LocationsSortOrder {
        FREQUENCY("count", false),
        TITLE("title", true);

        public final String property;
        public final boolean asc;

        LocationsSortOrder(String property, boolean asc) {
            this.property = property;
            this.asc = asc;
        }
    }

    public enum TemplatesSortOrder {
        DATE("datetime", false),
        NAME("template_name", true),
        ACCOUNT("from_account", true);

        public final String property;
        public final boolean asc;

        TemplatesSortOrder(String property, boolean asc) {
            this.property = property;
            this.asc = asc;
        }
    }

    public enum BudgetsSortOrder {
        DATE("startDate", false),
        NAME("title", true),
        AMOUNT("amount", false);

        public final String property;
        public final boolean asc;

        BudgetsSortOrder(String property, boolean asc) {
            this.property = property;
            this.asc = asc;
        }
    }

    public enum StartupScreen {
        ACCOUNTS("accounts"),
        BLOTTER("blotter"),
        BUDGETS("budgets"),
        REPORTS("reports");

        public final String tag;

        StartupScreen(String tag) {
            this.tag = tag;
        }
    }

    public static AccountSortOrder getAccountSortOrder(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        String sortOrder = sharedPreferences.getString("sort_accounts", AccountSortOrder.SORT_ORDER_DESC.name());
        return AccountSortOrder.valueOf(sortOrder);
    }

    public static LocationsSortOrder getLocationsSortOrder(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        String sortOrder = sharedPreferences.getString("sort_locations", LocationsSortOrder.TITLE.name());
        if ("NAME".equals(sortOrder)) {
            sortOrder = "TITLE";
        }
        return LocationsSortOrder.valueOf(sortOrder);
    }

    public static TemplatesSortOrder getTemplatesSortOrder(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        String sortOrder = sharedPreferences.getString("sort_templates", TemplatesSortOrder.DATE.name());
        return TemplatesSortOrder.valueOf(sortOrder);
    }

    public static BudgetsSortOrder getBudgetsSortOrder(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        String sortOrder = sharedPreferences.getString("sort_budgets", BudgetsSortOrder.DATE.name());
        return BudgetsSortOrder.valueOf(sortOrder);
    }

    public static long getLastAccount(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getLong("last_account_id", -1);
    }

    public static void setLastAccount(Context context, long accountId) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        sharedPreferences.edit().putLong("last_account_id", accountId).commit();
    }

    public static boolean isRememberAccount(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getBoolean("remember_last_account", true);
    }

    public static boolean isRememberCategory(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getBoolean("remember_last_category", false);
    }

    public static boolean isRememberProject(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getBoolean("remember_last_project", false);
    }

    public static boolean isShowCategoryInTransferScreen(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getBoolean("ntsl_show_category_in_transfer", true);
    }

    public static boolean isShowPayee(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getBoolean("ntsl_show_payee", true);
    }

    public static boolean isShowPayeeInTransfers(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getBoolean("ntsl_show_payee_in_transfers", false);
    }

    public static boolean isShowCurrency(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getBoolean("ntsl_show_currency", true);
    }

    public static boolean isEnterCurrencyDecimalPlaces(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getBoolean("ntsl_enter_currency_decimal_places", true);
    }

    public static int getPayeeOrder(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return Integer.parseInt(sharedPreferences.getString("ntsl_show_payee_order", "1"));
    }

    public static boolean isOpenCalculatorForTemplates(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getBoolean("ntsl_open_calculator_for_template_transactions", true);
    }

    public static boolean isSetFocusOnAmountField(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context).getBoolean("ntsl_set_focus_on_amount_field", false);
    }

    public static boolean isPayeeSelectorList(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return ENTITY_SELECTOR_LIST.equals(sharedPreferences.getString("payee_selector", ENTITY_SELECTOR_FILTER));
    }

    public static boolean isProjectSelectorList(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return ENTITY_SELECTOR_LIST.equals(sharedPreferences.getString("project_selector", ENTITY_SELECTOR_FILTER));
    }

    /**
     * Get google docs user login registered on preferences
     */
    public static String getUserLogin(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getString("user_login", null);
    }

    /**
     * Get google docs user password registered on preferences
     */
    public static String getUserPassword(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getString("user_password", null);
    }

    /**
     * Get google docs backup folder registered on preferences
     */
    public static String getBackupFolder(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getString("backup_folder", null);
    }

    /**
     * Gets the string representing reference currency registered on preferences to display chart reports.
     *
     * @param context The activity context
     * @return The string representing the currency registered as a reference to display chart reports or null if not configured yet.
     */
    public static String getReferenceCurrencyTitle(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getString("report_reference_currency", "");
    }

    /**
     * Gets the reference currency registered on preferences to display chart reports.
     *
     * @param context The activity context
     * @return The currency registered as a reference to display chart reports or null if not configured yet.
     */
    public static Currency getReferenceCurrency(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);

        Collection<Currency> currencies = CurrencyCache.getAllCurrencies();
        Currency cur = null;
        try {
            String refCurrency = sharedPreferences.getString("report_reference_currency", null);
            if (currencies != null && currencies.size() > 0) {
                for (Currency currency : currencies) {
                    if (currency.title.equals(refCurrency)) cur = currency;
                }
            }
        } catch (Exception e) {
            return null;
        }
        return cur;
    }

    /**
     * Gets the period of reference (number of Months to display the 2D report) registered on preferences.
     *
     * @param context The activity context
     * @return The number of months registered as a period of reference to display chart reports or 0 if not configured yet.
     */
    public static int getPeriodOfReference(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        String p = sharedPreferences.getString("report_reference_period", "0");
        return Integer.parseInt(p);
    }

    /**
     * Gets the reference month.
     *
     * @param context The activity context.
     * @return The reference month that represents the end of the report period.
     */
    public static int getReferenceMonth(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        String month = sharedPreferences.getString("report_reference_month", "0");
        return Integer.parseInt(month);
    }

    /**
     * Gets the flag that indicates if the sub categories will be available individually in 2D report or not.
     *
     * @param context The activity context.
     * @return True if the sub categories shall be displayed in the Report 2D list of categories, false otherwise.
     */
    public static boolean includeSubCategoriesInReport(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getBoolean("report_include_sub_categories", true);
    }

    /**
     * Gets the flag that indicates if the list of filter ids will include No Filter (no category, no project or current location) or not.
     *
     * @param context The activity context.
     * @return True if no category, no project and current location shall be displayed in 2D Reports, false otherwise.
     */
    public static boolean includeNoFilterInReport(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getBoolean("report_include_no_filter", true);
    }

    /**
     * Get the flag that indicates if the category monthly result will consider the result of its sub categories or not.
     *
     * @param context The activity context.
     * @return True if the category result shall include the result of its categories, false otherwise.
     */
    public static boolean addSubCategoriesToSum(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getBoolean("report_add_sub_categories_result", false);
    }

    /**
     * Gets the flag that indicates if the statistics calculation will consider null values or not.
     *
     * @param context The activity context.
     * @return True if the null values shall impact the statistics, false otherwise.
     */
    public static boolean considerNullResultsInReport(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getBoolean("report_consider_null_results", true);
    }

    public static boolean isShowNote(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getBoolean("ntsl_show_note", true);
    }

    public static int getNoteOrder(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return Integer.parseInt(sharedPreferences.getString("ntsl_show_note_order", "3"));
    }

    public static boolean isShowProject(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getBoolean("ntsl_show_project", true);
    }

    public static int getProjectOrder(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return Integer.parseInt(sharedPreferences.getString("ntsl_show_project_order", "4"));
    }

    public static boolean isIncludeTransfersIntoReports(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getBoolean("include_transfers_into_reports", false);
    }

    public static boolean isShowRunningBalance(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getBoolean("show_running_balance", true);
    }

    private static final String DEFAULT = "default";

    /** Night mode for AppCompatDelegate from the "ui_theme" preference; dark unless chosen otherwise. */
    public static int getNightMode(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return nightMode(sharedPreferences.getString("ui_theme", "dark"));
    }

    public static int nightMode(String theme) {
        switch (theme) {
            case "light":
                return AppCompatDelegate.MODE_NIGHT_NO;
            case "system":
                return AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
            default:
                return AppCompatDelegate.MODE_NIGHT_YES;
        }
    }
    private static final String UI_LANGUAGE = "ui_language";

    /**
     * Moves the language chosen in older versions (stored in preferences and applied by
     * wrapping every context) to the platform's per-app language setting.
     */
    public static void migrateUiLanguage(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        if (!sharedPreferences.contains(UI_LANGUAGE)) {
            return;
        }
        String locale = sharedPreferences.getString(UI_LANGUAGE, DEFAULT);
        LocaleManager localeManager = context.getSystemService(LocaleManager.class);
        if (!DEFAULT.equals(locale) && localeManager.getApplicationLocales().isEmpty()) {
            localeManager.setApplicationLocales(LocaleList.forLanguageTags("no-NB".equals(locale) ? "nb" : locale));
        }
        sharedPreferences.edit().remove(UI_LANGUAGE).apply();
    }

    public static String getUiLanguage(Context context) {
        LocaleList locales = context.getSystemService(LocaleManager.class).getApplicationLocales();
        return locales.isEmpty() ? DEFAULT : locales.get(0).toLanguageTag();
    }

    public static void setUiLanguage(Context context, String locale) {
        context.getSystemService(LocaleManager.class).setApplicationLocales(DEFAULT.equals(locale)
                ? LocaleList.getEmptyLocaleList()
                : LocaleList.forLanguageTags(locale));
    }

    public static boolean isAutoBackupEnabled(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getBoolean("auto_backup_enabled", false);
    }

    public static int getAutoBackupTime(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getInt("auto_backup_time", 600);
    }

    public static boolean isCollapseBlotterButtons(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getBoolean("collapse_blotter_buttons", false);
    }

    public static boolean shouldRebuildRunningBalance(Context context) {
        // bump the suffix to force one more rebuild after fixing a bug which corrupted running balances
        // (2: reconciling a split transaction added running balance rows for its splits;
        //  3: transactions at the same time were not kept in transaction id order)
        return getOneTimeFlag(context, "should_rebuild_running_balance_3");
    }

    public static boolean shouldUpdateHomeCurrency(Context context) {
        return getOneTimeFlag(context, "should_update_home_currency");
    }

    public static boolean shouldUpdateAccountsLastTransactionDate(Context context) {
        return getOneTimeFlag(context, "should_update_accounts_last_transaction_date");
    }

    private static boolean getOneTimeFlag(Context context, String name) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        boolean result = sharedPreferences.getBoolean(name, true);
        if (result) {
            sharedPreferences.edit().putBoolean(name, false).commit();
        }
        return result;
    }

    public static String getDatabaseBackupFolder(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getString("database_backup_folder", "");
    }

    public static void setDatabaseBackupFolder(Context context, String databaseBackupFolder) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        sharedPreferences.edit().putString("database_backup_folder", databaseBackupFolder).commit();
    }

    public static String getDatabaseBackupFolderUri(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getString("database_backup_folder_uri", null);
    }

    public static void setDatabaseBackupFolderUri(Context context, String folderUri) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        sharedPreferences.edit().putString("database_backup_folder_uri", folderUri).commit();
    }

    public static String[] getReportPreferences(Context context) {
        String[] preferences = new String[7];
        preferences[0] = getReferenceCurrencyTitle(context);
        preferences[1] = Integer.toString(getPeriodOfReference(context));
        preferences[2] = Integer.toString(getReferenceMonth(context));
        preferences[3] = Boolean.toString(considerNullResultsInReport(context));
        preferences[4] = Boolean.toString(includeNoFilterInReport(context));
        preferences[5] = Boolean.toString(includeSubCategoriesInReport(context));
        preferences[6] = Boolean.toString(addSubCategoriesToSum(context));
        return preferences;
    }

    public static boolean isQuickMenuEnabledForAccount(Context context) {
        return getBoolean(context, "quick_menu_account_enabled", true);
    }

    public static boolean isQuickMenuEnabledForTransaction(Context context) {
        return getBoolean(context, "quick_menu_transaction_enabled", true);
    }

    public static String getDropboxAuthToken(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getString(DROPBOX_AUTH_TOKEN, null);
    }

    public static void storeDropboxKeys(Context context, String sessionToken) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        SharedPreferences.Editor e = sharedPreferences.edit();
        e.putString(DROPBOX_AUTH_TOKEN, sessionToken);
        e.putBoolean(DROPBOX_AUTHORIZE, true);
        e.apply();
    }

    public static void removeDropboxKeys(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        SharedPreferences.Editor e = sharedPreferences.edit();
        e.remove(DROPBOX_AUTH_TOKEN);
        e.remove(DROPBOX_AUTHORIZE);
        e.apply();
    }

    public static boolean isDropboxAuthorized(Context context) {
        return getBoolean(context, DROPBOX_AUTHORIZE, false);
    }

    public static boolean isDropboxUploadBackups(Context context) {
        return isDropboxAuthorized(context) && getBoolean(context, "dropbox_upload_backup", false);
    }

    public static boolean isDropboxUploadAutoBackups(Context context) {
        return isDropboxAuthorized(context) && getBoolean(context, "dropbox_upload_autobackup", false);
    }

    public static boolean isUseHierarchicalCategorySelector(Context context) {
        return getBoolean(context, "use_hierarchical_category_selector", true);
    }

    public static boolean isAutoSelectChildCategory(Context context) {
        return getBoolean(context, "hierarchical_category_selector_select_child_immediately", true);
    }

    public static boolean isSeparateIncomeExpense(Context context) {
        return getBoolean(context, "hierarchical_category_selector_income_expense", false);
    }

    public static boolean isShowAccountLastTransactionDate(Context context) {
        return getBoolean(context, "show_account_last_transaction_date", true);
    }

    public static boolean isHideClosedAccounts(Context context) {
        return getBoolean(context, "hide_closed_accounts", false);
    }

    public static boolean isPinHapticFeedbackEnabled(Context context) {
        return getBoolean(context, "pin_protection_haptic_feedback", true);
    }

    public static StartupScreen getStartupScreen(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        String screen = sharedPreferences.getString("startup_screen", StartupScreen.ACCOUNTS.name());
        return StartupScreen.valueOf(screen);
    }

    public static ExchangeRateProvider createExchangeRatesProvider(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        ExchangeRateProviderFactory factory = getExchangeRateProviderFactory(sharedPreferences);
        return factory.createProvider(sharedPreferences);
    }

    private static ExchangeRateProviderFactory getExchangeRateProviderFactory(SharedPreferences sharedPreferences) {
        String provider = sharedPreferences.getString("exchange_rate_provider", ExchangeRateProviderFactory.freeCurrency.name());
        if ("flowzr".equals(provider)) provider = ExchangeRateProviderFactory.freeCurrency.name();
        return ExchangeRateProviderFactory.valueOf(provider);
    }

    public static boolean isOpenExchangeRatesProviderSelected(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return getExchangeRateProviderFactory(sharedPreferences) == ExchangeRateProviderFactory.openexchangerates;
    }

    private static boolean getBoolean(Context context, String name, boolean defaultValue) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getBoolean(name, defaultValue);
    }

    public static long getLastAutobackupCheck(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getLong("last_autobackup_check", 0);
    }

    public static void updateLastAutobackupCheck(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        sharedPreferences.edit().putLong("last_autobackup_check", System.currentTimeMillis()).apply();
    }

    public static boolean isAutoBackupReminderEnabled(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getBoolean("auto_backup_reminder_enabled", true);
    }

    public static boolean isAutoBackupWarningEnabled(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return sharedPreferences.getBoolean("auto_backup_warning_enabled", true);
    }

    public static void notifyAutobackupFailed(Context context, Exception e) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        sharedPreferences.edit()
                .putBoolean("auto_backup_failed_notify", isAutoBackupWarningEnabled(context))
                .putString("auto_backup_failed_error", messageForException(context, e))
                .putLong("auto_backup_failed_timestamp", System.currentTimeMillis())
                .apply();
    }

    private static String messageForException(Context context, Exception e) {
        if (e instanceof ImportExportException) {
            ImportExportException importExportException = (ImportExportException) e;
            String message = context.getString(importExportException.errorResId);
            if (e.getCause() != null) {
                message += " - " + e.getCause().getMessage();
            }
            return message;
        } else {
            return e.getMessage();
        }
    }

    public static void notifyAutobackupSucceeded(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        sharedPreferences.edit().putBoolean("auto_backup_failed_notify", false).apply();
    }

    public static AutobackupStatus getAutobackupStatus(Context context) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        return new AutobackupStatus(
                sharedPreferences.getBoolean("auto_backup_failed_notify", false),
                sharedPreferences.getString("auto_backup_failed_error", null),
                sharedPreferences.getLong("auto_backup_failed_timestamp", 0)
        );
    }

    public static class AutobackupStatus {
        public final boolean notify;
        public final String errorMessage;
        public final long timestamp;

        private AutobackupStatus(boolean notify, String errorMessage, long timestamp) {
            this.notify = notify;
            this.errorMessage = errorMessage;
            this.timestamp = timestamp;
        }
    }

}
