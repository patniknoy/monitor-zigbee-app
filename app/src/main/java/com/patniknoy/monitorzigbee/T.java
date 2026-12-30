package com.patniknoy.monitorzigbee;

import android.content.res.Resources;

/** The texts in two languages. Both stand side by side in the code: t("Close", "Tutup"). */
class T {

    static final String SYSTEM = "system";
    static final String ENGLISH = "en";
    static final String INDONESIAN = "id";

    static volatile boolean indonesian;

    private T() {
    }

    /** Call when a screen opens. */
    static void load(Store store) {
        String choice = store.language();
        String phone = Resources.getSystem().getConfiguration().getLocales().get(0).getLanguage();
        indonesian = choice.equals(INDONESIAN)
                || choice.equals(SYSTEM) && (phone.equals("in") || phone.equals("id"));
    }

    static String t(String english, String indonesia) {
        return indonesian ? indonesia : english;
    }
}
