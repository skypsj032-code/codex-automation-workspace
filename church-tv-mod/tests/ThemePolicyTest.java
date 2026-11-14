package com.church.recordmod;

public final class ThemePolicyTest {
    private static void expect(boolean expected,String mode,boolean systemNight){
        boolean actual=ThemePolicy.resolveDark(mode,systemNight);
        if(actual!=expected)throw new AssertionError(
            "mode="+mode+", phone dark="+systemNight+": expected "+expected+" but was "+actual);
    }
    public static void main(String[] args){
        expect(false,"system",false);
        expect(true,"system",true);
        expect(false,"light",true);
        expect(true,"dark",false);
        expect(false,null,false);
        expect(true,"unknown",true);
        System.out.println("THEME_POLICY_PASS");
    }
}
