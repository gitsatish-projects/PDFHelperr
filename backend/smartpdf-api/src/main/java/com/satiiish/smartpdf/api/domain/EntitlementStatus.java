package com.satiiish.smartpdf.api.domain;

public enum EntitlementStatus {
    ACTIVE,
    IN_GRACE_PERIOD,
    ON_HOLD,
    PAUSED,
    CANCELED,
    EXPIRED,
    NONE;

    public boolean grantsPremium() {
        return this == ACTIVE || this == IN_GRACE_PERIOD || this == CANCELED;
    }
}
