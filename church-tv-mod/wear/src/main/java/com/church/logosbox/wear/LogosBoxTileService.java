package com.church.logosbox.wear;

import static androidx.wear.protolayout.ColorBuilders.argb;
import static androidx.wear.protolayout.DimensionBuilders.dp;
import static androidx.wear.protolayout.DimensionBuilders.expand;
import static androidx.wear.protolayout.DimensionBuilders.sp;
import static androidx.wear.protolayout.LayoutElementBuilders.FONT_WEIGHT_BOLD;
import static androidx.wear.protolayout.LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER;
import static androidx.wear.protolayout.LayoutElementBuilders.VERTICAL_ALIGN_CENTER;
import static androidx.wear.protolayout.ModifiersBuilders.SEMANTICS_ROLE_BUTTON;

import androidx.annotation.NonNull;
import androidx.concurrent.futures.CallbackToFutureAdapter;
import androidx.wear.protolayout.ActionBuilders;
import androidx.wear.protolayout.LayoutElementBuilders;
import androidx.wear.protolayout.ModifiersBuilders;
import androidx.wear.protolayout.ResourceBuilders;
import androidx.wear.protolayout.TimelineBuilders.Timeline;
import androidx.wear.tiles.RequestBuilders;
import androidx.wear.tiles.TileBuilders.Tile;
import androidx.wear.tiles.TileService;
import com.google.common.util.concurrent.ListenableFuture;

public final class LogosBoxTileService extends TileService {
    private static final String RESOURCES_VERSION = "1";
    private static final String LOGO = "logo";
    private static final int TEXT = 0xfffcf4f8;

    @NonNull @Override protected ListenableFuture<Tile> onTileRequest(
            @NonNull RequestBuilders.TileRequest request) {
        LayoutElementBuilders.Row heading = new LayoutElementBuilders.Row.Builder()
            .setVerticalAlignment(VERTICAL_ALIGN_CENTER)
            .addContent(new LayoutElementBuilders.Image.Builder()
                .setResourceId(LOGO).setWidth(dp(24)).setHeight(dp(24)).build())
            .addContent(new LayoutElementBuilders.Spacer.Builder().setWidth(dp(7)).build())
            .addContent(text(R.string.app_name, 15, TEXT))
            .build();
        LayoutElementBuilders.Column controls = new LayoutElementBuilders.Column.Builder()
            .setHorizontalAlignment(HORIZONTAL_ALIGN_CENTER)
            .addContent(heading)
            .addContent(new LayoutElementBuilders.Spacer.Builder().setHeight(dp(8)).build())
            .addContent(button(WearMainActivity.PANEL_RECORDING, R.string.panel_recording,
                R.string.open_recording_panel, 0xfff5bfd6, 0xff391226))
            .addContent(new LayoutElementBuilders.Spacer.Builder().setHeight(dp(6)).build())
            .addContent(button(WearMainActivity.PANEL_PLAYBACK, R.string.panel_playback,
                R.string.open_playback_panel, 0xff483545, TEXT))
            .build();
        LayoutElementBuilders.Box layout = new LayoutElementBuilders.Box.Builder()
            .setWidth(expand()).setHeight(expand())
            .setHorizontalAlignment(HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(VERTICAL_ALIGN_CENTER)
            .addContent(controls)
            .build();

        // ponytail: Keep the tile static. The controller fetches the phone's state when opened.
        return CallbackToFutureAdapter.getFuture(completer -> {
            completer.set(new Tile.Builder().setResourcesVersion(RESOURCES_VERSION)
                .setTileTimeline(Timeline.fromLayoutElement(layout)).build());
            return "LogosBox tile";
        });
    }

    @NonNull @Override protected ListenableFuture<ResourceBuilders.Resources> onTileResourcesRequest(
            @NonNull RequestBuilders.ResourcesRequest request) {
        return CallbackToFutureAdapter.getFuture(completer -> {
            completer.set(new ResourceBuilders.Resources.Builder().setVersion(RESOURCES_VERSION)
                .addIdToImageMapping(LOGO, new ResourceBuilders.ImageResource.Builder()
                    .setAndroidResourceByResId(new ResourceBuilders.AndroidImageResourceByResId.Builder()
                        .setResourceId(R.drawable.church_launcher_record).build())
                    .build())
                .build());
            return "LogosBox tile resources";
        });
    }

    private LayoutElementBuilders.Box button(String panel, int label, int description,
            int background, int foreground) {
        ActionBuilders.LaunchAction action = new ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(new ActionBuilders.AndroidActivity.Builder()
                .setPackageName(getPackageName())
                .setClassName(WearMainActivity.class.getName())
                .addKeyToExtraMapping(WearMainActivity.PANEL_EXTRA,
                    new ActionBuilders.AndroidStringExtra.Builder().setValue(panel).build())
                .build())
            .build();
        return new LayoutElementBuilders.Box.Builder()
            .setWidth(dp(132)).setHeight(dp(48))
            .setHorizontalAlignment(HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(VERTICAL_ALIGN_CENTER)
            .setModifiers(new ModifiersBuilders.Modifiers.Builder()
                .setBackground(new ModifiersBuilders.Background.Builder().setColor(argb(background))
                    .setCorner(new ModifiersBuilders.Corner.Builder().setRadius(dp(24)).build()).build())
                .setSemantics(new ModifiersBuilders.Semantics.Builder()
                    .setContentDescription(getString(description)).setRole(SEMANTICS_ROLE_BUTTON).build())
                .setClickable(new ModifiersBuilders.Clickable.Builder().setId(panel).setOnClick(action).build())
                .build())
            .addContent(text(label, 16, foreground))
            .build();
    }

    private LayoutElementBuilders.Text text(int label, int size, int color) {
        return new LayoutElementBuilders.Text.Builder().setText(getString(label))
            .setFontStyle(new LayoutElementBuilders.FontStyle.Builder()
                .setSize(sp(size)).setColor(argb(color)).setWeight(FONT_WEIGHT_BOLD).build())
            .setMaxLines(1).build();
    }
}
