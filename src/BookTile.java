package ru.tantsev.likepaper;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.service.quicksettings.*;

public class BookTile extends TileService {
    private static BookTile listening;

    @Override public void onStartListening() {
        listening = this;
        Mono.recover(this);
        refresh();
    }

    @Override public void onStopListening() { if (listening == this) listening = null; }

    static void refresh() {
        Tile tile = listening == null ? null : listening.getQsTile();
        if (tile == null) return;
        tile.setState(Paper.active == null ? Tile.STATE_INACTIVE : Tile.STATE_ACTIVE);
        tile.updateTile();
    }

    @Override public void onClick() {
        if (Paper.active != null) { Paper.disable(this); return; }
        if (Settings.canDrawOverlays(this) && Paper.start(this)) return;
        Intent main = new Intent(this, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34)
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, main, PendingIntent.FLAG_IMMUTABLE));
        else startActivityAndCollapse(main);
    }
}
