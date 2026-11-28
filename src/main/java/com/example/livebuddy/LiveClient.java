package com.example.livebuddy;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.Locale;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CountDownLatch;

/**
 * Connects to a local relay that forwards TikTok Live events as JSON:
 * {"event":"follow"|"gift","data":{uniqueId,nickname,profilePictureUrl,giftName,diamondCount,repeatCount,giftType,repeatEnd}}
 * Reconnects automatically while started.
 */
public final class LiveClient {
    private final BuddyState state;
    private volatile boolean wanted;
    private volatile Thread thread;
    private volatile WebSocket socket;
    private volatile String status = "disconnected";

    public LiveClient(BuddyState state) {
        this.state = state;
    }

    public String status() {
        return status;
    }

    public boolean isRunning() {
        return wanted;
    }

    public synchronized void start(String url) {
        stop();
        wanted = true;
        status = "connecting to " + url;
        Thread t = new Thread(() -> loop(url), "LiveBuddy-WS");
        t.setDaemon(true);
        thread = t;
        t.start();
    }

    public synchronized void stop() {
        wanted = false;
        WebSocket ws = socket;
        if (ws != null) {
            try {
                ws.abort();
            } catch (Exception ignored) {
            }
        }
        Thread t = thread;
        if (t != null) t.interrupt();
        status = "disconnected";
    }

    private void loop(String url) {
        HttpClient http = HttpClient.newHttpClient();
        while (wanted) {
            CountDownLatch closed = new CountDownLatch(1);
            try {
                socket = http.newWebSocketBuilder().buildAsync(URI.create(url), new Listener(closed)).join();
                status = "connected to " + url;
                closed.await();
            } catch (InterruptedException e) {
                return;
            } catch (Exception e) {
                status = "can't reach relay (" + url + "), retrying...";
            }
            if (!wanted) return;
            try {
                Thread.sleep(3000);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    private final class Listener implements WebSocket.Listener {
        private final CountDownLatch closed;
        private final StringBuilder buf = new StringBuilder();

        Listener(CountDownLatch closed) {
            this.closed = closed;
        }

        @Override
        public void onOpen(WebSocket ws) {
            ws.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
            buf.append(data);
            if (last) {
                String msg = buf.toString();
                buf.setLength(0);
                try {
                    handle(msg);
                } catch (Exception ignored) {
                }
            }
            ws.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket ws, int code, String reason) {
            status = "relay closed, retrying...";
            closed.countDown();
            return null;
        }

        @Override
        public void onError(WebSocket ws, Throwable error) {
            status = "relay error, retrying...";
            closed.countDown();
        }
    }

    private void handle(String text) {
        JsonObject root = JsonParser.parseString(text).getAsJsonObject();
        String ev = str(root, "event", "type").toLowerCase(Locale.ROOT);
        JsonObject d = root.has("data") && root.get("data").isJsonObject() ? root.getAsJsonObject("data") : root;

        String uid = str(d, "uniqueId", "userId", "id");
        String nick = str(d, "nickname", "displayName", "name");
        if (nick.isEmpty()) nick = uid;
        if (uid.isEmpty()) uid = nick;
        if (uid.isEmpty()) return;
        String avatar = avatar(d);

        switch (ev) {
            case "follow" -> state.follow(uid, nick, avatar);
            case "gift" -> {
                boolean streakable = num(d, "giftType", 0) == 1;
                if (streakable && !bool(d, "repeatEnd")) return; // only count a streak once it ends
                long diamonds = num(d, "diamondCount", 1) * Math.max(1, num(d, "repeatCount", 1));
                state.gift(uid, nick, avatar, diamonds, str(d, "giftName"));
            }
            default -> {
            }
        }
    }

    private static String avatar(JsonObject d) {
        String s = str(d, "profilePictureUrl", "avatarUrl");
        if (!s.isEmpty()) return s;
        JsonElement pp = d.get("profilePicture");
        if (pp != null && pp.isJsonObject()) {
            JsonElement urls = pp.getAsJsonObject().get("url");
            if (urls != null && urls.isJsonArray() && !urls.getAsJsonArray().isEmpty()) {
                return urls.getAsJsonArray().get(0).getAsString();
            }
        }
        return "";
    }

    private static String str(JsonObject o, String... keys) {
        for (String k : keys) {
            JsonElement e = o.get(k);
            if (e != null && e.isJsonPrimitive()) {
                String s = e.getAsString();
                if (!s.isBlank()) return s;
            }
        }
        return "";
    }

    private static long num(JsonObject o, String k, long def) {
        try {
            JsonElement e = o.get(k);
            if (e != null && e.isJsonPrimitive()) return e.getAsLong();
        } catch (Exception ignored) {
        }
        return def;
    }

    private static boolean bool(JsonObject o, String k) {
        JsonElement e = o.get(k);
        if (e == null || !e.isJsonPrimitive()) return false;
        if (e.getAsJsonPrimitive().isBoolean()) return e.getAsBoolean();
        try {
            return e.getAsInt() != 0;
        } catch (Exception ex) {
            return false;
        }
    }
}
