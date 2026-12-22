package com.mushamusha8181.light2

/**
 * AdMob configuration — the ONLY place ad IDs live.
 *
 * Both values below are Google's official TEST IDs, so the app can be built
 * and tried without a real AdMob account. To go live, replace these two
 * constants with the real ones from the AdMob console:
 *  - [APP_ID] must also match the value of
 *    `com.google.android.gms.ads.APPLICATION_ID` in AndroidManifest.xml.
 *  - [BANNER_UNIT_ID] is used for the banner in MainActivity.
 *  - [REMOVE_ADS_PRODUCT_ID] is the Google Play in-app product ID of the
 *    one-time purchase that removes ads. It must match the product created
 *    in Play Console (Monetize > In-app products); creating that product is
 *    a console-side task, the ID here is only a reference to it.
 */
object AdConfig {
    /** Test app ID: ca-app-pub-3940256099942544~3347511713 */
    const val APP_ID = "ca-app-pub-3940256099942544~3347511713"

    /** Test banner unit ID: ca-app-pub-3940256099942544/6300978111 */
    const val BANNER_UNIT_ID = "ca-app-pub-3940256099942544/6300978111"

    /**
     * Play Console in-app product ID for the one-time (non-consumable)
     * "remove ads" purchase. Placeholder until the product is registered
     * in Play Console; replace with the real product ID there.
     */
    const val REMOVE_ADS_PRODUCT_ID = "light2_remove_ads"
}
