package io.github.cardeck.app.spike;

/** A synchronous, read-only check of the gesture or display operation in the app process. */
interface IMapCardTouchAdmission {
    boolean isCurrent();
}
