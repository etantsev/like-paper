package ru.tantsev.likepaper;

final class ReadingTimer {
    // Wall time survives reboot. Never extend a session beyond its configured duration.
    static long remaining(int minutes, long end, long now) {
        if (minutes <= 0) return 0;
        if (end <= now) return -1;
        return Math.min(end - now, minutes * 60000L);
    }
}
