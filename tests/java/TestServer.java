import be.sm08p.ledbridge.ApiServer;
import be.sm08p.ledbridge.LedColor;
import be.sm08p.ledbridge.LedController;

import java.io.File;

/** Runs the app's real server on a computer, writing to ordinary files. Arguments: port, folder. */
public class TestServer {
    public static void main(String[] args) throws Exception {
        LedController led = new LedController(new File(args[1]), false, LedColor.WHITE,
                new LedController.Listener() {
            @Override
            public void onChanged(boolean on, LedColor color) {
            }
        });
        led.reapply();
        ApiServer server = new ApiServer(Integer.parseInt(args[0]), "ABCD2345", "dev-1", "1.0.0", led);
        System.out.println("ready");
        // Answers one line on standard input with the connection state.
        while (System.in.read() != -1) {
            System.out.println(server.isHomeAssistantConnected() ? "connected" : "waiting");
        }
    }
}
