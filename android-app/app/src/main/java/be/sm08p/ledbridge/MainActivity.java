package be.sm08p.ledbridge;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.PowerManager;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Shows the connection details for Home Assistant and lets you test the light bar. */
public class MainActivity extends Activity {
    private final Handler handler = new Handler();
    private final Runnable refresher = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 1000);
        }
    };

    private Settings settings;
    private TextView status;
    private TextView details;
    private Button battery;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        settings = new Settings(this);
        LedService.start(this);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(24);
        page.setPadding(pad, pad, pad, pad);

        status = text(18);
        page.addView(status);

        page.addView(heading("Enter this in Home Assistant"));
        details = text(24);
        details.setTypeface(Typeface.MONOSPACE);
        details.setTextIsSelectable(true);
        page.addView(details);

        page.addView(heading("Test the light bar"));
        page.addView(colorRow(LedColor.RED, LedColor.GREEN, LedColor.BLUE, LedColor.WHITE));
        page.addView(colorRow(LedColor.YELLOW, LedColor.CYAN, LedColor.MAGENTA, null));

        CheckBox swap = new CheckBox(this);
        swap.setText("Swap red and green (tick this if Red lights up green)");
        swap.setTextSize(16);
        swap.setChecked(settings.swapRedGreen());
        swap.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton view, boolean checked) {
                if (LedService.instance != null) {
                    LedService.instance.setSwapRedGreen(checked);
                } else {
                    settings.setSwapRedGreen(checked);
                }
                refresh();
            }
        });
        page.addView(swap);

        page.addView(heading("Settings"));
        page.addView(portRow());

        battery = new Button(this);
        battery.setText("Keep running in the background");
        battery.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askBatteryExemption();
            }
        });
        page.addView(battery, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(refresher);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refresher);
        super.onPause();
    }

    private void refresh() {
        LedService service = LedService.instance;
        if (service == null) {
            status.setText("Starting…");
        } else if (service.problem() != null) {
            status.setTextColor(0xFFC62828);
            status.setText(service.problem());
        } else {
            status.setTextColor(0xFF2E7D32);
            status.setText("Running. The light is "
                    + (service.isOn() ? service.getColor().id() : "off") + ".");
        }
        String info = "IP address  " + ipAddresses()
                + "\nPort        " + settings.port()
                + "\nAccess key  " + settings.key();
        // Setting the same text again would clear a selection.
        if (!info.contentEquals(details.getText())) {
            details.setText(info);
        }
        battery.setVisibility(isBatteryExempt() ? View.GONE : View.VISIBLE);
    }

    /** A null colour becomes the Off button. */
    private View colorRow(LedColor... colors) {
        LinearLayout row = new LinearLayout(this);
        for (final LedColor color : colors) {
            Button button = new Button(this);
            button.setText(color == null ? "off" : color.id());
            button.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (LedService.instance != null) {
                        LedService.instance.set(color != null, color);
                        refresh();
                    }
                }
            });
            row.addView(button, new LinearLayout.LayoutParams(0, dp(56), 1));
        }
        return row;
    }

    private View portRow() {
        LinearLayout row = new LinearLayout(this);
        TextView label = text(16);
        label.setText("Port  ");
        row.addView(label);
        final EditText port = new EditText(this);
        port.setInputType(InputType.TYPE_CLASS_NUMBER);
        port.setText(String.valueOf(settings.port()));
        port.setMinWidth(dp(100));
        row.addView(port);
        Button save = new Button(this);
        save.setText("Save port");
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                savePort(port.getText().toString());
            }
        });
        row.addView(save);
        return row;
    }

    private void savePort(String value) {
        int port;
        try {
            port = Integer.parseInt(value);
        } catch (NumberFormatException e) {
            port = 0;
        }
        // Android does not let normal apps use ports below 1024.
        if (port < 1024 || port > 65535) {
            Toast.makeText(this, "Choose a port from 1024 to 65535", Toast.LENGTH_LONG).show();
            return;
        }
        settings.setPort(port);
        if (LedService.instance != null) {
            LedService.instance.restartServer();
        }
        refresh();
    }

    private boolean isBatteryExempt() {
        if (Build.VERSION.SDK_INT < 23) {
            return true;
        }
        PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
        return power.isIgnoringBatteryOptimizations(getPackageName());
    }

    private void askBatteryExemption() {
        try {
            startActivity(new Intent("android.settings.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS",
                    Uri.parse("package:" + getPackageName())));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "This tablet has no battery setting for this", Toast.LENGTH_LONG).show();
        }
    }

    private static String ipAddresses() {
        List<String> found = new ArrayList<String>();
        try {
            for (NetworkInterface nic : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nic.isUp() || nic.isLoopback()) {
                    continue;
                }
                for (InetAddress address : Collections.list(nic.getInetAddresses())) {
                    if (address instanceof Inet4Address) {
                        found.add(address.getHostAddress());
                    }
                }
            }
        } catch (SocketException | NullPointerException e) {
            // Falls through to the "no network" text. Some Android versions return null here.
        }
        if (found.isEmpty()) {
            return "no network";
        }
        StringBuilder sb = new StringBuilder(found.get(0));
        for (int i = 1; i < found.size(); i++) {
            sb.append(" or ").append(found.get(i));
        }
        return sb.toString();
    }

    private TextView heading(String value) {
        TextView view = text(20);
        view.setText(value);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setPadding(0, dp(24), 0, dp(8));
        return view;
    }

    private TextView text(int size) {
        TextView view = new TextView(this);
        view.setTextSize(size);
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
