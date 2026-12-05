package com.iohaus.asuka.excavation;

public enum AssociationRole {
    PRIMARY_DEPOSITION,
    CONSTRUCTION_MATERIAL,
    USE_PHASE_DEPOSIT,
    SEALING_HORIZON,
    SUSPECTED_INTRUSIVE,
    SUSPECTED_RESIDUAL,
    REJECTED;

    public boolean isDetached() {
        return this == SUSPECTED_INTRUSIVE || this == SUSPECTED_RESIDUAL || this == REJECTED;
    }
}
