package be.sm08p.ledbridge;

import android.content.Context;
import android.content.SharedPreferences;

import java.security.SecureRandom;
import java.util.UUID;

/** Everything the app remembers between restarts. */
final class Settings {
    static final int DEFAULT_PORT = 8127;
    // No 0/O or 1/I, because people copy this key by hand.
    private static final String KEY_CHARS = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";

    private final SharedPreferences prefs;

    Settings(Context context) {
        prefs = context.getSharedPreferences("led", Context.MODE_PRIVATE);
        SharedPreferences.Editor edit = prefs.edit();
        if (!prefs.contains("key")) {
            SecureRandom random = new SecureRandom();
            StringBuilder key = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                key.append(KEY_CHARS.charAt(random.nextInt(KEY_CHARS.length())));
            }
            edit.putString("key", key.toString());
        }
        if (!prefs.contains("id")) {
            edit.putString("id", UUID.randomUUID().toString());
        }
        edit.apply();
    }

    String key() {
        return prefs.getString("key", "");
    }

    String deviceId() {
        return prefs.getString("id", "");
    }

    int port() {
        return prefs.getInt("port", DEFAULT_PORT);
    }

    void setPort(int port) {
        prefs.edit().putInt("port", port).apply();
    }

    boolean swapRedGreen() {
        return prefs.getBoolean("swap", false);
    }

    void setSwapRedGreen(boolean swap) {
        prefs.edit().putBoolean("swap", swap).apply();
    }

    boolean on() {
        return prefs.getBoolean("on", false);
    }

    LedColor color() {
        LedColor c = LedColor.fromId(prefs.getString("color", "white"));
        return c == null ? LedColor.WHITE : c;
    }

    void setState(boolean on, LedColor color) {
        prefs.edit().putBoolean("on", on).putString("color", color.id()).apply();
    }
}
