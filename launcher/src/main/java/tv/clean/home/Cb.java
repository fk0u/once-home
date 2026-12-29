package tv.clean.home;

/** Callback with one value. Stands in for java.util.function.Consumer, which Android 6 (API 23) does not have and
 *  core library desugaring does not rewrite in this build. */
interface Cb<T> { void accept(T value); }

/** A value when it is asked for (java.util.function.Supplier is API 24). */
interface Get<T> { T get(); }

/** Function of an int, for the same reason (java.util.function.IntFunction is API 24). */
interface IntFn<R> { R apply(int value); }
