package com.gathin.tvhome;

/** Every picker entry requires a compact and expanded presentation. */
enum WidgetKind {
    TEMPERATURE(HomeLayout.TEMPERATURE), SPECTRUM(HomeLayout.SPECTRUM), SCOPE(HomeLayout.SCOPE), NOTICE(HomeLayout.NOTICE), PODCAST(HomeLayout.PODCAST), ANDROID(HomeLayout.ANDROID), TRELLO(HomeLayout.TRELLO), TIMER(HomeLayout.TIMER), GROCERY(HomeLayout.GROCERY), AIR(HomeLayout.AIR), CALENDAR(HomeLayout.CALENDAR), RAIN(HomeLayout.RAIN), FAVORITES(HomeLayout.FAVORITES), WORLD_CLOCK(HomeLayout.WORLD_CLOCK);
    final String key;
    WidgetKind(String key) { this.key = key; }
    static WidgetKind of(String key) {
        if(AndroidWidgetSpec.key(key))return ANDROID;
        if(HomeLayout.HEADER_CLOCK.equals(key))return WORLD_CLOCK;
        for (WidgetKind kind : values())
            if (kind.key.equals(key) || (kind == TEMPERATURE || kind == SPECTRUM || kind == SCOPE || kind == NOTICE || kind == PODCAST || kind == GROCERY || kind == AIR || kind == RAIN || kind == WORLD_CLOCK) && key != null && key.startsWith(kind.key + ":")) return kind;
        throw new IllegalArgumentException("Unknown widget: " + key);
    }
}
