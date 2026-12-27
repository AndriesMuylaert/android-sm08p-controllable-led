package be.sm08p.ledbridge;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/**
 * Drives the light bar through the manufacturer's kernel files.
 * Writing "o" switches a channel on, "c" switches it off. There is no dimming.
 */
public class LedController {
    public static final String DEFAULT_DIR = "/sys/devices/virtual/adw/adwdev";

    /** Called after every successful change so the state can be saved. */
    public interface Listener {
        void onChanged(boolean on, LedColor color);
    }

    private final File dir;
    private final Listener listener;
    private boolean on;
    private LedColor color;
    private boolean swapRedGreen;

    public LedController(File dir, boolean on, LedColor color, boolean swapRedGreen, Listener listener) {
        this.dir = dir;
        this.on = on;
        this.color = color;
        this.swapRedGreen = swapRedGreen;
        this.listener = listener;
    }

    public synchronized boolean isOn() {
        return on;
    }

    public synchronized LedColor getColor() {
        return color;
    }

    /** Null arguments keep the current value. State only changes when the hardware write works. */
    public synchronized void set(Boolean newOn, LedColor newColor) throws IOException {
        boolean targetOn = newOn == null ? on : newOn;
        LedColor targetColor = newColor == null ? color : newColor;
        write(targetOn, targetColor);
        on = targetOn;
        color = targetColor;
        listener.onChanged(on, color);
    }

    /** Some units have the red and green files wired the other way round. */
    public synchronized void setSwapRedGreen(boolean swap) throws IOException {
        swapRedGreen = swap;
        write(on, color);
    }

    /** Writes the current state again, for example after a reboot. */
    public synchronized void reapply() throws IOException {
        write(on, color);
    }

    private void write(boolean lit, LedColor c) throws IOException {
        channel(swapRedGreen ? "adwgreen" : "adwred", lit && c.r);
        channel(swapRedGreen ? "adwred" : "adwgreen", lit && c.g);
        channel("adwblue", lit && c.b);
    }

    private void channel(String file, boolean lit) throws IOException {
        File node = new File(dir, file);
        try (FileOutputStream out = new FileOutputStream(node)) {
            out.write(lit ? 'o' : 'c');
        } catch (IOException e) {
            // Android reports a missing file here as a permission problem.
            throw node.exists() ? e : new IOException("LED file not found: " + node, e);
        }
    }
}
