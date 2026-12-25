package com.iiitbasar.placement.enums;

public enum DriveMode {
    ONLINE,
    OFFLINE,
    HYBRID;

    /** Students have to go somewhere for OFFLINE and HYBRID drives. */
    public boolean needsVenue() {
        return this != ONLINE;
    }
}
