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
 */
object AdConfig {
    /** Test app ID: ca-app-pub-3940256099942544~3347511713 */
    const val APP_ID = "ca-app-pub-3940256099942544~3347511713"

    /** Test banner unit ID: ca-app-pub-3940256099942544/6300978111 */
    const val BANNER_UNIT_ID = "ca-app-pub-3940256099942544/6300978111"
}
