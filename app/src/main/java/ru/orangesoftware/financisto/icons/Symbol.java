package ru.orangesoftware.financisto.icons;

import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;

import ru.orangesoftware.financisto.R;

public enum Symbol {
    CREDIT_CARD("credit_card", R.drawable.symbol_credit_card, R.string.entity_symbol_credit_card, R.string.entity_group_money),
    CONTACTLESS("contactless", R.drawable.symbol_contactless, R.string.entity_symbol_contactless, R.string.entity_group_money),
    ACCOUNT_BALANCE("account_balance", R.drawable.symbol_account_balance, R.string.entity_symbol_account_balance, R.string.entity_group_money),
    WALLET("wallet", R.drawable.symbol_wallet, R.string.entity_symbol_wallet, R.string.entity_group_money),
    PAYMENTS("payments", R.drawable.symbol_payments, R.string.entity_symbol_payments, R.string.entity_group_money),
    SHOW_CHART("show_chart", R.drawable.symbol_show_chart, R.string.entity_symbol_show_chart, R.string.entity_group_money),
    PIE_CHART("pie_chart", R.drawable.symbol_pie_chart, R.string.entity_symbol_pie_chart, R.string.entity_group_money),
    DESCRIPTION("description", R.drawable.symbol_description, R.string.entity_symbol_description, R.string.entity_group_money),
    SAVINGS("savings", R.drawable.symbol_savings, R.string.entity_symbol_savings, R.string.entity_group_money),
    CURRENCY_BITCOIN("currency_bitcoin", R.drawable.symbol_currency_bitcoin, R.string.entity_symbol_currency_bitcoin, R.string.entity_group_money),
    PERCENT("percent", R.drawable.symbol_percent, R.string.entity_symbol_percent, R.string.entity_group_money),
    SOUTH_WEST("south_west", R.drawable.symbol_south_west, R.string.entity_symbol_south_west, R.string.entity_group_money),
    RECEIPT_LONG("receipt_long", R.drawable.symbol_receipt_long, R.string.entity_symbol_receipt_long, R.string.entity_group_money),
    REDEEM("redeem", R.drawable.symbol_redeem, R.string.entity_symbol_redeem, R.string.entity_group_money),
    ACCOUNT_BALANCE_WALLET("account_balance_wallet", R.drawable.symbol_account_balance_wallet, R.string.entity_symbol_account_balance_wallet, R.string.entity_group_money),
    RESTAURANT("restaurant", R.drawable.symbol_restaurant, R.string.entity_symbol_restaurant, R.string.entity_group_everyday),
    SHOPPING_CART("shopping_cart", R.drawable.symbol_shopping_cart, R.string.entity_symbol_shopping_cart, R.string.entity_group_everyday),
    SHOPPING_BAG("shopping_bag", R.drawable.symbol_shopping_bag, R.string.entity_symbol_shopping_bag, R.string.entity_group_everyday),
    LOCAL_CAFE("local_cafe", R.drawable.symbol_local_cafe, R.string.entity_symbol_local_cafe, R.string.entity_group_everyday),
    MEDICATION("medication", R.drawable.symbol_medication, R.string.entity_symbol_medication, R.string.entity_group_everyday),
    FITNESS_CENTER("fitness_center", R.drawable.symbol_fitness_center, R.string.entity_symbol_fitness_center, R.string.entity_group_everyday),
    LOCAL_GAS_STATION("local_gas_station", R.drawable.symbol_local_gas_station, R.string.entity_symbol_local_gas_station, R.string.entity_group_everyday),
    SCHOOL("school", R.drawable.symbol_school, R.string.entity_symbol_school, R.string.entity_group_everyday),
    PETS("pets", R.drawable.symbol_pets, R.string.entity_symbol_pets, R.string.entity_group_everyday),
    CHILD_CARE("child_care", R.drawable.symbol_child_care, R.string.entity_symbol_child_care, R.string.entity_group_everyday),
    TRANSIT_TICKET("transit_ticket", R.drawable.symbol_transit_ticket, R.string.entity_symbol_transit_ticket, R.string.entity_group_travel),
    TRAIN("train", R.drawable.symbol_train, R.string.entity_symbol_train, R.string.entity_group_travel),
    DIRECTIONS_BUS("directions_bus", R.drawable.symbol_directions_bus, R.string.entity_symbol_directions_bus, R.string.entity_group_travel),
    DIRECTIONS_CAR("directions_car", R.drawable.symbol_directions_car, R.string.entity_symbol_directions_car, R.string.entity_group_travel),
    FLIGHT("flight", R.drawable.symbol_flight, R.string.entity_symbol_flight, R.string.entity_group_travel),
    LUGGAGE("luggage", R.drawable.symbol_luggage, R.string.entity_symbol_luggage, R.string.entity_group_travel),
    TWO_WHEELER("two_wheeler", R.drawable.symbol_two_wheeler, R.string.entity_symbol_two_wheeler, R.string.entity_group_travel),
    DIRECTIONS_BIKE("directions_bike", R.drawable.symbol_directions_bike, R.string.entity_symbol_directions_bike, R.string.entity_group_travel),
    HOTEL("hotel", R.drawable.symbol_hotel, R.string.entity_symbol_hotel, R.string.entity_group_travel),
    LOCAL_TAXI("local_taxi", R.drawable.symbol_local_taxi, R.string.entity_symbol_local_taxi, R.string.entity_group_travel),
    DIRECTIONS_WALK("directions_walk", R.drawable.symbol_directions_walk, R.string.entity_symbol_directions_walk, R.string.entity_group_travel),
    HOME("home", R.drawable.symbol_home, R.string.entity_symbol_home, R.string.entity_group_home),
    BOLT("bolt", R.drawable.symbol_bolt, R.string.entity_symbol_bolt, R.string.entity_group_home),
    WATER_DROP("water_drop", R.drawable.symbol_water_drop, R.string.entity_symbol_water_drop, R.string.entity_group_home),
    WIFI("wifi", R.drawable.symbol_wifi, R.string.entity_symbol_wifi, R.string.entity_group_home),
    MOBILE_2("mobile_2", R.drawable.symbol_mobile_2, R.string.entity_symbol_mobile_2, R.string.entity_group_home),
    CHAIR("chair", R.drawable.symbol_chair, R.string.entity_symbol_chair, R.string.entity_group_home),
    BUILD("build", R.drawable.symbol_build, R.string.entity_symbol_build, R.string.entity_group_home),
    CLEANING_SERVICES("cleaning_services", R.drawable.symbol_cleaning_services, R.string.entity_symbol_cleaning_services, R.string.entity_group_home),
    LOCAL_LAUNDRY_SERVICE("local_laundry_service", R.drawable.symbol_local_laundry_service, R.string.entity_symbol_local_laundry_service, R.string.entity_group_home),
    SECURITY("security", R.drawable.symbol_security, R.string.entity_symbol_security, R.string.entity_group_home),
    MOVIE("movie", R.drawable.symbol_movie, R.string.entity_symbol_movie, R.string.entity_group_leisure),
    SPORTS_ESPORTS("sports_esports", R.drawable.symbol_sports_esports, R.string.entity_symbol_sports_esports, R.string.entity_group_leisure),
    HEADPHONES("headphones", R.drawable.symbol_headphones, R.string.entity_symbol_headphones, R.string.entity_group_leisure),
    SPORTS_SOCCER("sports_soccer", R.drawable.symbol_sports_soccer, R.string.entity_symbol_sports_soccer, R.string.entity_group_leisure),
    PHOTO_CAMERA("photo_camera", R.drawable.symbol_photo_camera, R.string.entity_symbol_photo_camera, R.string.entity_group_leisure),
    CELEBRATION("celebration", R.drawable.symbol_celebration, R.string.entity_symbol_celebration, R.string.entity_group_leisure),
    PARK("park", R.drawable.symbol_park, R.string.entity_symbol_park, R.string.entity_group_leisure),
    MENU_BOOK("menu_book", R.drawable.symbol_menu_book, R.string.entity_symbol_menu_book, R.string.entity_group_leisure),
    THEATER_COMEDY("theater_comedy", R.drawable.symbol_theater_comedy, R.string.entity_symbol_theater_comedy, R.string.entity_group_leisure),
    BEACH_ACCESS("beach_access", R.drawable.symbol_beach_access, R.string.entity_symbol_beach_access, R.string.entity_group_leisure),
    CATEGORY("category", R.drawable.symbol_category, R.string.entity_symbol_category, R.string.entity_group_other),
    LABEL("label", R.drawable.symbol_label, R.string.entity_symbol_label, R.string.entity_group_other),
    FAVORITE("favorite", R.drawable.symbol_favorite, R.string.entity_symbol_favorite, R.string.entity_group_other),
    WORK("work", R.drawable.symbol_work, R.string.entity_symbol_work, R.string.entity_group_other),
    STAR("star", R.drawable.symbol_star, R.string.entity_symbol_star, R.string.entity_group_other),
    VOLUNTEER_ACTIVISM("volunteer_activism", R.drawable.symbol_volunteer_activism, R.string.entity_symbol_volunteer_activism, R.string.entity_group_other),
    PUBLIC("public", R.drawable.symbol_public, R.string.entity_symbol_public, R.string.entity_group_other),
    GROUP("group", R.drawable.symbol_group, R.string.entity_symbol_group, R.string.entity_group_other),
    INVENTORY_2("inventory_2", R.drawable.symbol_inventory_2, R.string.entity_symbol_inventory_2, R.string.entity_group_other),
    MORE_HORIZ("more_horiz", R.drawable.symbol_more_horiz, R.string.entity_symbol_more_horiz, R.string.entity_group_other);

    void tint(Drawable drawable, int color) {
        // Only the inset panel of the transit card takes the user's color.
        if (this == TRANSIT_TICKET && drawable instanceof LayerDrawable card) {
            drawable = card.findDrawableByLayerId(android.R.id.icon);
        }
        drawable.setTint(color);
    }

    final String key;
    public final int drawable;
    public final int label;
    public final int group;

    Symbol(String key, int drawable, int label, int group) {
        this.key = key;
        this.drawable = drawable;
        this.label = label;
        this.group = group;
    }
}
