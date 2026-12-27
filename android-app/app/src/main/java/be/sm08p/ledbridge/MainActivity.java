package be.sm08p.ledbridge;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.PowerManager;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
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

/** The colour picker, the connection status and the setup links. */
public class MainActivity extends Activity {
    private static final String MY = "https://my.home-assistant.io/redirect/";
    private static final String LINK_HACS = MY + "hacs_repository/?owner=AndriesMuylaert"
            + "&repository=android-sm08p-controllable-led&category=integration";
    private static final String LINK_ADD = MY + "config_flow_start/?domain=sm08p_led";
    private static final String LINK_OPEN = MY + "integration/?domain=sm08p_led";

    private static final int INK = 0xFF1B2A33;
    private static final int BLUE = 0xFF0B75A8;
    private static final int GREEN = 0xFF25803F;
    private static final int ORANGE = 0xFFB35C00;
    private static final int RED = 0xFFC62828;

    private final Handler handler = new Handler();
    private final Runnable refresher = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 1000);
        }
    };

    private Settings settings;
    private HubView hub;
    private TextView status;
    private TextView hint;
    private TextView ip;
    private TextView port;
    private TextView key;
    private View setup;
    private View open;
    private View battery;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        settings = new Settings(this);
        LedService.start(this);
        hub = new HubView(this, buildPanel(), new HubView.OnPick() {
            @Override
            public void pick(LedColor color) {
                if (LedService.instance != null) {
                    LedService.instance.set(color != null, color);
                    refresh();
                }
            }
        });
        setContentView(hub);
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

    private View buildPanel() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(20), dp(20), dp(12));
        card.setBackground(rounded(0xF2FFFFFF, 20));

        status = text(18, 0xFFFFFFFF);
        status.setTypeface(Typeface.DEFAULT_BOLD);
        status.setGravity(Gravity.CENTER);
        status.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.addView(status);
        hint = text(14, INK);
        hint.setPadding(0, dp(8), 0, dp(8));
        card.addView(hint);

        ip = addDetail(card, "IP address");
        port = addDetail(card, "Port");
        key = addDetail(card, "Access key");

        LinearLayout steps = new LinearLayout(this);
        steps.setOrientation(LinearLayout.VERTICAL);
        steps.addView(link("1.  Get the integration from HACS", LINK_HACS, false));
        steps.addView(link("2.  Add to Home Assistant", LINK_ADD, true));
        setup = steps;
        card.addView(setup);
        open = link("Open in Home Assistant", LINK_OPEN, false);
        card.addView(open);

        card.addView(small("Change port", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askPort();
            }
        }));
        battery = small("Keep running in the background", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askBatteryExemption();
            }
        });
        card.addView(battery);

        LinearLayout page = new LinearLayout(this);
        page.setPadding(dp(16), dp(16), dp(16), dp(16));
        page.setGravity(Gravity.CENTER);
        page.addView(card, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true); // Centres the card when there is room to spare.
        scroll.addView(page);
        return scroll;
    }

    private void refresh() {
        LedService service = LedService.instance;
        boolean connected = service != null && service.isHomeAssistantConnected();
        if (service == null) {
            showStatus("Starting…", ORANGE, "");
        } else if (service.problem() != null) {
            showStatus("Something is wrong", RED, service.problem());
        } else if (connected) {
            showStatus("✓  Home Assistant connected", GREEN, "Home Assistant can control the light.");
        } else {
            showStatus("Waiting for Home Assistant", ORANGE,
                    "Enter these values in Home Assistant. Tap a value to copy it.");
        }
        setText(ip, ipAddresses());
        setText(port, String.valueOf(settings.port()));
        setText(key, settings.key());
        setup.setVisibility(connected ? View.GONE : View.VISIBLE);
        open.setVisibility(connected ? View.VISIBLE : View.GONE);
        battery.setVisibility(isBatteryExempt() ? View.GONE : View.VISIBLE);
        hub.show(service != null && service.isOn() ? service.getColor() : null, connected);
    }

    private void showStatus(String title, int color, String details) {
        if (!title.contentEquals(status.getText())) {
            status.setText(title);
            status.setBackground(rounded(color, 12));
        }
        setText(hint, details);
    }

    /** Leaves the view alone when nothing changed, so it is not laid out again every second. */
    private static void setText(TextView view, String value) {
        if (!value.contentEquals(view.getText())) {
            view.setText(value);
        }
    }

    private TextView addDetail(LinearLayout card, final String name) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(44));
        TextView label = text(14, 0xFF546E7A);
        label.setText(name);
        row.addView(label, new LinearLayout.LayoutParams(dp(96), ViewGroup.LayoutParams.WRAP_CONTENT));
        final TextView value = text(20, INK);
        value.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        row.addView(value, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                copy(name, value.getText().toString());
            }
        });
        card.addView(row);
        return value;
    }

    private void copy(String name, String value) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText(name, value));
        Toast.makeText(this, name + " copied", Toast.LENGTH_SHORT).show();
    }

    private View link(String label, final String url, final boolean copyKey) {
        TextView button = text(16, 0xFFFFFFFF);
        button.setText(label);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(48));
        button.setBackground(rounded(BLUE, 24));
        button.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (copyKey) {
                    copy("Access key", settings.key());
                }
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (ActivityNotFoundException e) {
                    Toast.makeText(MainActivity.this, "This tablet has no browser", Toast.LENGTH_LONG).show();
                }
            }
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(8);
        button.setLayoutParams(params);
        return button;
    }

    private View small(String label, View.OnClickListener onClick) {
        TextView button = text(14, BLUE);
        button.setText(label);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(44));
        button.setOnClickListener(onClick);
        return button;
    }

    private void askPort() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(settings.port()));
        new AlertDialog.Builder(this)
                .setTitle("Port")
                .setMessage("Change this in Home Assistant too, with Reconfigure.")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        savePort(input.getText().toString());
                    }
                })
                .show();
    }

    private void savePort(String value) {
        int number;
        try {
            number = Integer.parseInt(value);
        } catch (NumberFormatException e) {
            number = 0;
        }
        // Android does not let normal apps use ports below 1024.
        if (number < 1024 || number > 65535) {
            Toast.makeText(this, "Choose a port from 1024 to 65535", Toast.LENGTH_LONG).show();
            return;
        }
        settings.setPort(number);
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
            sb.append('\n').append(found.get(i));
        }
        return sb.toString();
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private TextView text(int size, int color) {
        TextView view = new TextView(this);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
