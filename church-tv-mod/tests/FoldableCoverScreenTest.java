package com.church.recordmod;

public final class FoldableCoverScreenTest {
    public static void main(String[] args) {
        if (!FoldableCoverScreen.isCover(360, 374, 360))
            throw new AssertionError("720x748 class cover should match");
        if (FoldableCoverScreen.isCover(840, 820, 420))
            throw new AssertionError("Unfolded inner display should not be cover");
        if (FoldableCoverScreen.isCover(412, 915, 412))
            throw new AssertionError("Tall phone should not be cover");
        if (FoldableCoverScreen.isCover(360, 780, 360))
            throw new AssertionError("Narrow tall layout should not be cover");
        System.out.println("FOLDABLE_COVER_PASS");
    }
}