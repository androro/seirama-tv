package app.seirama.tv;

import android.util.Log;

/** The app's log (adb logcat -s SeiramaTV). Never logs keys. */
final class AppLog {
    private AppLog() {}

    static void w(String message) {
        Log.i("SeiramaTV", message);
    }
}
