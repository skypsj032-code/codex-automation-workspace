package com.church.recordmod;

/** Accessible surfaces and text colors shared by the native app screens. */
final class ThemePalette {
    static final int BRAND=0xffb51e3b;
    static final int LIGHT_INK=0xff172643;
    static final int LIGHT_ACCENT=0xff234bce;
    final int canvas,surface,ink,secondary,tertiary,separator,accent,softRed,green;
    final int guideOnCanvas;
    final int control,controlBorder,videoBackground,videoText,audioBackground,audioText;
    private ThemePalette(int canvas,int surface,int ink,int secondary,int tertiary,
                         int separator,int accent,int softRed,int green,int guideOnCanvas,
                         int control,int controlBorder,int videoBackground,int videoText,
                         int audioBackground,int audioText){
        this.canvas=canvas;this.surface=surface;this.ink=ink;
        this.secondary=secondary;this.tertiary=tertiary;this.separator=separator;
        this.accent=accent;this.softRed=softRed;this.green=green;this.guideOnCanvas=guideOnCanvas;
        this.control=control;this.controlBorder=controlBorder;
        this.videoBackground=videoBackground;this.videoText=videoText;
        this.audioBackground=audioBackground;this.audioText=audioText;
    }
    static ThemePalette forDark(boolean dark){
        return dark?
            new ThemePalette(0xff121216,0xff242429,0xfff4f4f6,0xffc0c0c9,
                0xffa9a9b4,0xff43434b,0xffffbac4,0xff422633,0xff8bddaf,0xffd2d2dc,
                0xff3d3d46,0xff787983,0xff532d3c,0xffffbac4,0xff214669,0xffbfdeff):
            new ThemePalette(0xffece9e0,0xfffffdf8,LIGHT_INK,0xff505b72,
                0xff56617a,0xffd9deeb,LIGHT_ACCENT,0xfffdebf0,0xff166449,0xff3f4a60,
                0xffd1d9e9,0xff6a7892,0xfffbe5e9,0xffa71738,0xffe7ecfb,0xff234b83);
    }
}
