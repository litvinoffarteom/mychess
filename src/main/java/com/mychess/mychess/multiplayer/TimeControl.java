package com.mychess.mychess.multiplayer;

/** Time control of a game: initial time and increment per move, both in seconds. */
public record TimeControl(int initialSeconds, int incrementSeconds) {

    public static final TimeControl UNLIMITED = new TimeControl(0, 0);

    public boolean isUnlimited() {
        return initialSeconds <= 0;
    }

    public TimeCategory category() {
        if (isUnlimited()) {
            return TimeCategory.UNLIMITED;
        }
        if (initialSeconds < 180) {
            return TimeCategory.BULLET;
        }
        if (initialSeconds < 600) {
            return TimeCategory.BLITZ;
        }
        if (initialSeconds < 1800) {
            return TimeCategory.RAPID;
        }
        return TimeCategory.CLASSICAL;
    }
}
