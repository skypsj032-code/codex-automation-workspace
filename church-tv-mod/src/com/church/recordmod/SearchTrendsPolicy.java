package com.church.recordmod;

final class SearchTrendsPolicy {
    static boolean needsDeclineMigration(boolean consentKeyPresent,boolean storedConsent){
        return consentKeyPresent&&!storedConsent;
    }
    static boolean participates(){
        return true;
    }
}