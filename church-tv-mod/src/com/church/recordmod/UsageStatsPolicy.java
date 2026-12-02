package com.church.recordmod;

/** Preference keys and rules for anonymous usage sharing (no Android types — JVM QA). */
final class UsageStatsPolicy {
    static final String PREF_SEND="usage_stats_send";
    static final String PREF_LAST_DAY="usage_stats_last_kst_day";

    private UsageStatsPolicy(){}

    static boolean sharingEnabled(boolean storedPreference){
        return storedPreference;
    }
}