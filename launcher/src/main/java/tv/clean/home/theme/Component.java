package tv.clean.home.theme;

/** One piece of a theme's Home UI. Home creates the components its theme lists, refreshes them
 *  every minute and when data arrives, and hides them under sheets and the profile picker. */
public interface Component {
    Part part();                    // which Settings switch controls it
    void attach(Host h);            // build the views once
    void update(Host h);            // refresh text and data
    void show(boolean visible);
    void detach(Host h);            // remove the views (theme changed)
}
