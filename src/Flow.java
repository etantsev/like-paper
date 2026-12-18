package ru.tantsev.likepaper;

final class Flow {
    static final int TRY = 0, ACCESS = 1, READY = 2, HOME = 3, OPTIONS = 4;

    static int initial(boolean done, boolean allowed) {
        return done || allowed ? HOME : TRY;
    }

    static int resume(int page, boolean allowed) {
        if (page == ACCESS || page == READY) return allowed ? READY : ACCESS;
        return page;
    }

    static int back(int page, boolean fromHome) {
        if (page == TRY && fromHome) return HOME;
        if (page == OPTIONS) return HOME;
        if (page == READY || page == ACCESS) return fromHome ? HOME : TRY;
        return -1;
    }
}
