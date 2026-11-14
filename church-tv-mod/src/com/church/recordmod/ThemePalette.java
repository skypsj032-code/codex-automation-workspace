package com.church.recordmod;

/** Accessible surfaces and text colors shared by the native app screens. */
final class ThemePalette {
    static final int BRAND=0xffb51e3b;
    final int canvas,surface,ink,secondary,tertiary,separator,accent,softRed,green;
    private ThemePalette(int canvas,int surface,int ink,int secondary,int tertiary,
                         int separator,int accent,int softRed,int green){
        this.canvas=canvas;this.surface=surface;this.ink=ink;
        this.secondary=secondary;this.tertiary=tertiary;this.separator=separator;
        this.accent=accent;this.softRed=softRed;this.green=green;
    }
    static ThemePalette forDark(boolean dark){
        return dark?
            new ThemePalette(0xff101319,0xff1c212b,0xfff1f3f6,0xffbac2cf,
                0xffaab4c1,0xff38404e,0xffff9ba9,0xff3a222d,0xff79d6a3):
            new ThemePalette(0xfff5f6f9,0xffffffff,0xff20232b,0xff5b6372,
                0xff65707e,0xffdfe4ec,0xffb51e3b,0xfffff0f3,0xff168153);
    }
}
