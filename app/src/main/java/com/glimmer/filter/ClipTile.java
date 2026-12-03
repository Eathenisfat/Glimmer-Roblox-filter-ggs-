package com.glimmer.filter;

import android.graphics.drawable.Icon;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.Toast;

/** Quick Settings tile: save a clip of the last seconds (ends before the panel was pulled down). */
public class ClipTile extends TileService {
    @Override
    public void onStartListening() {
        Tile t = getQsTile();
        if (t == null) return;
        t.setIcon(Icon.createWithResource(this, R.drawable.ic_tile));
        t.setLabel("Glimmer clip");
        t.setState(FilterService.isRunning() ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.updateTile();
    }

    @Override
    public void onClick() {
        FilterService s = FilterService.instance;
        if (s == null) {
            Toast.makeText(this, "Start the Glimmer filter first.", Toast.LENGTH_SHORT).show();
            return;
        }
        s.clipNow(true);
    }
}
