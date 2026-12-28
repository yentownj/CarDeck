package io.github.cardeck.app.spike;

interface IShortVideoKey {
    boolean isCurrent();
    boolean prepareSkip(String packageName, boolean exclusive);
}
