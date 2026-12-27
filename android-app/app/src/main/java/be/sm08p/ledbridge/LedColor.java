package be.sm08p.ledbridge;

/** The seven colours that three on/off channels can make. */
public enum LedColor {
    RED(true, false, false),
    GREEN(false, true, false),
    BLUE(false, false, true),
    YELLOW(true, true, false),
    CYAN(false, true, true),
    MAGENTA(true, false, true),
    WHITE(true, true, true);

    final boolean r;
    final boolean g;
    final boolean b;

    LedColor(boolean r, boolean g, boolean b) {
        this.r = r;
        this.g = g;
        this.b = b;
    }

    /** Lower-case name used by the API. */
    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    /** Returns null when the name is unknown. */
    public static LedColor fromId(String id) {
        for (LedColor c : values()) {
            if (c.id().equalsIgnoreCase(id)) {
                return c;
            }
        }
        return null;
    }
}
