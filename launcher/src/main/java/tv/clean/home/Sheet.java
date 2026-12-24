package tv.clean.home;

import android.view.KeyEvent;

/** A modal full-screen layer over the home. key() returns false to let Home handle it (Back returns to the screen under it). */
interface Sheet {
    boolean key(KeyEvent e);
    void onClose();

    /** False for a prompt (a PIN, a menu, an approval): once answered it is gone, Back never returns to it. */
    default boolean stays() { return true; }

    /** Shown again: Back from a screen opened over this one. */
    default void onBack() {}
}
