package com.church.recordmod;

final class ThemePolicy {
    private ThemePolicy(){}
    static boolean resolveDark(String mode,boolean systemNight){
        if("light".equals(mode))return false;
        if("dark".equals(mode))return true;
        return systemNight;
    }
}
