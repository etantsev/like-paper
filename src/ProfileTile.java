package ru.tantsev.likepaper;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings tile that cycles the selected paper profile. */
public class ProfileTile extends TileService {
    private static ProfileTile listening;

    @Override public void onStartListening() {
        listening = this;
        refresh();
    }

    @Override public void onStopListening() {
        if (listening == this) listening = null;
    }

    static void refresh() {
        Tile tile = listening == null ? null : listening.getQsTile();
        if (tile == null) return;
        tile.setLabel(listening.getString(R.string.tile_profile_label));
        tile.setSubtitle(Profiles.name(listening, Profiles.selected(listening)));
        tile.setState(Tile.STATE_ACTIVE);
        tile.updateTile();
    }

    @Override public void onClick() {
        int next = (Profiles.selected(this) + 1) % Profiles.COUNT;
        Profiles.select(this, next);
        if (Paper.active != null) Paper.active.applyProfile(next);
        refresh();
    }
}
