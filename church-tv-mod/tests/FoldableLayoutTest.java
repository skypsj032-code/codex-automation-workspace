package com.church.recordmod;

public final class FoldableLayoutTest {
  public static void main(String[] args) {
    if (FoldableScreen.isWide(360, 780, 360))
      throw new AssertionError("Cover/narrow width should not be wide");
    if (!FoldableScreen.isWide(840, 820, 420))
      throw new AssertionError("Unfolded inner display should be wide");
    if (!FoldableScreen.isWide(720, 720, 720))
      throw new AssertionError("Square unfolded layout should be wide");
    if (FoldableScreen.MAX_CONTENT_WIDTH_DP != 720)
      throw new AssertionError("Max content width constant");
    if (FoldableScreen.WIDE_SMALLEST_WIDTH_DP != 600)
      throw new AssertionError("Wide threshold should follow sw600dp pattern");
    System.out.println("FOLDABLE_LAYOUT_PASS");
  }
}