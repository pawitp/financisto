# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Overview

Financisto is an Android personal finance tracker written in Java using traditional Android patterns. The codebase is approximately 15 years old and uses some deprecated patterns but remains functional.

## Common Development Commands

### Building and Testing
```bash
# Build the app
./gradlew build

# Run unit tests
./gradlew test

# Run connected tests (requires device/emulator)
./gradlew connectedAndroidTest

# Clean build
./gradlew clean

# Install debug APK to connected device
./gradlew installDebug
```

### Code Quality
- No specific linting configured beyond Android defaults
- Tests are in `app/src/test/java/` for unit tests and use JUnit 4 with Robolectric

## Architecture Overview

### Core Structure
- **Main Package**: `ru.orangesoftware.financisto`
- **Activities**: Traditional Activity-based UI in `activity/` package
- **Models**: Plain Java objects with JPA-style annotations in `model/` package
- **Database**: Custom lightweight ORM in `orb/` package with SQLite backend
- **Data Access**: `DatabaseAdapter` class provides main data operations

### Key Components
1. **Custom ORM (`orb/` package)**
   - Uses reflection-based entity mapping similar to JPA
   - Query building with `Query`, `Expression`, `Criteria` classes
   - SQLite backend with schema versioning (current version 218)

2. **Main UI Flow**
   - `MainActivity` with 5 tabs (Accounts, Blotter, Budgets, Reports, Menu): fragment pages in a `ViewPager2` (swipe or tap a `TabLayout` tab); only the page on screen is resumed
   - RecyclerView lists; item menus are anchored action popups (`view/ActionPopup`) that keep the old quick-action grid positions. Framework `PopupMenu`s (long-press lists, the accounts ⋮ menu) get the same card through `AppPopupMenu` in the theme
   - Home screen shortcuts (long press on the launcher icon, `res/xml/shortcuts.xml`): New transaction and New transfer open their forms in their own task; Save goes on to the Blotter in the main task (`MainActivity.showBlotter`), unless another screen is open over the tabs there, which then comes back as it was, with a "saved" toast. The form's own task leaves Recents when it closes (`autoRemoveFromRecents`). They are static and name the applicationId as `targetPackage`
   - The accounts list hides closed accounts with a zero balance unless "Show all closed accounts" is ticked in its ⋮ menu; the choice is not saved in the settings
   - ViewBinding for fixed layouts; the form node builder (`ActivityLayout`, `NodeInflater`) still uses `findViewById`
   - Transaction, transfer and split editors share one shape: the amount heads the form (Expense/Income in the title bar), then account and category tiles, the note and project tiles (`EditorChoices`: the most used in the last 500 entries, with "List ›" for all). The forms save a transaction, and each split part that is not a transfer, only with a category (with none defined yet, "New category…" replaces "List ›"); transfers have none. Split parts are edited inline as rows. The forms save their own values for recreation (`readForm`, `split_form`); the paired amount inputs and the rate field skip view-state restore because their child ids repeat. A new entry or split part opens with the keyboard on the amount; an existing one does not
   - Icons are vector drawables from Material Icons or Material Symbols, filled with `@color/ui_icon` and usually tinted where used; no bitmap icons and no `@android:drawable` icons. Popup and Menu-tab icons are filled Material Icons (the user found the outlined Symbols too bare)
   - Bottom button bars (`@style/ButtonBar`) follow Material order: the way out (Cancel, Close) first, the main action (Save, OK, Apply) last, styled `@style/AppButton.Primary`. A last button that only leads elsewhere (Edit) stays neutral

3. **Component Communication**
   - Direct callbacks between components (no event bus)
   - Background work goes through `jobs/Jobs`, a ViewModel of keyed jobs (`Jobs.of(fragment or activity).start(key, job)`, `observe(key, owner, listener)`). Results arrive as LiveData, so a screen that is recreated gets a running job's result once. A job gets the application context and its own `DatabaseAdapter` connection from `JobContext`; it must not touch views or the screen. `BusyJobListener` shows the busy dialog
   - Pickers and autocomplete use list adapters of entities (`MyEntityAdapter`, `CategoryListAdapter`, `CategoryFilterAdapter`), not cursors. `Transaction` is Parcelable (split parts in intents and saved state)

### Financial Features
- Multi-currency support with exchange rates
- Exchange rates (`rates/`): Refresh on the Exchange rates screen saves today's rates for every pair of currencies, then `MissingRates` fills in the past dates whose transactions reports convert to the home currency (no transfers and no amounts entered in the home currency; accounts left out of totals count, as budgets include them) and never replaces a saved rate. The two have separate provider settings: today's from Frankfurter (default, no key), OpenExchangeRates or FreeCurrency; past from Frankfurter (one request a year of dates) or OpenExchangeRates (one request a date, within the monthly quota). `RefreshResult` words the outcome: rates to the home currency only, a rate missing from the last 7 days is not mentioned (it may not be published yet). A rate belongs to a day: it is saved at local midnight, and reading, editing and deleting go by `ExchangeRate.savedDay`, so it stays on its day after a change of time zone
- Split transactions and transfers. `running_balance` holds one row per account for a split (under the parent), plus the target account's row for a transfer part. With a filter the blotter lists split parts (`v_blotter_flatsplits`); each part shows the balance after itself: the split's balance minus the parts with a higher id
- Budgeting with period tracking. A budget in a currency counts every account and converts each transaction to its currency at the rate on the transaction's date (`DatabaseAdapter.fetchBudgetTotal`; a missing rate shows N/A); a budget for one account counts only that account
- By-period charts (`Report2DChartActivity`, `view/Report2DChartView`, `model/ReportDataByPeriod`): monthly totals of one account, category or project as columns. They read `v_blotter_for_account_with_splits` like the bar reports and convert to the report currency at the rate on each transaction's date (a missing rate leaves the amount out, with a note). An account's chart is in its own currency
- Reports never count transfers, transfer split parts included; there is no setting for it (the old "Transfers into reports" preference is gone)
- Cloud backup (Dropbox)
- Unused features with no UI, whose tables and columns stay as they are: payees (suggestions refuse one; old rows keep their `payee_id`), transaction templates, category attributes (the transaction form saves back the values it loaded), and an account's card number, credit limit and statement closing and payment days. Reconciling (`status`) is kept
- Sync to server (`sync/` package): one-way, from the phone to a server the user names in Settings. SQLite triggers log changed keys in `sync_log` (only while sync is on); `SyncEngine` sends a full copy, then batches. Sign-in is OAuth (PKCE, public client) with the issuer discovered from the server. The repository is public: never build in any server address, issuer or client id. Protocol: `docs/sync-protocol.md`
- Suggested changes from other apps (`suggest/` package, `SuggestionActivity`): an allowed app (asked once, remembered by package and signing certificate) sends a batch of additions, edits and deletions; the user ticks which to apply, and nothing is written until Apply. Edits and deletions carry the values the app saw and are refused if the transaction changed. Format: `docs/suggestions.md`

## Important Files

### Configuration
- `app/build.gradle` - Main Android build configuration
- `gradle/libs.versions.toml` - Version catalog for plugins and dependencies
- `app/src/main/AndroidManifest.xml` - App manifest with permissions and components
- `app/proguard-rules.pro` - R8 rules for the minified release build (the ORM needs entity class and field names)

### Core Classes
- `FinancistoApp.java` - Main application class with DI setup
- `MainActivity.java` - Main tabbed interface
- `DatabaseAdapter.java` - Primary data access layer  
- `DatabaseHelper.java` - SQLite schema and migrations
- `EntityManager.java` - Custom ORM core functionality

### Model Classes
Key entities in `model/` package:
- `Transaction` - Core financial transaction
- `Account` - Financial account (bank, cash, etc.)
- `Category` - Transaction categorization with hierarchy
- `Currency` - Multi-currency support
- `Budget` - Budget tracking

## Development Notes

### Database Migrations
- Schema versions managed in `DatabaseHelper.java`
- Current schema version: 218
- Migration scripts handle upgrades from version to version

### Testing Strategy
- Unit tests use JUnit 4 with Robolectric for Android components
- Test builders available for entities (`AccountBuilder`, `TransactionBuilder`)
- Database tests verify CRUD operations and calculations

### Key Dependencies
- AndroidX AppCompat, Material 3 Components, RecyclerView, WorkManager
- Dropbox SDK and OkHttp for cloud backup
- Robolectric for Android unit testing

### Platform
- Gradle 9.9, Android Gradle Plugin 9.5, Java 17
- Minimum API level 33, target API level 36, compile API level 37
- Resource ids are not final, so code compares `R.id` values with `if`/`else` rather than `switch`
