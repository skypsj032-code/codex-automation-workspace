package com.church.recordmod;

/** Accessible surfaces and text colors shared by the native app screens. */
final class ThemePalette {
    static final int BRAND=0xffb51e3b;
    static final int LIGHT_INK=0xff172233;
    final int canvas,surface,ink,secondary,tertiary,separator,accent,softRed,green;
    final int control,controlBorder,videoBackground,videoText,audioBackground,audioText;
    private ThemePalette(int canvas,int surface,int ink,int secondary,int tertiary,
                         int separator,int accent,int softRed,int green,
                         int control,int controlBorder,int videoBackground,int videoText,
                         int audioBackground,int audioText){
        this.canvas=canvas;this.surface=surface;this.ink=ink;
        this.secondary=secondary;this.tertiary=tertiary;this.separator=separator;
        this.accent=accent;this.softRed=softRed;this.green=green;
        this.control=control;this.controlBorder=controlBorder;
        this.videoBackground=videoBackground;this.videoText=videoText;
        this.audioBackground=audioBackground;this.audioText=audioText;
    }
    static ThemePalette forDark(boolean dark){
        return dark?
            new ThemePalette(0xff101722,0xff2c4055,0xfff0f5fc,0xffbbcdda,
                0xffadbdcf,0xff52677e,0xffffbac4,0xff422633,0xff8bddaf,
                0xff415973,0xff607991,0xff532d3c,0xffffbac4,0xff214669,0xffbfdeff):
            new ThemePalette(0xffe3eaf2,0xffffffff,LIGHT_INK,0xff506074,
                0xff5c6c80,0xffcbd6e3,0xffb51e3b,0xfffdebf0,0xff167949,
                0xffc4d8ee,0xff697f9d,0xfffbe5e9,0xffa71738,0xffdcebfc,0xff174a80);
    }
}
