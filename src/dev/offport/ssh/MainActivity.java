package dev.offport.ssh;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.FrameLayout;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Shows assets/index.html and lets it read the state of Termux's SSH server and start or stop it. Needs root. */
public class MainActivity extends Activity {
    // Shell fragments, run as root. The [d] / [n] keep pgrep from matching the shell itself.
    static final String HEAD =
        "P=/data/data/com.termux/files/usr\n" +
        "U=$(stat -c %u /data/data/com.termux)\n" +
        "pid=$(pgrep -u $U -f 'usr/bin/ssh[d]' | head -1)\n";
    static final String STATUS = HEAD +
        "echo root=yes\n" +
        "if [ -n \"$pid\" ]; then echo state=on; else echo state=off; fi\n" +
        "port=''\n" +
        "[ -n \"$pid\" ] && port=$(ss -H -tlnp 2>/dev/null | grep \"pid=$pid,\" | head -1 | awk '{print $4}' | sed 's/.*://')\n" +
        "[ -z \"$port\" ] && port=$(awk '$1==\"Port\"{print $2}' $P/etc/ssh/sshd_config 2>/dev/null | head -1)\n" +
        "echo port=${port:-8022}\n" +
        "echo ip=$(ip -4 -o addr show wlan0 2>/dev/null | awk '{print $4}' | cut -d/ -f1 | head -1)\n" +
        "echo user=$(stat -c %U /data/data/com.termux)\n" +
        "echo pw=$(awk 'tolower($1)==\"passwordauthentication\"{print tolower($2)}' $P/etc/ssh/sshd_config 2>/dev/null | head -1)\n" +
        "if [ -n \"$pid\" ]; then echo sessions=$(pgrep -P $pid | wc -l); echo since=$(stat -c %Y /proc/$pid); fi\n";
    static final String START = HEAD +
        "if [ -z \"$pid\" ]; then su $U -c \"export PREFIX=$P HOME=/data/data/com.termux/files/home TMPDIR=$P/tmp " +
        "PATH=$P/bin LD_PRELOAD=$P/lib/libtermux-exec.so; $P/bin/sshd\"; sleep 1; fi\n";
    static final String STOP = HEAD +
        "[ -n \"$pid\" ] && kill $pid\n" +
        "pkill -u $U -f 'libexec/sshd-sessio[n]'\n" +
        "sleep 1\n";

    private WebView web;
    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private volatile String command = "";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF000000);
        getWindow().setNavigationBarColor(0xFF000000);
        FrameLayout box = new FrameLayout(this);
        box.setBackgroundColor(0xFF000000);
        box.setFitsSystemWindows(true);          // keeps the page clear of the status and navigation bars
        web = new WebView(this);
        web.setBackgroundColor(0xFF000000);
        web.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setAllowContentAccess(false);
        web.addJavascriptInterface(new Bridge(), "phone");
        box.addView(web);
        setContentView(box);
        web.loadUrl("file:///android_asset/index.html");
    }

    @Override protected void onResume() { super.onResume(); web.onResume(); }
    @Override protected void onPause() { super.onPause(); web.onPause(); }
    @Override protected void onDestroy() { super.onDestroy(); bg.shutdownNow(); web.destroy(); }

    /** The only things the page can do: read the state, start the server, stop it, copy the connect command. */
    final class Bridge {
        @JavascriptInterface public void ask(final String what) {
            final String action = "start".equals(what) ? START : "stop".equals(what) ? STOP : "";
            bg.execute(() -> {
                final String json = state(root(action + STATUS));
                web.post(() -> web.evaluateJavascript("window.deliver && deliver(" + json + ")", null));
            });
        }

        @JavascriptInterface public void copy() {
            if (command.isEmpty()) return;
            ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("ssh", command));
        }
    }

    /** Turns the script's key=value lines into the JSON the page expects. */
    String state(String out) {
        try {
            JSONObject j = new JSONObject();
            if (out == null || !out.contains("root=yes")) return j.put("root", false).toString();
            Map<String, String> m = new HashMap<>();
            for (String line : out.split("\n")) {
                int i = line.indexOf('=');
                if (i > 0) m.put(line.substring(0, i), line.substring(i + 1).trim());
            }
            String port = val(m, "port", "8022"), ip = val(m, "ip", ""), user = val(m, "user", "");
            command = ip.isEmpty() ? "" : "ssh -p " + port + " " + user + "@" + ip;
            j.put("root", true).put("on", "on".equals(m.get("state"))).put("port", port).put("ip", ip).put("user", user);
            j.put("keyonly", "no".equals(m.get("pw")));       // OpenSSH allows passwords unless the config says no
            j.put("sessions", num(m.get("sessions"))).put("since", num(m.get("since")));
            return j.toString();
        } catch (Exception e) { return "{\"root\":false}"; }
    }

    static String val(Map<String, String> m, String k, String d) { String v = m.get(k); return v == null || v.isEmpty() ? d : v; }
    static long num(String s) { try { return Long.parseLong(s.trim()); } catch (Exception e) { return 0; } }

    /** Feeds a script to one root shell and returns what it printed, or null when root is not available.
     *  --mount-master: an app's own root shell cannot see other apps' folders, Termux's included. */
    static String root(String script) {
        try {
            Process pr = new ProcessBuilder("su", "--mount-master").redirectErrorStream(true).start();
            OutputStream o = pr.getOutputStream();
            o.write((script + "\nexit\n").getBytes("UTF-8"));
            o.close();
            BufferedReader r = new BufferedReader(new InputStreamReader(pr.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (String l; (l = r.readLine()) != null; ) sb.append(l).append('\n');
            pr.waitFor();
            return sb.toString();
        } catch (Exception e) { return null; }
    }
}
