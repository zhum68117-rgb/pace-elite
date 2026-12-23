package com.pace.elite;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

public class GarminService {
    private static final String OAUTH_CONSUMER_URL = "https://thegarth.s3.amazonaws.com/oauth_consumer.json";
    private static final String DEFAULT_CONSUMER_KEY = "fc3e99d2-118c-44b8-8ae3-03370dde24c0";
    private static final String DEFAULT_CONSUMER_SECRET = "E08WAR897WEy2knn7aFBrvegVAf0AFdWBBF";
    private static final String UA_CONNECTMOBILE = "com.garmin.android.apps.connectmobile";
    private static final String PREFS_NAME = "pace_elite_garmin";
    private final SharedPreferences prefs;
    private final Transport transport;

    interface Transport {
        HttpResult request(String method, String url, String body, String bearer,
                           Map<String, String> headers) throws Exception;
    }

    public GarminService(Context context) {
        this(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE), GarminService::httpRequest);
    }

    GarminService(SharedPreferences prefs, Transport transport) {
        this.prefs = prefs;
        this.transport = transport;
    }

    public JSONObject status() {
        try {
            JSONObject o = new JSONObject();
            o.put("connected", hasGarminSession());
            o.put("account", prefs.getString("account", ""));
            o.put("cacheAccount", prefs.getString("cacheAccount", prefs.getString("account", "")));
            int sd = prefs.getInt("syncDays", 60);
            if (sd < 7) { sd = 60; }
            o.put("days", sd);
            return o;
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    public boolean hasGarminSession() {
        return !prefs.getString("accessToken", "").isEmpty()
                && !prefs.getString("oauth1Token", "").isEmpty()
                && !prefs.getString("oauth1Secret", "").isEmpty();
    }

    public void logout() {
        synchronized (prefs) {
            prefs.edit().remove("accessToken").remove("refreshToken").remove("expiresAt")
                    .remove("oauth1Token").remove("oauth1Secret").remove("account").remove("cacheAccount")
                    .remove("syncedAt").remove("lastError")
                    .remove("historyResumeOffset").remove("historyResumeBefore").apply();
        }
    }

    public static boolean isTrustedLoginUrl(String url) {
        if (url == null) return false;
        try {
            URI uri = URI.create(url);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getRawUserInfo() == null
                    && (uri.getPort() == -1 || uri.getPort() == 443)
                    && ("sso.garmin.cn".equalsIgnoreCase(uri.getHost())
                        || "connect.garmin.cn".equalsIgnoreCase(uri.getHost()));
        } catch (IllegalArgumentException invalidUrl) {
            return false;
        }
    }

    private static String field(JSONObject data, String key) {
        return data.opt(key) instanceof String ? data.optString(key, "").trim() : "";
    }

    private static JSONObject parseLoginResponse(String body) {
        try {
            return new JSONObject(body == null ? "" : body);
        } catch (org.json.JSONException malformed) {
            // A JSON parser error can include the response body and raw credentials.
            throw new IllegalStateException("佳明登录响应无效，请重新登录");
        }
    }

    private static String profileAccount(JSONObject profile) {
        String display = field(profile, "displayName");
        return display.isEmpty() ? field(profile, "fullName") : display;
    }

    private static String cacheIdentity(JSONObject profile, String previous) {
        String id = "";
        for (String key : new String[]{"profileId", "userProfileId"}) {
            if (profile.isNull(key)) continue;
            String raw = profile.optString(key, "").trim();
            if (!raw.isEmpty() && !"0".equals(raw)) {
                id = "id:" + raw;
                break;
            }
        }
        String display = field(profile, "displayName");
        String identity = id.isEmpty() ? display : id;
        if (identity.isEmpty()) throw new IllegalStateException("无法核对佳明账号，请重新登录");
        // v3.6.0 stored only displayName. Upgrade the key when a numeric ID becomes available.
        if (previous != null && !previous.isEmpty() && !previous.equals(identity)
                && (previous.startsWith("id:") || !previous.equals(display))) {
            throw new IllegalStateException("本机已有其他佳明账号的数据。请登录原账号，或先备份并重置本机数据");
        }
        return identity;
    }

    public String connectWithTicket(String ticket) throws Exception {
        return connectWithTicket(ticket, prefs.getString("cacheAccount", prefs.getString("account", "")));
    }

    public String connectWithTicket(String ticket, String cacheAccount) throws Exception {
        if (ticket == null || ticket.trim().isEmpty()) throw new IllegalArgumentException("佳明登录凭据为空，请重新登录");
        String consumerKey = prefs.getString("consumerKey", DEFAULT_CONSUMER_KEY);
        String consumerSecret = prefs.getString("consumerSecret", DEFAULT_CONSUMER_SECRET);
        try {
            JSONObject consumer = new JSONObject(httpGetString(OAUTH_CONSUMER_URL, null, null));
            String key = field(consumer, "consumer_key");
            String secret = field(consumer, "consumer_secret");
            if (!key.isEmpty() && !secret.isEmpty()) {
                consumerKey = key;
                consumerSecret = secret;
            }
        } catch (Exception ignored) {
            // Fall back to the last verified pair, or the bundled defaults for a new installation.
        }
        String[] oauth1 = parseForm(getOauth1Token(ticket.trim(), consumerKey, consumerSecret));
        if (oauth1[0].trim().isEmpty() || oauth1[1].trim().isEmpty()) {
            throw new IllegalStateException("佳明授权返回不完整，请重新登录");
        }
        // Verify the new session before replacing any part of the current session.
        JSONObject oauth2 = exchangeOauth1ForOauth2(oauth1[0], oauth1[1], consumerKey, consumerSecret);
        String body = httpGetString("https://connectapi.garmin.cn/userprofile-service/socialProfile",
                "Bearer " + field(oauth2, "access_token"), null);
        JSONObject profile = parseLoginResponse(body);
        String account = profileAccount(profile);
        String identity = cacheIdentity(profile, cacheAccount);
        if (account.isEmpty()) throw new IllegalStateException("佳明未返回账号信息，请重新登录");
        synchronized (prefs) {
            storeAccessToken(prefs.edit().putString("oauth1Token", oauth1[0])
                    .putString("oauth1Secret", oauth1[1])
                    .putString("consumerKey", consumerKey).putString("consumerSecret", consumerSecret)
                    .putString("account", account).putString("cacheAccount", identity)
                    .remove("lastError").remove("syncedAt")
                    .remove("historyResumeOffset").remove("historyResumeBefore"), oauth2);
        }
        return new JSONObject().put("account", account).toString();
    }

    public JSONObject pushWorkouts(String workoutsJson, String date) throws Exception {
        if (date == null || !date.matches("\\d{4}-\\d{2}-\\d{2}")) {
            throw new IllegalArgumentException("训练日期格式无效：" + date);
        }
        try {
            LocalDate.parse(date);
        } catch (DateTimeParseException invalidDate) {
            throw new IllegalArgumentException("训练日期无效：" + date);
        }
        JSONArray arr = new JSONArray(workoutsJson);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject workout = arr.getJSONObject(i);
            JSONArray segments = workout.optJSONArray("workoutSegments");
            if (field(workout, "workoutName").isEmpty() || segments == null || segments.length() == 0) {
                throw new IllegalArgumentException("第 " + (i + 1) + " 个训练缺少名称或训练段");
            }
            for (int j = 0; j < segments.length(); j++) {
                JSONArray steps = segments.getJSONObject(j).optJSONArray("workoutSteps");
                if (steps == null || steps.length() == 0) throw new IllegalArgumentException("训练段缺少步骤");
            }
        }
        String session = prefs.getString("oauth1Token", "");
        JSONObject out = new JSONObject();
        out.put("date", date);
        JSONArray results = new JSONArray();
        boolean allOk = arr.length() > 0;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject w = arr.getJSONObject(i);
            JSONObject row = new JSONObject();
            row.put("name", w.optString("workoutName", w.optString("name", "")));
            try {
                String resp = apiRequest("POST", "/workout-service/workout", w.toString(), session);
                if (resp == null || resp.trim().isEmpty()) throw new Exception("佳明未返回训练 ID");
                JSONObject created;
                try {
                    created = new JSONObject(resp);
                } catch (org.json.JSONException malformed) {
                    throw new IllegalStateException("无法确认训练是否已创建，请在佳明核对后再试");
                }
                String id = created.optString("workoutId", "");
                if (!id.matches("[1-9][0-9]*")) throw new IllegalStateException("创建训练失败：未返回有效 workoutId");
                long wid = Long.parseLong(id);
                row.put("workoutId", wid);
                JSONObject dateBody = new JSONObject();
                dateBody.put("date", date);
                try {
                    apiRequest("POST", "/workout-service/schedule/" + wid, dateBody.toString(), session);
                } catch (Exception scheduleError) {
                    // Do not leave an orphan workout visible in the Garmin library when scheduling fails.
                    try {
                        apiRequest("DELETE", "/workout-service/workout/" + wid, null, session);
                        row.put("cleanupOk", true);
                    } catch (Exception cleanupError) {
                        row.put("cleanupOk", false);
                        throw new IllegalStateException("排程失败且未能清理训练 " + wid + "，请在佳明核对后再试", scheduleError);
                    }
                    throw scheduleError;
                }
                row.put("scheduled", true);
                row.put("ok", true);
            } catch (Exception e) {
                allOk = false;
                row.put("ok", false);
                row.put("error", e.getMessage() != null ? e.getMessage() : e.toString());
            }
            results.put(row);
        }
        out.put("results", results);
        out.put("ok", allOk);
        return out;
    }

    private String getOauth1Token(String ticket, String consumerKey, String consumerSecret) throws Exception {
        String base = "https://connectapi.garmin.cn/oauth-service/oauth/preauthorized";
        List<String[]> params = new ArrayList<>();
        params.add(new String[]{"ticket", ticket});
        params.add(new String[]{"login-url", "https://sso.garmin.cn/sso/embed"});
        params.add(new String[]{"accepts-mfa-tokens", "true"});
        String oauthHeader = oauth1Authorization("GET", base, params, consumerKey, consumerSecret, null, null);
        Map<String, String> headers = new HashMap<>();
        headers.put("Authorization", oauthHeader);
        headers.put("User-Agent", UA_CONNECTMOBILE);
        return httpGetString(queryUrl(base, params), null, headers);
    }

    private JSONObject exchangeOauth1ForOauth2(String oauth1Token, String oauth1Secret,
                                         String consumerKey, String consumerSecret) throws Exception {
        String base = "https://connectapi.garmin.cn/oauth-service/oauth/exchange/user/2.0";
        List<String[]> params = new ArrayList<>();
        String oauthQuery = oauth1Query("POST", base, params, consumerKey, consumerSecret, oauth1Token, oauth1Secret);
        String url = base + "?" + oauthQuery;
        Map<String, String> headers = new HashMap<>();
        headers.put("User-Agent", UA_CONNECTMOBILE);
        headers.put("Content-Type", "application/x-www-form-urlencoded");
        JSONObject oauth2 = parseLoginResponse(httpPostString(url, null, headers));
        if (field(oauth2, "access_token").isEmpty() || oauth2.optLong("expires_in", 3600) <= 0) {
            throw new IllegalStateException("佳明令牌无效，请重新登录");
        }
        return oauth2;
    }

    private static void storeAccessToken(SharedPreferences.Editor editor, JSONObject oauth2) {
        editor.putString("accessToken", field(oauth2, "access_token"))
                .putString("refreshToken", field(oauth2, "refresh_token"))
                .putLong("expiresAt", System.currentTimeMillis() / 1000L + oauth2.optLong("expires_in", 3600))
                .apply();
    }

    public synchronized String ensureAccessToken() throws Exception {
        String access = prefs.getString("accessToken", "");
        long expiresAt = prefs.getLong("expiresAt", 0);
        if (!access.isEmpty() && expiresAt > System.currentTimeMillis() / 1000L + 60) {
            return access;
        }
        String oauth1Token = prefs.getString("oauth1Token", "");
        String oauth1Secret = prefs.getString("oauth1Secret", "");
        if (oauth1Token.isEmpty() || oauth1Secret.isEmpty()) throw new IllegalStateException("尚未连接佳明账号");
        JSONObject oauth2 = exchangeOauth1ForOauth2(oauth1Token, oauth1Secret,
                prefs.getString("consumerKey", DEFAULT_CONSUMER_KEY),
                prefs.getString("consumerSecret", DEFAULT_CONSUMER_SECRET));
        synchronized (prefs) {
            checkSession(oauth1Token);
            storeAccessToken(prefs.edit(), oauth2);
        }
        return field(oauth2, "access_token");
    }

    private void checkSession(String token) {
        if (token.isEmpty() || !token.equals(prefs.getString("oauth1Token", ""))) {
            throw new IllegalStateException("佳明账号已退出或切换，请重新操作");
        }
    }

    private static class ApiException extends java.io.IOException {
        final int code;

        ApiException(int code) {
            super(code == 401 ? "佳明授权已过期，请重新登录" :
                    code == 429 ? "佳明请求过于频繁，请稍后重试" : "佳明接口 HTTP " + code);
            this.code = code;
        }
    }

    private synchronized String retryAccessToken(String session, String rejected) throws Exception {
        synchronized (prefs) {
            checkSession(session);
            // Concurrent requests can both see 401. Never expire the other request's fresh token.
            if (rejected.equals(prefs.getString("accessToken", ""))) {
                prefs.edit().putLong("expiresAt", 0).apply();
            }
        }
        String refreshed = ensureAccessToken();
        checkSession(session);
        return refreshed;
    }

    private String apiGet(String path) throws Exception {
        return apiRequest("GET", path, null, prefs.getString("oauth1Token", ""));
    }

    private String apiRequest(String method, String path, String body, String session) throws Exception {
        String access = ensureAccessToken();
        checkSession(session);
        String url = "https://connectapi.garmin.cn" + path;
        Map<String, String> headers = new HashMap<>();
        if (!"GET".equals(method)) {
            headers.put("User-Agent", UA_CONNECTMOBILE);
            headers.put("NK", "NT");
            if (body != null) headers.put("Content-Type", "application/json");
        }
        HttpResult result = transport.request(method, url, body, "Bearer " + access, headers);
        if (result.code == 401) {
            access = retryAccessToken(session, access);
            result = transport.request(method, url, body, "Bearer " + access, headers);
        }
        if (result.code == 204) return null;
        if (result.code < 200 || result.code >= 300) throw new ApiException(result.code);
        return result.body;
    }

    private byte[] apiGetBytes(String path) throws Exception {
        String session = prefs.getString("oauth1Token", "");
        String access = ensureAccessToken();
        checkSession(session);
        String url = "https://connectapi.garmin.cn" + path;
        BytesResult result = httpRequestBytes(url, "Bearer " + access, null);
        if (result.code == 401) {
            access = retryAccessToken(session, access);
            result = httpRequestBytes(url, "Bearer " + access, null);
        }
        if (result.code < 200 || result.code >= 300) throw new ApiException(result.code);
        return result.bytes == null ? new byte[0] : result.bytes;
    }

    private static class FitField {
        int num;
        int size;
    }

    private static class FitDef {
        int global;
        boolean big;
        int totalSize;
        int tsSize;
        ArrayList<FitField> fields = new ArrayList<FitField>();
    }

    private static class FitRecord {
        long ts;
        double hr = Double.NaN;
        double cad = Double.NaN;
        double speed = Double.NaN;
        double dist = Double.NaN;
        double lat = Double.NaN;
        double lon = Double.NaN;
        double alt = Double.NaN;
    }

    private static class FitLap {
        long startTs = -1;
        long endTs = -1;
        double timerSec = Double.NaN;
        double dist = Double.NaN;
        double avgHr = Double.NaN;
        double avgCad = Double.NaN;
    }

    private static class FitData {
        ArrayList<FitRecord> records = new ArrayList<FitRecord>();
        ArrayList<FitLap> laps = new ArrayList<FitLap>();
        double sessionAvgCad = Double.NaN;
        int sport = -1;
        int subSport = -1;
        double totalCalories = Double.NaN;
    }

    private static boolean isFitBytes(byte[] b) {
        return b != null && b.length >= 12 && b[8] == '.' && b[9] == 'F' && b[10] == 'I' && b[11] == 'T';
    }

    private static long readFitUInt(byte[] b, int pos, int size, boolean big) {
        long v = 0;
        if (big) {
            for (int i = 0; i < size; i++) v = (v << 8) | (b[pos + i] & 0xFFL);
        } else {
            for (int i = size - 1; i >= 0; i--) v = (v << 8) | (b[pos + i] & 0xFFL);
        }
        return v;
    }

    private static long fitValue(byte[] b, int pos, int size, boolean big) {
        long v = readFitUInt(b, pos, size, big);
        if (size == 1 && v == 0xFFL) return -1;
        if (size == 2 && v == 0xFFFFL) return -1;
        if (size >= 4 && v == 0xFFFFFFFFL) return -1;
        return v;
    }

    private static byte[] extractFitFromZip(byte[] data) throws Exception {
        ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(data));
        try {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (!entry.isDirectory() && entry.getName().toLowerCase(Locale.ROOT).endsWith(".fit")) {
                    byte[] fit = readAllBytes(zis, 25L * 1024 * 1024);
                    if (isFitBytes(fit)) return fit;
                }
            }
        } finally {
            try { zis.close(); } catch (Exception ignored) { }
        }
        throw new RuntimeException("ZIP 中未找到 FIT 文件");
    }

    private static FitData parseFit(byte[] data) throws Exception {
        if (!isFitBytes(data)) throw new RuntimeException("FIT 文件无效");
        int headerSize = data[0] & 0xFF;
        if (headerSize < 12 || headerSize > data.length) throw new RuntimeException("FIT 头部无效");
        long dataSize = readFitUInt(data, 4, 4, false);
        int dataEnd = (int) Math.min((long) data.length, (long) headerSize + dataSize);
        int pos = headerSize;
        FitDef[] defs = new FitDef[16];
        FitData out = new FitData();
        long lastTs = -1;
        while (pos < dataEnd) {
            int h = data[pos++] & 0xFF;
            boolean compressed = (h & 0x80) != 0;
            int local = compressed ? ((h >> 5) & 0x03) : (h & 0x0F);
            boolean isDef = !compressed && (h & 0x40) != 0;
            boolean devFlag = !compressed && (h & 0x20) != 0;
            if (isDef) {
                if (pos + 5 > dataEnd) break;
                pos++;
                int arch = data[pos++] & 0xFF;
                boolean big = arch == 1;
                int global = (int) readFitUInt(data, pos, 2, big);
                pos += 2;
                int count = data[pos++] & 0xFF;
                FitDef def = new FitDef();
                def.global = global;
                def.big = big;
                for (int i = 0; i < count; i++) {
                    if (pos + 3 > dataEnd) break;
                    FitField f = new FitField();
                    f.num = data[pos++] & 0xFF;
                    f.size = data[pos++] & 0xFF;
                    pos++;
                    def.fields.add(f);
                    def.totalSize += f.size;
                    if (f.num == 253) def.tsSize = f.size;
                }
                if (devFlag) {
                    if (pos >= dataEnd) break;
                    int devCount = data[pos++] & 0xFF;
                    for (int i = 0; i < devCount; i++) {
                        if (pos + 3 > dataEnd) break;
                        pos++;
                        int size = data[pos++] & 0xFF;
                        pos++;
                        FitField f = new FitField();
                        f.num = -1;
                        f.size = size;
                        def.fields.add(f);
                        def.totalSize += size;
                    }
                }
                defs[local] = def;
                continue;
            }
            FitDef def = defs[local];
            if (def == null) break;
            int size = def.totalSize - (compressed ? def.tsSize : 0);
            if (size < 0 || pos + size > dataEnd) break;
            long computedTs = -1;
            if (compressed && lastTs >= 0) {
                long base = (lastTs & ~31L) + (h & 0x1F);
                if (base < lastTs) base += 32;
                computedTs = base;
            }
            long ts = computedTs;
            long startTs = -1;
            double hr = Double.NaN, cad = Double.NaN, speed = Double.NaN, dist = Double.NaN;
            double lat = Double.NaN, lon = Double.NaN, alt = Double.NaN;
            double timerSec = Double.NaN, lapAvgHr = Double.NaN, lapAvgCad = Double.NaN;
            double sessionAvgCad = Double.NaN;
            int sport = -1, subSport = -1;
            double totalCalories = Double.NaN;
            int cur = pos;
            for (FitField f : def.fields) {
                int foff = cur;
                cur += f.size;
                if (compressed && f.num == 253) continue;
                if (f.num < 0) continue;
                if (f.num == 253) {
                    long v = fitValue(data, foff, f.size, def.big);
                    if (v >= 0) ts = v;
                    continue;
                }
                if (def.global == 20) {
                    if (f.num == 3) {
                        long v = fitValue(data, foff, f.size, def.big);
                        if (v > 0) hr = v;
                    } else if (f.num == 4) {
                        long v = fitValue(data, foff, f.size, def.big);
                        if (v > 0) cad = v;
                    } else if (f.num == 5) {
                        long v = fitValue(data, foff, f.size, def.big);
                        if (v >= 0) dist = v / 100.0;
                    } else if (f.num == 6) {
                        long v = fitValue(data, foff, f.size, def.big);
                        if (v >= 0) speed = v / 1000.0;
                    } else if (f.num == 73) {
                        long v = fitValue(data, foff, f.size, def.big);
                        if (v >= 0) speed = v / 1000.0;
                    } else if (f.num == 0) {
                        long v = fitValue(data, foff, f.size, def.big);
                        if (v >= 0 && v != 0x7FFFFFFFL) lat = ((int) v) * (180.0 / 2147483648.0);
                    } else if (f.num == 1) {
                        long v = fitValue(data, foff, f.size, def.big);
                        if (v >= 0 && v != 0x7FFFFFFFL) lon = ((int) v) * (180.0 / 2147483648.0);
                    } else if (f.num == 2) {
                        long v = fitValue(data, foff, f.size, def.big);
                        if (v >= 0) alt = v / 5.0 - 500.0;
                    }
                } else if (def.global == 19) {
                    if (f.num == 2) {
                        long v = fitValue(data, foff, f.size, def.big);
                        if (v >= 0) startTs = v;
                    } else if (f.num == 8) {
                        long v = fitValue(data, foff, f.size, def.big);
                        if (v >= 0) timerSec = v / 1000.0;
                    } else if (f.num == 9) {
                        long v = fitValue(data, foff, f.size, def.big);
                        if (v >= 0) dist = v / 100.0;
                    } else if (f.num == 15) {
                        long v = fitValue(data, foff, f.size, def.big);
                        if (v > 0) lapAvgHr = v;
                    } else if (f.num == 17) {
                        long v = fitValue(data, foff, f.size, def.big);
                        if (v > 0) lapAvgCad = v;
                    }
                } else if (def.global == 18) {
                    if (f.num == 5) {
                        long v = fitValue(data, foff, f.size, def.big);
                        if (v >= 0) sport = (int) v;
                    } else if (f.num == 6) {
                        long v = fitValue(data, foff, f.size, def.big);
                        if (v >= 0) subSport = (int) v;
                    } else if (f.num == 11) {
                        long v = fitValue(data, foff, f.size, def.big);
                        if (v >= 0) totalCalories = v;
                    } else if (f.num == 18) {
                        long v = fitValue(data, foff, f.size, def.big);
                        if (v > 0) sessionAvgCad = v;
                    }
                }
            }
            pos += size;
            if (ts >= 0) lastTs = ts;
            if (def.global == 20) {
                if (ts >= 0) {
                    FitRecord r = new FitRecord();
                    r.ts = ts;
                    r.hr = hr;
                    r.cad = cad;
                    r.speed = speed;
                    r.dist = dist;
                    r.lat = lat;
                    r.lon = lon;
                    r.alt = alt;
                    out.records.add(r);
                }
            } else if (def.global == 19) {
                FitLap l = new FitLap();
                l.startTs = startTs;
                l.endTs = ts;
                l.timerSec = timerSec;
                l.dist = dist;
                l.avgHr = lapAvgHr;
                l.avgCad = lapAvgCad;
                if (l.startTs >= 0 || l.endTs >= 0 || l.timerSec > 0) out.laps.add(l);
            }
            if (def.global == 18) {
                if (!Double.isNaN(sessionAvgCad)) out.sessionAvgCad = sessionAvgCad;
                if (sport >= 0) out.sport = sport;
                if (subSport >= 0) out.subSport = subSport;
                if (!Double.isNaN(totalCalories)) out.totalCalories = totalCalories;
            }
        }
        return out;
    }

    /**
     * Decode a local FIT file into plain records for the in-app importer (FIT / TCX / GPX import).
     * Units stay SI: speed m/s, distance m, altitude m; timestamps are FIT epoch seconds.
     */
    public static JSONObject readFitRaw(byte[] fitBytes) throws Exception {
        FitData fit = parseFit(fitBytes);
        JSONObject out = new JSONObject();
        JSONArray records = new JSONArray();
        for (FitRecord r : fit.records) {
            JSONObject o = new JSONObject();
            o.put("ts", r.ts);
            if (!Double.isNaN(r.hr)) o.put("hr", r.hr);
            if (!Double.isNaN(r.cad)) o.put("cad", r.cad);
            if (!Double.isNaN(r.speed)) o.put("speed", r.speed);
            if (!Double.isNaN(r.dist)) o.put("dist", r.dist);
            if (!Double.isNaN(r.lat) && !Double.isNaN(r.lon)) {
                o.put("lat", r.lat);
                o.put("lon", r.lon);
            }
            if (!Double.isNaN(r.alt)) o.put("alt", r.alt);
            records.put(o);
        }
        out.put("records", records);
        JSONArray laps = new JSONArray();
        for (FitLap l : fit.laps) {
            JSONObject o = new JSONObject();
            if (l.startTs >= 0) o.put("startTs", l.startTs);
            if (l.endTs >= 0) o.put("endTs", l.endTs);
            if (!Double.isNaN(l.timerSec)) o.put("timerSec", l.timerSec);
            if (!Double.isNaN(l.dist)) o.put("dist", l.dist);
            if (!Double.isNaN(l.avgHr)) o.put("avgHr", l.avgHr);
            if (!Double.isNaN(l.avgCad)) o.put("avgCad", l.avgCad);
            laps.put(o);
        }
        out.put("laps", laps);
        if (fit.sport >= 0) out.put("sport", fit.sport);
        if (fit.subSport >= 0) out.put("subSport", fit.subSport);
        if (!Double.isNaN(fit.totalCalories)) out.put("calories", fit.totalCalories);
        return out;
    }

    private static FitRecord nearestFitRecord(List<FitRecord> recs, long ts, long tol) {
        if (recs == null || recs.isEmpty()) return null;
        int lo = 0, hi = recs.size() - 1;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (recs.get(mid).ts < ts) lo = mid + 1;
            else hi = mid;
        }
        FitRecord best = null;
        long bestDiff = Long.MAX_VALUE;
        for (int k = Math.max(0, lo - 2); k <= Math.min(recs.size() - 1, lo + 2); k++) {
            long d = Math.abs(recs.get(k).ts - ts);
            if (d < bestDiff) {
                bestDiff = d;
                best = recs.get(k);
            }
        }
        return best != null && bestDiff <= tol ? best : null;
    }

    private static final long FIT_EPOCH_OFFSET = 631065600L;

    private static double median(double[] values, int n) {
        if (n <= 0) return Double.NaN;
        double[] a = Arrays.copyOf(values, n);
        Arrays.sort(a);
        return (n & 1) == 1 ? a[n / 2] : (a[n / 2 - 1] + a[n / 2]) / 2.0;
    }

    /**
     * Signal conditioning for elliptical cadence:
     * 1) Hampel filter on the original uneven timestamp sequence (removes spikes / 0 refills);
     * 2) resample onto a uniform 5 s grid by linear interpolation;
     * 3) zero-phase Gaussian low-pass (sigma 75 s, radius 225 s).
     * Returns a uniformly sampled, smooth series for display and lap averaging.
     */
    private static double[] hampelCadence(List<Long> validTs, List<Double> validCad) {
        int n = validTs.size();
        if (n == 0) return new double[0];
        double[] filtered = new double[n];
        for (int i = 0; i < n; i++) {
            long ti = validTs.get(i);
            int lo = i, hi = i;
            while (lo > 0 && ti - validTs.get(lo - 1) <= 30) lo--;
            while (hi + 1 < n && validTs.get(hi + 1) - ti <= 30) hi++;
            int count = hi - lo + 1;
            double[] vals = new double[count];
            for (int k = 0; k < count; k++) vals[k] = validCad.get(lo + k);
            double med = median(vals, count);
            double[] dev = new double[count];
            for (int k = 0; k < count; k++) dev[k] = Math.abs(vals[k] - med);
            double mad = median(dev, count);
            double threshold = Math.max(3.0 * 1.4826 * mad, 3.0);
            filtered[i] = Math.abs(validCad.get(i) - med) > threshold ? med : validCad.get(i);
        }
        return filtered;
    }

    /**
     * Time-weighted average of Hampel-filtered cadence over [startSec,endSec].
     * Skips gaps longer than 60 s so pauses / missing refills are not bridged.
     */
    private static double timeWeightedCadence(List<Long> ts, double[] vals, double startSec, double endSec) {
        int n = ts.size();
        if (n == 0 || endSec <= startSec) return Double.NaN;
        double sum = 0, dur = 0;
        for (int i = 0; i + 1 < n; i++) {
            double t0 = ts.get(i), t1 = ts.get(i + 1);
            double gap = t1 - t0;
            if (gap <= 0 || gap > 60) continue;
            double a = Math.max(t0, startSec), b = Math.min(t1, endSec);
            if (b <= a) continue;
            double v0 = vals[i], v1 = vals[i + 1];
            double fa = v0 + (v1 - v0) * (a - t0) / gap;
            double fb = v0 + (v1 - v0) * (b - t0) / gap;
            sum += (fa + fb) * 0.5 * (b - a);
            dur += b - a;
        }
        if (dur > 0) return sum / dur;
        // fallback: mean of points inside the window (or nearest one)
        double s = 0; int c = 0; double best = Double.NaN, bestDiff = Double.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            double t = ts.get(i);
            if (t >= startSec && t <= endSec) { s += vals[i]; c++; }
            double diff = Math.abs(t - (startSec + endSec) * 0.5);
            if (diff < bestDiff) { bestDiff = diff; best = vals[i]; }
        }
        return c > 0 ? s / c : best;
    }

    private static void buildSmoothedCadence(List<Long> validTs, List<Double> validCad,
                                             List<Long> outTs, List<Double> outCad) {
        int n = validTs.size();
        if (n == 0) return;
        double[] filtered = hampelCadence(validTs, validCad);
        double start = validTs.get(0);
        double end = validTs.get(n - 1);
        if (end <= start) end = start + 5.0;
        double step = 5.0;
        int m = (int) Math.ceil((end - start) / step) + 1;
        double[] gridT = new double[m];
        double[] gridV = new double[m];
        int j = 0;
        for (int k = 0; k < m; k++) {
            double t = start + k * step;
            if (t > end) t = end;
            while (j + 1 < n && validTs.get(j + 1) < t) j++;
            gridT[k] = t;
            if (t <= validTs.get(0)) gridV[k] = filtered[0];
            else if (t >= validTs.get(n - 1)) gridV[k] = filtered[n - 1];
            else {
                double t0 = validTs.get(j), t1 = validTs.get(j + 1);
                double v0 = filtered[j], v1 = filtered[j + 1];
                gridV[k] = t1 > t0 ? v0 + (v1 - v0) * (t - t0) / (t1 - t0) : v0;
            }
        }
        double sigma = 75.0, radius = 225.0;
        for (int k = 0; k < m; k++) {
            double sum = 0, wsum = 0;
            for (int q = 0; q < m; q++) {
                double dt = Math.abs(gridT[k] - gridT[q]);
                if (dt > radius) continue;
                double w = Math.exp(-0.5 * (dt / sigma) * (dt / sigma));
                sum += gridV[q] * w;
                wsum += w;
            }
            if (wsum > 1e-12) {
                outTs.add(Math.round(gridT[k]));
                outCad.add(sum / wsum);
            }
        }
    }

    private static double fitCadenceAt(List<Long> tsList, List<Double> cadList, double targetTs) {
        int n = tsList.size();
        if (n == 0) return Double.NaN;
        if (n == 1) return Math.abs(targetTs - tsList.get(0)) <= 300 ? cadList.get(0) : Double.NaN;
        if (targetTs < tsList.get(0) - 300 || targetTs > tsList.get(n - 1) + 300) return Double.NaN;
        int lo = 0, hi = n - 1;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (tsList.get(mid) < targetTs) lo = mid + 1; else hi = mid;
        }
        if (lo == 0) return cadList.get(0);
        double t0 = tsList.get(lo - 1), t1 = tsList.get(lo);
        double v0 = cadList.get(lo - 1), v1 = cadList.get(lo);
        return t1 > t0 ? v0 + (v1 - v0) * (targetTs - t0) / (t1 - t0) : v0;
    }

    private static double fitCadenceAverage(List<Long> tsList, List<Double> cadList, double startSec, double endSec) {
        if (endSec <= startSec) return Double.NaN;
        double step = 5.0;
        double sum = 0, cnt = 0;
        for (double t = startSec; t <= endSec + 1e-6; t += step) {
            double v = fitCadenceAt(tsList, cadList, t);
            if (!Double.isNaN(v) && v > 0) { sum += v; cnt += 1; }
        }
        if (cnt > 0) return sum / cnt;
        return fitCadenceAt(tsList, cadList, (startSec + endSec) / 2.0);
    }

    private static void applyFitCadence(FitData fit, JSONArray samples, JSONArray splits, JSONObject out, double samplesBaseTsMs) throws Exception {
        if (fit == null) return;
        if (fit.records.size() > 1) {
            Collections.sort(fit.records, new Comparator<FitRecord>() {
                public int compare(FitRecord a, FitRecord b) {
                    return a.ts < b.ts ? -1 : (a.ts > b.ts ? 1 : 0);
                }
            });
        }
        List<Long> validTs = new ArrayList<>();
        List<Double> validCad = new ArrayList<>();
        long firstTs = -1, lastTs = -1;
        for (FitRecord r : fit.records) {
            if (r.ts > 0) {
                if (firstTs < 0) firstTs = r.ts;
                lastTs = r.ts;
            }
            if (r.ts > 0 && !Double.isNaN(r.cad) && r.cad > 0 && r.cad <= 250) {
                validTs.add(r.ts); validCad.add(r.cad);
            }
        }
        double baseFitTs = Double.NaN;
        if (!Double.isNaN(samplesBaseTsMs) && samplesBaseTsMs > 0) {
            if (samplesBaseTsMs > 1e11) baseFitTs = samplesBaseTsMs / 1000.0 - FIT_EPOCH_OFFSET;
            else if (samplesBaseTsMs > 1e9) baseFitTs = samplesBaseTsMs - FIT_EPOCH_OFFSET;
            else baseFitTs = samplesBaseTsMs;
        }
        if (Double.isNaN(baseFitTs)) baseFitTs = firstTs >= 0 ? firstTs : 0;
        List<Long> cadTs = new ArrayList<>();
        List<Double> cadVals = new ArrayList<>();
        double[] filtered = hampelCadence(validTs, validCad);
        buildSmoothedCadence(validTs, validCad, cadTs, cadVals);
        if (cadTs.isEmpty()) { cadTs = validTs; cadVals = validCad; }
        double avg = Double.NaN;
        if (!Double.isNaN(fit.sessionAvgCad) && fit.sessionAvgCad > 0) {
            avg = fit.sessionAvgCad;
        } else if (!fit.laps.isEmpty()) {
            double wsum = 0, wdur = 0;
            for (FitLap l : fit.laps) {
                if (!Double.isNaN(l.avgCad) && l.avgCad > 0 && l.timerSec > 0) {
                    wsum += l.avgCad * l.timerSec;
                    wdur += l.timerSec;
                }
            }
            if (wdur > 0) avg = wsum / wdur;
        }
        if (Double.isNaN(avg) && validTs.size() > 0) {
            double start = validTs.get(0);
            double end = validTs.get(validTs.size() - 1);
            if (end <= start) end = start + 1;
            avg = timeWeightedCadence(validTs, filtered, start, end);
        }
        if (Double.isNaN(avg)) {
            double t2 = 0; int c2 = 0;
            for (FitLap l : fit.laps) {
                if (!Double.isNaN(l.avgCad) && l.avgCad > 0) { t2 += l.avgCad; c2++; }
            }
            if (c2 > 0) avg = t2 / c2;
        }
        if (!Double.isNaN(avg) && avg > 0) {
            out.put("avgCadence", round2(avg));
            JSONObject act = out.optJSONObject("activity");
            if (act != null) act.put("cadence", round2(avg));
        }
        if (samples.length() == 0 && fit.records.size() > 0) {
            int step = fit.records.size() > 1500 ? (int) Math.ceil(fit.records.size() / 1500.0) : 1;
            for (int i = 0; i < fit.records.size(); i += step) {
                FitRecord r = fit.records.get(i);
                if (r.ts <= 0) continue;
                JSONObject s = new JSONObject();
                s.put("t", round2(r.ts - baseFitTs));
                if (!Double.isNaN(r.hr) && r.hr > 0) s.put("hr", round2(r.hr));
                double cv = fitCadenceAt(cadTs, cadVals, r.ts);
                if (!Double.isNaN(cv) && cv > 0) s.put("cad", round2(cv));
                if (!Double.isNaN(r.speed) && r.speed >= 0) s.put("speed", round2(r.speed));
                if (!Double.isNaN(r.dist) && r.dist >= 0) s.put("dist", round2(r.dist));
                samples.put(s);
            }
        } else {
            for (int i = 0; i < samples.length(); i++) {
                JSONObject s = samples.optJSONObject(i);
                if (s == null) continue;
                double tSec = s.optDouble("t", 0);
                long target = (long) Math.round(baseFitTs + tSec);
                double cv = fitCadenceAt(cadTs, cadVals, target);
                if (!Double.isNaN(cv) && cv > 0) s.put("cad", round2(cv));
                else if (s.has("cad") && s.optDouble("cad", 0) <= 0) s.remove("cad");
                FitRecord r = nearestFitRecord(fit.records, target, 10);
                if (r != null) {
                    if (!s.has("hr") && !Double.isNaN(r.hr) && r.hr > 0) s.put("hr", round2(r.hr));
                    if (!s.has("speed") && !Double.isNaN(r.speed) && r.speed >= 0) s.put("speed", round2(r.speed));
                    if (!s.has("dist") && !Double.isNaN(r.dist) && r.dist >= 0) s.put("dist", round2(r.dist));
                }
            }
        }
        if (splits.length() == 0 && !fit.laps.isEmpty()) {
            for (int i = 0; i < fit.laps.size(); i++) {
                FitLap lap = fit.laps.get(i);
                JSONObject x = new JSONObject();
                x.put("index", i + 1);
                x.put("name", "第 " + (i + 1) + " 段");
                if (!Double.isNaN(lap.timerSec)) x.put("durationSec", round2(lap.timerSec));
                if (!Double.isNaN(lap.dist)) x.put("distanceM", round2(lap.dist));
                if (!Double.isNaN(lap.avgHr)) x.put("avgHR", round2(lap.avgHr));
                if (!Double.isNaN(lap.avgCad)) x.put("cadence", round2(lap.avgCad));
                splits.put(x);
            }
        }
        boolean hasLaps = !fit.laps.isEmpty() && fit.laps.size() == splits.length();
        double cumulative = 0;
        for (int i = 0; i < splits.length(); i++) {
            JSONObject sp = splits.optJSONObject(i);
            if (sp == null) continue;
            double dur = sp.optDouble("durationSec", 0);
            FitLap lap = hasLaps ? fit.laps.get(i) : null;
            double startSec = -1, endSec = -1;
            if (lap != null) {
                startSec = lap.startTs >= 0 ? lap.startTs : (lap.endTs >= 0 && lap.timerSec > 0 ? (lap.endTs - lap.timerSec) : -1);
                endSec = lap.endTs >= 0 ? lap.endTs : (startSec >= 0 && lap.timerSec > 0 ? startSec + lap.timerSec : -1);
                if (startSec >= 0 && endSec <= startSec) endSec = startSec + Math.max(1, lap.timerSec);
            }
            if (startSec < 0 || endSec < 0) {
                if (dur <= 0) continue;
                startSec = baseFitTs + cumulative;
                endSec = startSec + dur;
            }
            cumulative += dur;
            double cadAvg = Double.NaN;
            if (lap != null && !Double.isNaN(lap.avgCad) && lap.avgCad > 0) cadAvg = lap.avgCad;
            if (Double.isNaN(cadAvg)) cadAvg = timeWeightedCadence(validTs, filtered, startSec, endSec);
            if (Double.isNaN(cadAvg)) cadAvg = fitCadenceAverage(cadTs, cadVals, startSec, endSec);
            if (!Double.isNaN(cadAvg) && cadAvg > 0) {
                sp.put("cadence", round2(cadAvg));
                sp.put("cadencePoints", validTs.size());
            }
        }
    }

    public JSONObject performActivityDetail(String activityId) throws Exception {
        if (activityId == null || !activityId.matches("[0-9A-Za-z_-]+")) {
            throw new RuntimeException("活动编号无效");
        }
        JSONObject out = new JSONObject();
        JSONObject summary = new JSONObject(apiGet("/activity-service/activity/" + activityId));
        JSONObject activity = normalizeActivity(summary);
        boolean run = isRun(activity);
        out.put("activity", activity);
        out.put("metrics", summary);

        JSONArray samples = new JSONArray();
        JSONArray route = new JSONArray();
        JSONObject detail = null;
        double detailFirstTs = Double.NaN;
        try {
            String body = apiGet("/activity-service/activity/" + activityId + "/details?maxChartSize=2000&maxPolylineSize=200&skipData=0");
            if (body != null && !body.trim().isEmpty()) detail = new JSONObject(body);
        } catch (Exception ignored) {
        }
        if (detail != null) {
            HashMap<String, Integer> index = new HashMap<>();
            JSONArray desc = detail.optJSONArray("metricDescriptors");
            if (desc != null) {
                for (int i = 0; i < desc.length(); i++) {
                    JSONObject d = desc.optJSONObject(i);
                    if (d == null) continue;
                    String key = d.optString("key", d.optString("metricKey", d.optString("name", "")));
                    int idx = d.optInt("metricsIndex", d.optInt("metrics_index", i));
                    if (!key.isEmpty()) index.put(key, idx);
                }
            }
            JSONArray metrics = detail.optJSONArray("activityDetailMetrics");
            if (metrics != null) {
                int step = metrics.length() > 1500 ? (int) Math.ceil(metrics.length() / 1500.0) : 1;
                double firstTs = Double.NaN;
                for (int i = 0; i < metrics.length(); i += step) {
                    JSONObject row = metrics.optJSONObject(i);
                    if (row == null) continue;
                    JSONArray vals = row.optJSONArray("metrics");
                    if (vals == null) continue;
                    double ts = metricValue(vals, index, "directTimestamp", "timestamp", "sumTimestamp");
                    if (Double.isNaN(firstTs) && !Double.isNaN(ts)) {
                        firstTs = ts;
                        if (Double.isNaN(detailFirstTs)) detailFirstTs = ts;
                    }
                    JSONObject s = new JSONObject();
                    if (!Double.isNaN(ts) && !Double.isNaN(firstTs)) {
                        s.put("t", round2((ts - firstTs) / 1000.0));
                    } else {
                        s.put("t", round2(i * 1.0));
                    }
                    double hr = metricValue(vals, index, "directHeartRate", "heartRate");
                    if (!Double.isNaN(hr) && hr > 0) s.put("hr", round2(hr));
                    double speed = metricValue(vals, index, "directSpeed", "speed");
                    if (!Double.isNaN(speed) && speed >= 0) s.put("speed", round2(speed));
                    double dist = metricValue(vals, index, "sumDistance", "directDistance", "distance");
                    if (!Double.isNaN(dist) && dist >= 0) s.put("dist", round2(dist));
                    double lat = metricValue(vals, index, "directLatitude", "latitude");
                    double lon = metricValue(vals, index, "directLongitude", "longitude");
                    if (!Double.isNaN(lat) && !Double.isNaN(lon) && Math.abs(lat) <= 90 && Math.abs(lon) <= 180
                            && (lat != 0 || lon != 0)) {
                        s.put("lat", round6(lat));
                        s.put("lon", round6(lon));
                    }
                    double alt = metricValue(vals, index, "directElevation", "elevation");
                    if (!Double.isNaN(alt)) s.put("alt", round2(alt));
                    // Garmin can report both single-foot and total steps on the very same sample.
                    double total = metricValue(vals, index, "directDoubleCadence", "doubleCadence");
                    boolean full = (run || !activity.has("typeKey")) && Double.isFinite(total) && total > 0;
                    double cad = full ? total : metricValue(vals, index, "directRunCadence", "directCadence", "runCadence", "cadence");
                    if (Double.isFinite(cad) && cad > 0) {
                        s.put("cad", round2(cad));
                        if (full) s.put("cadSpm", true);
                    }
                    double power = metricValue(vals, index, "directPower", "power");
                    if (!Double.isNaN(power) && power > 0) s.put("power", round2(power));
                    double gct = metricValue(vals, index, "directGroundContactTime", "groundContactTime");
                    if (!Double.isNaN(gct) && gct > 0) s.put("gct", round2(gct));
                    double vo = metricValue(vals, index, "directVerticalOscillation", "verticalOscillation");
                    if (!Double.isNaN(vo) && vo > 0) s.put("vo", round2(vo));
                    double stride = metricValue(vals, index, "directStrideLength", "strideLength");
                    if (!Double.isNaN(stride) && stride > 0) s.put("stride", round2(stride));
                    samples.put(s);
                }
            }
            JSONObject geo = detail.optJSONObject("geoPolylineDTO");
            if (geo != null) appendPolyline(route, geo.optJSONArray("polyline"));
            if (route.length() == 0) appendPolyline(route, detail.optJSONArray("polyline"));
        }
        if (route.length() < 2) {
            for (int i = 0; i < samples.length(); i++) {
                JSONObject s = samples.optJSONObject(i);
                if (s != null && s.has("lat") && s.has("lon")) {
                    route.put(new JSONArray().put(s.optDouble("lat")).put(s.optDouble("lon")));
                }
            }
        }
        if (route.length() > 1500) {
            JSONArray slim = new JSONArray();
            int step = (int) Math.ceil(route.length() / 1500.0);
            for (int i = 0; i < route.length(); i += step) slim.put(route.opt(i));
            route = slim;
        }
        out.put("samples", samples);
        out.put("route", route);

        JSONArray splits = new JSONArray();
        try {
            String body = apiGet("/activity-service/activity/" + activityId + "/splits");
            if (body != null && !body.trim().isEmpty()) {
                JSONObject sp = new JSONObject(body);
                JSONArray laps = sp.optJSONArray("lapDTOs");
                if (laps == null) laps = sp.optJSONArray("splits");
                if (laps != null) {
                    for (int i = 0; i < laps.length(); i++) {
                        JSONObject l = laps.optJSONObject(i);
                        if (l == null) continue;
                        JSONObject x = new JSONObject();
                        x.put("index", l.optInt("lapIndex", i + 1));
                        x.put("name", l.optString("name", ""));
                        x.put("durationSec", l.optDouble("duration", l.optDouble("durationSec", l.optDouble("elapsedDuration", 0))));
                        x.put("distanceM", l.optDouble("distance", l.optDouble("distanceM", 0)));
                        for (String key : new String[]{"intensityType", "lapType", "wktStepIndex", "workoutStepIndex",
                                "lapTrigger", "lapTriggerType", "intensity", "workoutStepType", "movingDuration", "elapsedDuration"}) {
                            if (!l.isNull(key)) x.put(key, l.opt(key));
                        }
                        x.put("avgHR", l.optDouble("averageHR", l.optDouble("avgHR", 0)));
                        x.put("maxHR", l.optDouble("maxHR", 0));
                        x.put("avgSpeed", l.optDouble("averageSpeed", l.optDouble("avgSpeed", 0)));
                        x.put("maxSpeed", l.optDouble("maxSpeed", 0));
                        if (run) copyStepAverage(x, l);
                        else copyMetric(x, "cadence", l, "averageBikingCadenceInRevPerMinute", "averageBikeCadence",
                                "averageCadence", "avgCadence", "avgRPM", "averageRunCadence", "avgDoubleCadence");
                        x.put("calories", l.optDouble("calories", 0));
                        x.put("elevGain", l.optDouble("elevationGain", 0));
                        x.put("elevLoss", l.optDouble("elevationLoss", 0));
                        splits.put(x);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        out.put("splits", splits);

        JSONArray exerciseSets = new JSONArray();
        try {
            String body = apiGet("/activity-service/activity/" + activityId + "/exerciseSets");
            if (body != null && !body.trim().isEmpty()) {
                exerciseSets = GarminExerciseSets.parse(new JSONTokener(body).nextValue());
            }
        } catch (Exception ignored) {
        }
        out.put("exerciseSets", exerciseSets);

        try {
            JSONObject act = out.optJSONObject("activity");
            String tk = act == null ? "" : act.optString("typeKey", "").toLowerCase(Locale.ROOT);
            String nm = act == null ? "" : act.optString("name", "").toLowerCase(Locale.ROOT);
            boolean elliptical = tk.contains("elliptical") || tk.contains("cross_trainer") || tk.contains("elliptic")
                    || nm.contains("椭圆") || summary.toString().toLowerCase(Locale.ROOT).contains("elliptical");
            if (elliptical) {
                byte[] raw = apiGetBytes("/download-service/files/activity/" + activityId);
                byte[] fitBytes = isFitBytes(raw) ? raw : ((raw.length >= 2 && raw[0] == 'P' && raw[1] == 'K') ? extractFitFromZip(raw) : null);
                if (fitBytes != null) {
                    FitData fit = parseFit(fitBytes);
                    applyFitCadence(fit, samples, splits, out, detailFirstTs);
                    out.put("fit", new JSONObject().put("records", fit.records.size()).put("laps", fit.laps.size()));
                }
            }
        } catch (Exception ignored) {
        }

        JSONArray zones = new JSONArray();
        try {
            String body = apiGet("/activity-service/activity/" + activityId + "/heartRateZones");
            if (body != null && !body.trim().isEmpty()) {
                Object parsed = new JSONTokener(body).nextValue();
                JSONArray arr = null;
                if (parsed instanceof JSONArray) arr = (JSONArray) parsed;
                else if (parsed instanceof JSONObject) arr = ((JSONObject) parsed).optJSONArray("heartRateZones");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject z = arr.optJSONObject(i);
                        if (z == null) continue;
                        JSONObject x = new JSONObject();
                        int num = z.optInt("zoneNumber", i + 1);
                        x.put("zone", num);
                        x.put("name", z.optString("displayName", z.optString("name", "Z" + num)));
                        x.put("minHR", z.optDouble("minHeartRate", z.optDouble("minHR", 0)));
                        x.put("maxHR", z.optDouble("maxHeartRate", z.optDouble("maxHR", 0)));
                        x.put("seconds", z.optDouble("secsInZone", z.optDouble("secondsInZone", z.optDouble("duration", 0))));
                        double percent = z.optDouble("percentInZone", z.optDouble("percent", Double.NaN));
                        if (Double.isFinite(percent)) x.put("percent", percent);
                        zones.put(x);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        out.put("hrZones", zones);
        if (run) normalizeRunCadence(out);
        return out;
    }

    static boolean isRun(JSONObject activity) {
        String type = field(activity, "typeKey");
        if (type.isEmpty()) type = field(activity, "type");
        type = type.toLowerCase(Locale.ROOT);
        if (type.isEmpty() || type.equals("unknown")) {
            String name = field(activity, "name");
            return name.contains("跑步") || name.contains("慢跑") || name.contains("室内跑");
        }
        return type.equals("run") || type.contains("running") || type.endsWith("_run") || type.equals("treadmill");
    }

    private static void copyStepAverage(JSONObject target, JSONObject source) throws org.json.JSONException {
        copyMetric(target, "cadence", source, "averageRunningCadenceInStepsPerMinute",
                "avgDoubleCadence", "averageDoubleCadence", "averageCadenceInStepsPerMinute");
        if (target.optDouble("cadence", 0) > 0) {
            target.put("cadSpm", true);
            return;
        }
        copyMetric(target, "cadence", source, "averageRunCadence", "avgRunCadence", "averageCadence",
                "avgCadence", "averageCadenceInRevPerMinute", "avgRPM");
    }

    // Apply a conversion to a whole stream, never to incidental low points during walking breaks.
    // Already-total values take precedence. Legacy caches stored only "cad", without a descriptor.
    static void normalizeRunCadence(JSONObject detail) throws org.json.JSONException {
        JSONObject act = detail.optJSONObject("activity");
        if (act == null) act = detail;
        if (!isRun(act) || detail.optBoolean("_runSpm", false)) return;
        JSONArray samples = detail.optJSONArray("samples");
        JSONArray laps = detail.optJSONArray("splits");
        ArrayList<Double> raw = new ArrayList<>(), total = new ArrayList<>();
        if (samples != null) {
            for (int i = 0; i < samples.length(); ++i) {
                JSONObject row = samples.optJSONObject(i);
                if (row == null) continue;
                double value = row.optDouble("cad", 0);
                if (value > 0 && Double.isFinite(value)) (row.optBoolean("cadSpm") ? total : raw).add(value);
            }
        }
        Collections.sort(raw);
        Collections.sort(total);
        double median = raw.isEmpty() ? 0 : raw.get(raw.size() / 2);
        double average = act.optDouble("cadence", 0);
        double anchor = !total.isEmpty() ? total.get(total.size() / 2)
                : (act.optBoolean("cadSpm") || average >= 120 ? average : 0);
        boolean half = halfCadence(median, anchor);
        if (half) {
            for (int i = 0; i < samples.length(); ++i) {
                JSONObject row = samples.optJSONObject(i);
                if (row == null || row.optBoolean("cadSpm")) continue;
                double value = row.optDouble("cad", 0);
                if (value > 0 && value < 120) row.put("cad", round2(2 * value));
            }
        }
        if (anchor == 0 && median > 0) anchor = half ? median * 2 : median;
        if (!act.optBoolean("cadSpm") && halfCadence(average, anchor)) {
            act.put("cadence", round2(average * 2));
        }
        if (laps != null) {
            for (int i = 0; i < laps.length(); ++i) {
                JSONObject lap = laps.optJSONObject(i);
                if (lap == null || lap.optBoolean("cadSpm")) continue;
                double value = lap.optDouble("cadence", 0);
                if (halfCadence(value, anchor)) lap.put("cadence", round2(value * 2));
            }
        }
        detail.put("_runSpm", true);
    }

    private static boolean halfCadence(double value, double anchor) {
        if (!(value > 0 && value < 120)) return false;
        return anchor > 0 ? value * 2 >= anchor * .75 && value * 2 <= anchor * 1.25 : value >= 60;
    }

    private static double metricValue(JSONArray vals, HashMap<String, Integer> index, String... keys) {
        for (String k : keys) {
            Integer idx = index.get(k);
            if (idx != null && idx >= 0 && idx < vals.length()) {
                Object v = vals.opt(idx);
                if (v instanceof Number) return ((Number) v).doubleValue();
            }
        }
        return Double.NaN;
    }

    private static double round6(double v) {
        return Math.round(v * 1000000.0) / 1000000.0;
    }

    private static void appendPolyline(JSONArray route, JSONArray pl) {
        if (pl == null) return;
        for (int i = 0; i < pl.length(); i++) {
            Object item = pl.opt(i);
            if (item instanceof JSONObject) {
                JSONObject p = (JSONObject) item;
                double lat = p.optDouble("lat", p.optDouble("latitude", Double.NaN));
                double lon = p.optDouble("lon", p.optDouble("longitude", Double.NaN));
                if (!Double.isNaN(lat) && !Double.isNaN(lon)) {
                    try {
                        route.put(new JSONArray().put(round6(lat)).put(round6(lon)));
                    } catch (Exception ignored) {
                    }
                }
            } else if (item instanceof JSONArray) {
                JSONArray p = (JSONArray) item;
                if (p.length() >= 2) {
                    double lat = p.optDouble(0);
                    double lon = p.optDouble(1);
                    if (!Double.isNaN(lat) && !Double.isNaN(lon)) {
                        try {
                            route.put(new JSONArray().put(round6(lat)).put(round6(lon)));
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
        }
    }

    public JSONObject performGarminSync(int days) throws Exception {
        return performGarminSync(days, "");
    }

    static LocalDate previousSyncDate(String lastSync, LocalDate today, ZoneId zone) {
        if (lastSync == null || lastSync.trim().isEmpty()) return null;
        String value = lastSync.trim().replace(' ', 'T');
        try {
            LocalDate day;
            if (value.length() == 10) {
                day = LocalDate.parse(value);
            } else {
                try {
                    day = OffsetDateTime.parse(value).atZoneSameInstant(zone).toLocalDate();
                } catch (DateTimeParseException noOffset) {
                    day = LocalDateTime.parse(value).toLocalDate();
                }
            }
            return day.isAfter(today) ? null : day;
        } catch (DateTimeParseException badTimestamp) {
            return null;
        }
    }

    private static final String ACTIVITY_SEARCH_PATH = "/activitylist-service/activities/search/activities?";
    private static final LocalDate HISTORY_FLOOR = LocalDate.of(2007, 1, 1);
    private static final int HISTORY_WINDOW_DAYS = 30;
    private static final int HISTORY_WINDOW_BUDGET = 36;
    private static final String HISTORY_PENDING_NOTICE = "已同步，更早的训练记录仍在补齐，稍后再同步会继续";

    // One activity-list walk. A partial walk keeps every record it already parsed and reports where
    // to resume, so one odd page can never erase progress or freeze the history at a fixed count.
    private static final class ActivityFetch {
        final JSONArray activities = new JSONArray();
        final Set<String> ids = new HashSet<>();
        boolean complete;
        String notice = "";
        int resumeOffset;
        String resumeBefore = "";
    }

    private void appendActivityBatch(ActivityFetch out, JSONArray batch, boolean incremental, LocalDate since) {
        for (int i = 0; i < batch.length(); i++) {
            JSONObject raw = batch.optJSONObject(i);
            if (raw == null) throw new IllegalStateException("佳明活动记录格式无效，请稍后重试");
            JSONObject act;
            try {
                act = normalizeActivity(raw);
                if (isRun(act) && !act.optBoolean("cadSpm") && halfCadence(act.optDouble("cadence", 0), 0)) {
                    act.put("cadence", round2(2 * act.optDouble("cadence")));
                    act.put("cadSpm", true);
                }
            } catch (org.json.JSONException malformed) {
                throw new IllegalStateException("佳明活动记录格式无效，请稍后重试");
            }
            String id = act.optString("id", "");
            if (id.isEmpty() || "null".equals(id)) throw new IllegalStateException("佳明活动缺少 ID，请稍后重试");
            if (!out.ids.add(id)) continue;
            String date = act.optString("date", "");
            if (incremental && since != null && !date.isEmpty() && date.compareTo(since.toString()) < 0) continue;
            out.activities.put(act);
        }
    }

    private static String oldestActivityDate(JSONArray activities) {
        String oldest = "";
        for (int i = 0; i < activities.length(); i++) {
            JSONObject act = activities.optJSONObject(i);
            String date = act == null ? "" : act.optString("date", "");
            if (date.length() < 10) continue;
            if (oldest.isEmpty() || date.compareTo(oldest) < 0) oldest = date;
        }
        return oldest;
    }

    // Newest activity date strictly earlier than `before`, or "" when none exists.
    private String newestActivityDateBefore(LocalDate before) throws Exception {
        if (before.isBefore(HISTORY_FLOOR)) return "";
        String body = apiGet(ACTIVITY_SEARCH_PATH + "start=0&limit=1&startDate=" + HISTORY_FLOOR + "&endDate=" + before);
        if (body == null || body.trim().isEmpty()) return "";
        JSONArray rows;
        try {
            rows = new JSONArray(body);
        } catch (org.json.JSONException malformed) {
            throw new IllegalStateException("佳明活动列表格式无效，已保留上次同步时间");
        }
        for (int i = 0; i < rows.length(); i++) {
            JSONObject raw = rows.optJSONObject(i);
            if (raw == null) continue;
            JSONObject act;
            try {
                act = normalizeActivity(raw);
            } catch (org.json.JSONException malformed) {
                throw new IllegalStateException("佳明活动记录格式无效，请稍后重试");
            }
            String date = act.optString("date", "");
            if (!date.isEmpty()) return date;
        }
        return "";
    }

    // Deltas stay bounded and strict: they must never look complete when a page failed.
    private void fetchDeltaActivities(ActivityFetch out, LocalDate since, LocalDate today) throws Exception {
        int pageSize = 50;
        String filter = "&startDate=" + since + "&endDate=" + today;
        for (int page = 0; page < 40; page++) {
            String body = apiGet(ACTIVITY_SEARCH_PATH + "start=" + (page * pageSize) + "&limit=" + pageSize + filter);
            if (body == null) return; // HTTP 204
            JSONArray batch;
            try {
                batch = new JSONArray(body);
            } catch (org.json.JSONException malformed) {
                throw new IllegalStateException("佳明活动列表格式无效，已保留上次同步时间");
            }
            int before = out.ids.size();
            appendActivityBatch(out, batch, true, since);
            if (batch.length() < pageSize) return;
            if (out.ids.size() == before) throw new IllegalStateException("佳明活动分页重复，请稍后重试");
        }
        throw new IllegalStateException("佳明增量活动过多，已保留上次同步时间");
    }

    // Full history: offset pages first, then a probe. A capped server can answer 204 for deep
    // offsets while older records exist, so "complete" is only reported after the probe and, when
    // older records are found, after walking them back in date windows from offset zero.
    private ActivityFetch fetchActivities(LocalDate since, LocalDate today, boolean incremental,
                                          int resumeOffset, String resumeBefore) throws Exception {
        ActivityFetch out = new ActivityFetch();
        if (incremental) {
            fetchDeltaActivities(out, since, today);
            out.complete = true;
            return out;
        }
        if (resumeBefore != null && !resumeBefore.isEmpty()) {
            backfillOlderWindows(out, LocalDate.parse(resumeBefore));
            return out;
        }
        int pageSize = 100;
        int base = Math.max(0, resumeOffset);
        boolean budgetSpent = true;
        for (int page = 0; page < 500; page++) {
            int start = base + page * pageSize;
            String body;
            try {
                body = apiGet(ACTIVITY_SEARCH_PATH + "start=" + start + "&limit=" + pageSize);
            } catch (Exception error) {
                if (page == 0 && base == 0) throw error;
                out.notice = HISTORY_PENDING_NOTICE;
                out.resumeOffset = start;
                return out;
            }
            if (body == null) { budgetSpent = false; break; } // HTTP 204: end of the offset list
            JSONArray batch;
            try {
                batch = new JSONArray(body);
            } catch (org.json.JSONException malformed) {
                if (page == 0 && base == 0) throw new IllegalStateException("佳明活动列表格式无效，已保留上次同步时间");
                out.notice = HISTORY_PENDING_NOTICE;
                out.resumeOffset = start;
                return out;
            }
            int before = out.ids.size();
            try {
                appendActivityBatch(out, batch, false, null);
            } catch (IllegalStateException malformed) {
                if (page == 0 && base == 0) throw malformed;
                out.notice = HISTORY_PENDING_NOTICE;
                out.resumeOffset = start;
                return out;
            }
            if (batch.length() < pageSize) { budgetSpent = false; break; }
            // The server ignored `start` and repeated the page: stop paging and use date windows.
            if (out.ids.size() == before) { budgetSpent = false; break; }
        }
        if (budgetSpent) {
            out.notice = HISTORY_PENDING_NOTICE;
            out.resumeOffset = base + 500 * pageSize;
            return out;
        }
        String oldest = oldestActivityDate(out.activities);
        if (oldest.isEmpty()) { out.complete = true; return out; }
        String older;
        try {
            older = newestActivityDateBefore(LocalDate.parse(oldest).minusDays(1));
        } catch (Exception error) {
            out.notice = HISTORY_PENDING_NOTICE;
            return out; // ids are merged again by the store, so a retry from zero loses nothing
        }
        if (older.isEmpty()) { out.complete = true; return out; }
        backfillOlderWindows(out, LocalDate.parse(older));
        return out;
    }

    // Walks older history backwards in date windows, paging from offset zero inside each window.
    // It never relies on deep offsets, so servers that cap them still return the complete history.
    private void backfillOlderWindows(ActivityFetch out, LocalDate cursor) {
        for (int window = 0; window < HISTORY_WINDOW_BUDGET; window++) {
            if (cursor.isBefore(HISTORY_FLOOR)) { out.complete = true; return; }
            LocalDate start = cursor.minusDays(HISTORY_WINDOW_DAYS - 1L);
            if (start.isBefore(HISTORY_FLOOR)) start = HISTORY_FLOOR;
            int got = 0;
            for (int page = 0; page < 20; page++) {
                String body;
                try {
                    body = apiGet(ACTIVITY_SEARCH_PATH + "start=" + (page * 100) + "&limit=100&startDate="
                            + start + "&endDate=" + cursor);
                } catch (Exception error) {
                    out.notice = HISTORY_PENDING_NOTICE;
                    out.resumeBefore = cursor.toString();
                    return;
                }
                if (body == null) break;
                JSONArray batch;
                try {
                    batch = new JSONArray(body);
                } catch (org.json.JSONException malformed) {
                    out.notice = HISTORY_PENDING_NOTICE;
                    out.resumeBefore = cursor.toString();
                    return;
                }
                int before = out.ids.size();
                try {
                    appendActivityBatch(out, batch, false, null);
                } catch (IllegalStateException malformed) {
                    out.notice = HISTORY_PENDING_NOTICE;
                    out.resumeBefore = cursor.toString();
                    return;
                }
                got += batch.length();
                if (batch.length() < 100) break;
                if (out.ids.size() == before) {
                    out.notice = HISTORY_PENDING_NOTICE;
                    out.resumeBefore = cursor.toString();
                    return;
                }
            }
            if (got > 0) { cursor = start.minusDays(1); continue; }
            // Empty window: jump straight to the next older day that has a record.
            String older;
            try {
                older = newestActivityDateBefore(cursor);
            } catch (Exception error) {
                out.notice = HISTORY_PENDING_NOTICE;
                out.resumeBefore = cursor.toString();
                return;
            }
            if (older.isEmpty()) { out.complete = true; return; }
            cursor = LocalDate.parse(older);
        }
        out.notice = HISTORY_PENDING_NOTICE;
        out.resumeBefore = cursor.toString();
    }

    // Optional watch-specific endpoints may legitimately return no data or be unsupported.
    // A retryable failure on health data must leave the prior cursor intact.
    private final class SyncRequests {
        int failures;

        String get(String path) throws Exception {
            try {
                String body = apiGet(path);
                // No watch data may be represented as HTTP 204, a blank body or JSON null.
                return body == null || body.trim().isEmpty() || "null".equals(body.trim()) ? null : body;
            } catch (ApiException error) {
                if (error.code == 401 || error.code == 429) throw error;
                if (error.code != 404 && error.code != 403) failures++;
                return null;
            }
        }

        JSONObject daily(String path) throws Exception {
            String body = get(path);
            if (body == null || "[]".equals(body.trim())) return null;
            try {
                return new JSONObject(body);
            } catch (org.json.JSONException malformed) {
                failures++;
                return null;
            }
        }

        void metrics(JSONObject out, String key, String path) throws Exception {
            String body = get(path);
            if (body == null) return;
            try {
                Object parsed = new JSONTokener(body).nextValue();
                if (parsed instanceof JSONObject) {
                    if (((JSONObject) parsed).length() > 0) out.put(key, parsed);
                } else if (parsed instanceof JSONArray) {
                    if (((JSONArray) parsed).length() > 0) out.put(key, parsed);
                } else failures++;
            } catch (org.json.JSONException malformed) {
                failures++;
            }
        }
    }

    public JSONObject performGarminSync(int days, String lastSync) throws Exception {
        return performGarminSync(days, lastSync, false);
    }

    // Only the running threshold endpoint supplies LTHR. Do not substitute max HR or a cycling value.
    static int runningThreshold(String body) {
        if (body == null || body.trim().isEmpty()) return 0;
        try {
            Object raw = new JSONTokener(body).nextValue();
            JSONArray rows = raw instanceof JSONArray ? (JSONArray) raw : new JSONArray().put(raw);
            int best = 0;
            String latest = "";
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.optJSONObject(i);
                if (row == null) continue;
                String sport = field(row, "sport").toLowerCase(Locale.ROOT);
                if (!sport.isEmpty() && !sport.equals("running") && !sport.equals("run")) continue;
                double hr = row.optDouble("heartRate", Double.NaN);
                if (!(hr >= 80 && hr <= 240)) hr = row.optDouble("hearRate", Double.NaN);
                String date = normalizeDate(field(row, "calendarDate"));
                if (hr >= 80 && hr <= 240 && date.compareTo(latest) >= 0) {
                    latest = date;
                    best = (int) Math.round(hr);
                }
            }
            return best;
        } catch (org.json.JSONException malformed) {
            return 0;
        }
    }

    // Keep one dated snapshot. Never combine times across dates or derive missing distances.
    static JSONObject racePredictions(String body) throws org.json.JSONException {
        if (body == null || body.trim().isEmpty()) return null;
        Object raw = new JSONTokener(body).nextValue();
        JSONArray rows = raw instanceof JSONArray ? (JSONArray) raw : new JSONArray().put(raw);
        JSONObject latest = null;
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null) continue;
            String date = normalizeDate(field(row, "calendarDate"));
            JSONObject snapshot = new JSONObject();
            for (String key : new String[]{"time5K", "time10K", "timeHalfMarathon", "timeMarathon"}) {
                double seconds = row.optDouble(key, Double.NaN);
                long rounded = Math.round(seconds);
                if (seconds >= 1 && rounded < 86400) snapshot.put(key, (int) rounded);
            }
            if (snapshot.length() == 0) continue;
            if (!date.isEmpty()) snapshot.put("calendarDate", date);
            if (latest == null || date.compareTo(field(latest, "calendarDate")) > 0) latest = snapshot;
        }
        return latest;
    }

    private void readRacePredictions(JSONObject out, String display, String session, String stamp) throws Exception {
        if (display.isEmpty()) return;
        String path = "/metrics-service/metrics/racepredictions/latest/" + percentEncode(display);
        JSONObject predictions = racePredictions(apiRequest("GET", path, null, session));
        if (predictions != null) out.put("racePredictions", predictions.put("fetchedAt", stamp));
    }

    // Deliberately independent of the full sync cursor, activity history and automatic coach.
    public JSONObject refreshPredictions() throws Exception {
        String session = prefs.getString("oauth1Token", "");
        checkSession(session);
        String owner = prefs.getString("cacheAccount", prefs.getString("account", ""));
        String raw = apiRequest("GET", "/userprofile-service/socialProfile", null, session);
        checkSession(session);
        JSONObject profile;
        try {
            profile = new JSONObject(raw == null ? "" : raw);
        } catch (org.json.JSONException invalid) {
            throw new IllegalStateException("无法读取佳明资料，请稍后重试");
        }
        cacheIdentity(profile, owner);
        JSONObject out = new JSONObject();
        try {
            readRacePredictions(out, field(profile, "displayName"), session,
                    LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)));
        } catch (ApiException error) {
            if (error.code != 404 && error.code != 403) throw error;
        } catch (org.json.JSONException invalid) {
            throw new IllegalStateException("佳明预测格式异常，请稍后重试");
        }
        checkSession(session);
        return out;
    }

    public JSONObject performGarminSync(int days, String lastSync, boolean includeThreshold) throws Exception {
        return performGarminSync(days, lastSync, includeThreshold, false);
    }

    public JSONObject performGarminSync(int days, String lastSync, boolean includeThreshold, boolean forceFullHistory) throws Exception {
        String session = prefs.getString("oauth1Token", "");
        checkSession(session);
        JSONObject out = new JSONObject();
        ZoneId zone = ZoneId.systemDefault();
        LocalDateTime now = LocalDateTime.now(zone);
        LocalDate today = now.toLocalDate();
        String syncedAt = now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT));
        LocalDate fullStart = today.minusDays(Math.max(1, days) - 1L);
        LocalDate previous = previousSyncDate(lastSync, today, zone);
        boolean recentCursor = previous != null && !previous.isBefore(fullStart);
        boolean incremental = !forceFullHistory && recentCursor;
        // Health, HRV and delta activities follow the last successful sync only. Backfilling old
        // activities must never turn a one-day delta into sixty days of health requests.
        LocalDate start = recentCursor ? previous : fullStart;
        out.put("incremental", incremental);
        SyncRequests requests = new SyncRequests();
        String account = prefs.getString("account", "");
        String identity = prefs.getString("cacheAccount", account);
        JSONObject profile = requests.daily("/userprofile-service/socialProfile");
        if (profile != null && profile.length() > 0) {
            identity = cacheIdentity(profile, identity);
            account = profileAccount(profile);
            synchronized (prefs) {
                checkSession(session);
                prefs.edit().putString("account", account).putString("cacheAccount", identity).apply();
            }
        }
        JSONObject details = new JSONObject().put("account", account).put("cacheAccount", identity);
        if (profile != null && !field(profile, "fullName").isEmpty()) details.put("name", field(profile, "fullName"));
        out.put("profile", details);
        ActivityFetch history;
        if (incremental) {
            history = fetchActivities(start, today, true, 0, "");
        } else {
            history = fetchActivities(start, today, false,
                    prefs.getInt("historyResumeOffset", 0), prefs.getString("historyResumeBefore", ""));
        }
        out.put("activities", history.activities);
        out.put("activityHistoryComplete", !incremental && history.complete);
        synchronized (prefs) {
            SharedPreferences.Editor cursor = prefs.edit();
            if (incremental || history.complete) {
                cursor.remove("historyResumeOffset").remove("historyResumeBefore").apply();
            } else if (!history.resumeBefore.isEmpty()) {
                cursor.putString("historyResumeBefore", history.resumeBefore).remove("historyResumeOffset").apply();
            } else if (history.resumeOffset > 0) {
                cursor.putInt("historyResumeOffset", history.resumeOffset).remove("historyResumeBefore").apply();
            }
        }

        String startStr = start.toString();
        String endStr = today.toString();
        int hrvDays = recentCursor ? Math.max(7, (int) ChronoUnit.DAYS.between(start, today) + 1)
                                   : Math.max(days, 60);
        String hrvStartStr = today.minusDays(hrvDays - 1L).toString();

        Map<String, JSONObject> hrvByDate = new HashMap<>();
        String range = requests.get("/hrv-service/hrv/daily/" + hrvStartStr + "/" + endStr);
        if (range == null || range.trim().isEmpty()) {
            range = requests.get("/hrv-service/hrv/" + hrvStartStr + "/" + endStr);
        }
        if (range != null && !range.trim().isEmpty()) parseHrvRange(range, hrvByDate);

        Map<String, Double> vo2ByDate = new HashMap<>();
        String maxMet = requests.get("/metrics-service/metrics/maxmet/daily/" + startStr + "/" + endStr);
        if (maxMet != null) {
            try {
                Object parsed = new JSONTokener(maxMet).nextValue();
                JSONArray values = parsed instanceof JSONArray ? (JSONArray) parsed : new JSONArray().put(parsed);
                for (int i = 0; i < values.length(); i++) {
                    JSONObject row = values.optJSONObject(i);
                    if (row == null) continue;
                    String date = normalizeDate(row.optString("calendarDate", row.optString("date", "")));
                    double vo2 = extractVo2(row);
                    if (!date.isEmpty() && Double.isFinite(vo2) && vo2 > 0) vo2ByDate.put(date, vo2);
                }
            } catch (org.json.JSONException malformed) {
                requests.failures++;
            }
        }

        requests.metrics(out, "trainingStatus", "/metrics-service/metrics/trainingstatus/aggregated/" + today);
        requests.metrics(out, "loadBalance", "/metrics-service/metrics/trainingloadbalance/latest/" + today);

        JSONArray health = new JSONArray();
        for (LocalDate date = start; !date.isAfter(today); date = date.plusDays(1)) {
            String d = date.toString();
            JSONObject rec = new JSONObject();
            rec.put("date", d);
            boolean any = false;

            checkSession(session);
            JSONObject sleep = requests.daily("/sleep-service/sleep/dailySleepData?date=" + d);
            if (sleep != null) {
                JSONObject dto = sleep.optJSONObject("dailySleepDTO");
                if (dto == null) dto = sleep;
                double sec = dto.optDouble("sleepTimeSeconds", Double.NaN);
                if (Double.isFinite(sec) && sec > 0) {
                    rec.put("sleepH", round2(sec / 3600.0));
                    any = true;
                }
                JSONObject scores = dto.optJSONObject("sleepScores");
                JSONObject overall = scores == null ? null : scores.optJSONObject("overall");
                int score = overall == null ? -1 : overall.optInt("value", -1);
                if (score >= 0 && score <= 100) {
                    rec.put("sleepScore", score);
                    any = true;
                }
            }

            JSONObject heart = requests.daily("/wellness-service/wellness/dailyHeartRate?date=" + d);
            if (heart != null) {
                int rhr = heart.optInt("restingHeartRate", -1);
                if (rhr > 0) {
                    rec.put("rhr", rhr);
                    any = true;
                }
                double avg7 = heart.optDouble("lastSevenDaysAvgRestingHeartRate", Double.NaN);
                if (Double.isFinite(avg7) && avg7 > 0) {
                    rec.put("rhrLow", Math.round(avg7 - 3));
                    rec.put("rhrHigh", Math.round(avg7 + 3));
                } else if (rhr > 0) {
                    rec.put("rhrLow", Math.max(1, rhr - 3));
                    rec.put("rhrHigh", rhr + 3);
                }
            }

            // Backfill missing days once, and only within the actual delta window.
            JSONObject cachedHrv = hrvByDate.get(d);
            if (cachedHrv == null) {
                String body = requests.get("/hrv-service/hrv/" + d);
                if (body == null || body.trim().isEmpty()) body = requests.get("/hrv-service/hrv/daily/" + d);
                if (body == null || body.trim().isEmpty()) body = requests.get("/hrv-service/hrv/daily/" + d + "/" + d);
                if (body != null && !body.trim().isEmpty()) {
                    parseHrvRange(body, hrvByDate);
                    cachedHrv = hrvByDate.get(d);
                    if (cachedHrv == null && body.trim().startsWith("{")) {
                        try {
                            JSONObject root = new JSONObject(body);
                            if (hrvDate(root).isEmpty()) {
                                cachedHrv = new JSONObject();
                                collectHrv(cachedHrv, root);
                            }
                        } catch (org.json.JSONException malformed) {
                            requests.failures++;
                        }
                    }
                }
            }
            if (cachedHrv != null) {
                for (String key : new String[]{"hrv", "hrvStatus", "hrvLow", "hrvHigh"}) {
                    if (cachedHrv.has(key)) rec.put(key, cachedHrv.opt(key));
                }
                any |= cachedHrv.has("hrv") || cachedHrv.has("hrvStatus");
            }

            JSONObject stressData = requests.daily("/wellness-service/wellness/dailyStress/" + d);
            int stress = stressData == null ? -1 : stressData.optInt("avgStressLevel", -1);
            if (stress >= 0 && stress <= 100) {
                rec.put("stress", stress);
                any = true;
            }
            Double vo2 = vo2ByDate.get(d);
            if (vo2 != null) {
                rec.put("vo2", vo2);
                any = true;
            }
            if (any) health.put(rec);
        }
        for (Map.Entry<String, JSONObject> e : hrvByDate.entrySet()) {
            String hd = e.getKey();
            if (hd.compareTo(hrvStartStr) < 0 || hd.compareTo(endStr) > 0) continue;
            if (hd.compareTo(startStr) >= 0) continue; // already written in main loop
            JSONObject hv = e.getValue();
            if (hv == null || (!hv.has("hrv") && !hv.has("hrvStatus"))) continue;
            JSONObject rec = new JSONObject();
            rec.put("date", hd);
            if (hv.has("hrv")) rec.put("hrv", hv.opt("hrv"));
            if (hv.has("hrvStatus")) rec.put("hrvStatus", hv.optString("hrvStatus"));
            if (hv.has("hrvLow")) rec.put("hrvLow", hv.opt("hrvLow"));
            if (hv.has("hrvHigh")) rec.put("hrvHigh", hv.opt("hrvHigh"));
            health.put(rec);
        }
        out.put("health", health);
        checkSession(session);
        if (includeThreshold) {
            // This optional measurement must not prevent health/activity updates on unsupported watches.
            try {
                int threshold = runningThreshold(apiGet("/biometric-service/biometric/latestLactateThreshold"));
                if (threshold > 0) details.put("runningLthr", threshold);
            } catch (ApiException e) {
                if (e.code == 401 || e.code == 429) throw e;
            } catch (java.io.IOException unavailable) {
                // The profile screen will keep the manually entered value.
            }
            checkSession(session);
        }
        String display = profile == null ? "" : field(profile, "displayName");
        if (!display.isEmpty()) {
            try {
                readRacePredictions(out, display, session, syncedAt);
            } catch (ApiException e) {
                if (e.code == 401 || e.code == 429) throw e;
            } catch (java.io.IOException | org.json.JSONException unavailable) {
                // This optional metric must not discard the activity and health sync.
            }
            checkSession(session);
        }
        // PaceStore commits this cursor together with the merged activities and health data.
        out.put("ok", requests.failures == 0);
        if (requests.failures > 0) {
            out.put("warning", "佳明部分数据未同步，已保留上次同步时间，请稍后重试");
            out.put("syncedAt", lastSync == null ? "" : lastSync);
        } else {
            out.put("syncedAt", syncedAt);
        }
        // A pending history backfill is progress information, not an error.
        if (!history.notice.isEmpty()) out.put("historyNotice", history.notice);
        return out;
    }

    private static void copyMetric(JSONObject target, String key, JSONObject source, String... aliases)
            throws org.json.JSONException {
        for (String alias : aliases) {
            double value = source.optDouble(alias, Double.NaN);
            if (Double.isFinite(value) && value >= 0) {
                target.put(key, value);
                if (value > 0) return;
            }
        }
    }

    static String activityStart(JSONObject source, ZoneId zone) {
        String local = field(source, "startTimeLocal");
        if (!local.isEmpty()) return local;
        String utc = field(source, "startTimeGMT").replace(' ', 'T');
        if (utc.isEmpty()) return "";
        try {
            OffsetDateTime timestamp;
            try {
                timestamp = OffsetDateTime.parse(utc);
            } catch (DateTimeParseException noOffset) {
                timestamp = LocalDateTime.parse(utc).atOffset(java.time.ZoneOffset.UTC);
            }
            return timestamp.atZoneSameInstant(zone).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT));
        } catch (DateTimeParseException malformed) {
            return "";
        }
    }

    // Missing summary fields must not overwrite earlier values during an incremental merge.
    private JSONObject normalizeActivity(JSONObject raw) throws org.json.JSONException {
        JSONObject src = raw;
        JSONObject summary = raw.optJSONObject("summaryDTO");
        if (summary != null) {
            src = new JSONObject();
            for (JSONObject part : new JSONObject[]{raw, summary}) {
                for (Iterator<String> it = part.keys(); it.hasNext(); ) {
                    String key = it.next();
                    if (!part.isNull(key)) src.put(key, part.opt(key));
                }
            }
        }
        JSONObject a = new JSONObject();
        if (!src.isNull("activityId")) a.put("id", src.optString("activityId"));
        String name = field(src, "activityName");
        if (!name.isEmpty()) a.put("name", name);
        JSONObject type = src.optJSONObject("activityType");
        if (type == null) type = src.optJSONObject("activityTypeDTO");
        String typeKey = type == null ? field(src, "activityType") : field(type, "typeKey");
        if (!typeKey.isEmpty() && !"unknown".equalsIgnoreCase(typeKey)) {
            a.put("typeKey", typeKey);
            a.put("type", typeKey);
        }
        String start = activityStart(src, ZoneId.systemDefault());
        if (start.length() >= 10) {
            a.put("start", start);
            a.put("date", start.substring(0, 10));
        }
        copyMetric(a, "durationSec", src, "duration");
        copyMetric(a, "distanceM", src, "distance");
        copyMetric(a, "calories", src, "calories");
        copyMetric(a, "avgHR", src, "averageHR", "avgHR");
        copyMetric(a, "maxHR", src, "maxHR", "maxHeartRate");
        copyMetric(a, "avgSpeed", src, "averageSpeed", "avgSpeed");
        if (isRun(a)) copyStepAverage(a, src);
        else copyMetric(a, "cadence", src, "averageBikingCadenceInRevPerMinute", "averageBikeCadence",
                "averageCadenceInRevPerMinute", "averageRunningCadenceInStepsPerMinute",
                "avgDoubleCadence", "averageCadence", "averageRunCadence", "avgCadence");
        copyMetric(a, "load", src, "trainingLoad", "activityTrainingLoad");
        copyMetric(a, "activityTrainingLoad", src, "activityTrainingLoad");
        for (String key : new String[]{"trainingEffectLabel", "aerobicTrainingEffectMessage",
                "anaerobicTrainingEffectMessage", "activityTrainingLoadFocus", "trainingLoadFocus",
                "trainingLoadType", "trainingEffectLabelKey", "primaryBenefit", "workoutId"}) {
            if (!src.isNull(key) && !src.optString(key).isEmpty()) a.put(key, src.opt(key));
        }
        copyMetric(a, "teAerobic", src, "aerobicTrainingEffect", "trainingEffect");
        copyMetric(a, "teAnaerobic", src, "anaerobicTrainingEffect");
        copyMetric(a, "vo2", src, "vO2MaxValue", "vo2MaxValue");
        return a;
    }

    private void collectHrv(JSONObject out, JSONObject root) {
        try {
            JSONObject summary = root.optJSONObject("hrvSummary");
            if (summary == null) summary = root.optJSONObject("hrvSummaryDTO");
            if (summary == null) summary = root.optJSONObject("data");
            if (summary == null) summary = root;
            double hrv = summary.optDouble("lastNightAvg", Double.NaN);
            if (Double.isNaN(hrv)) hrv = summary.optDouble("lastNightAvgHRV", Double.NaN);
            if (Double.isNaN(hrv)) hrv = summary.optDouble("hrv", Double.NaN);
            if (Double.isFinite(hrv) && hrv > 0) out.put("hrv", round2(hrv));
            String status = field(summary, "status");
            if (status.isEmpty()) status = field(summary, "feedbackPhrase");
            if (!status.isEmpty() && !status.startsWith("FEEDBACK")) out.put("hrvStatus", status);
            JSONObject baseline = summary.optJSONObject("baseline");
            if (baseline == null) baseline = root.optJSONObject("baseline");
            if (baseline != null) {
                double lo = baseline.optDouble("balancedLow", baseline.optDouble("balancedLowValue", Double.NaN));
                double hi = baseline.optDouble("balancedUpper", baseline.optDouble("balancedUpperValue", Double.NaN));
                if (Double.isFinite(lo) && lo > 0) out.put("hrvLow", round2(lo));
                if (Double.isFinite(hi) && hi > 0) out.put("hrvHigh", round2(hi));
            }
        } catch (Exception ignored) {
        }
    }

    private static String hrvDate(JSONObject row) {
        for (String key : new String[]{"calendarDate", "date", "summaryDate"}) {
            String date = field(row, key);
            if (!date.isEmpty()) return normalizeDate(date);
        }
        for (String key : new String[]{"hrvSummary", "hrvSummaryDTO", "data"}) {
            JSONObject summary = row.optJSONObject(key);
            if (summary != null) return normalizeDate(field(summary, "calendarDate"));
        }
        return "";
    }

    private void parseHrvRange(String body, Map<String, JSONObject> map) {
        try {
            Object parsed = new JSONTokener(body).nextValue();
            JSONArray arr = null;
            JSONObject root = null;
            if (parsed instanceof JSONArray) {
                arr = (JSONArray) parsed;
            } else if (parsed instanceof JSONObject) {
                root = (JSONObject) parsed;
                for (String key : new String[]{"hrvSummaries", "hrvSummaryList", "hrvDataList", "summaries", "data"}) {
                    JSONArray candidate = root.optJSONArray(key);
                    if (candidate != null) {
                        arr = candidate;
                        break;
                    }
                }
            }
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject item = arr.optJSONObject(i);
                    if (item == null) continue;
                    String d = hrvDate(item);
                    JSONObject rec = new JSONObject();
                    collectHrv(rec, item);
                    if (!d.isEmpty() && (rec.has("hrv") || rec.has("hrvStatus"))) map.put(d, rec);
                }
            } else if (root != null) {
                String d = hrvDate(root);
                JSONObject rec = new JSONObject();
                collectHrv(rec, root);
                if (!d.isEmpty() && (rec.has("hrv") || rec.has("hrvStatus"))) map.put(d, rec);
            }
        } catch (Exception ignored) {
        }
    }

    private double extractVo2(JSONObject r) {
        try {
            JSONObject generic = r.optJSONObject("generic");
            if (generic != null) {
                double v = generic.optDouble("vo2MaxPreciseValue", Double.NaN);
                if (Double.isNaN(v)) v = generic.optDouble("vo2MaxValue", Double.NaN);
                if (!Double.isNaN(v)) return round2(v);
            }
            double v = r.optDouble("vo2MaxValue", Double.NaN);
            if (Double.isNaN(v)) v = r.optDouble("vo2MaxPreciseValue", Double.NaN);
            return Double.isNaN(v) ? Double.NaN : round2(v);
        } catch (Exception e) {
            return Double.NaN;
        }
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static String normalizeDate(String s) {
        if (s == null || s.length() < 10) return "";
        try {
            return LocalDate.parse(s.substring(0, 10)).toString();
        } catch (DateTimeParseException invalid) {
            return "";
        }
    }

    private static String queryUrl(String base, List<String[]> params) {
        StringBuilder sb = new StringBuilder(base);
        if (!params.isEmpty()) {
            sb.append('?');
            for (int i = 0; i < params.size(); i++) {
                if (i > 0) sb.append('&');
                sb.append(percentEncode(params.get(i)[0])).append('=').append(percentEncode(params.get(i)[1]));
            }
        }
        return sb.toString();
    }

    private static String[] parseForm(String body) {
        String token = "", secret = "";
        if (body == null) return new String[]{"", ""};
        for (String part : body.split("&")) {
            String[] kv = part.split("=", 2);
            if (kv.length != 2) continue;
            try {
                String k = URLDecoder.decode(kv[0], "UTF-8");
                String v = URLDecoder.decode(kv[1], "UTF-8");
                if ("oauth_token".equals(k)) token = v;
                if ("oauth_token_secret".equals(k)) secret = v;
            } catch (Exception ignored) {
            }
        }
        return new String[]{token, secret};
    }

    private static String percentEncode(String s) {
        if (s == null) return "";
        try {
            return URLEncoder.encode(s, "UTF-8").replace("+", "%20").replace("*", "%2A").replace("%7E", "~");
        } catch (Exception e) {
            return s;
        }
    }

    private static String oauth1Authorization(String method, String baseUrl, List<String[]> extraParams,
                                               String consumerKey, String consumerSecret,
                                               String token, String tokenSecret) throws Exception {
        Map<String, String> oauth = new HashMap<>();
        oauth.put("oauth_consumer_key", consumerKey);
        oauth.put("oauth_nonce", nonce());
        oauth.put("oauth_signature_method", "HMAC-SHA1");
        oauth.put("oauth_timestamp", String.valueOf(System.currentTimeMillis() / 1000L));
        oauth.put("oauth_version", "1.0");
        if (token != null && !token.isEmpty()) oauth.put("oauth_token", token);
        oauth.put("oauth_signature", oauthSignature(method, baseUrl, extraParams, oauth, consumerSecret, tokenSecret));
        StringBuilder sb = new StringBuilder("OAuth ");
        boolean first = true;
        for (Map.Entry<String, String> e : oauth.entrySet()) {
            if (!first) sb.append(", ");
            first = false;
            sb.append(percentEncode(e.getKey())).append("=\"").append(percentEncode(e.getValue())).append('"');
        }
        return sb.toString();
    }

    private static String oauth1Query(String method, String baseUrl, List<String[]> extraParams,
                                       String consumerKey, String consumerSecret,
                                       String token, String tokenSecret) throws Exception {
        Map<String, String> oauth = new HashMap<>();
        oauth.put("oauth_consumer_key", consumerKey);
        oauth.put("oauth_nonce", nonce());
        oauth.put("oauth_signature_method", "HMAC-SHA1");
        oauth.put("oauth_timestamp", String.valueOf(System.currentTimeMillis() / 1000L));
        oauth.put("oauth_version", "1.0");
        if (token != null && !token.isEmpty()) oauth.put("oauth_token", token);
        oauth.put("oauth_signature", oauthSignature(method, baseUrl, extraParams, oauth, consumerSecret, tokenSecret));
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (Map.Entry<String, String> e : oauth.entrySet()) {
            if (!first) sb.append('&');
            first = false;
            sb.append(percentEncode(e.getKey())).append('=').append(percentEncode(e.getValue()));
        }
        return sb.toString();
    }

    private static String oauthSignature(String method, String baseUrl, List<String[]> extraParams,
                                         Map<String, String> oauth, String consumerSecret,
                                         String tokenSecret) throws Exception {
        List<String[]> all = new ArrayList<>();
        if (extraParams != null) all.addAll(extraParams);
        for (Map.Entry<String, String> e : oauth.entrySet()) {
            if ("oauth_signature".equals(e.getKey())) continue;
            all.add(new String[]{e.getKey(), e.getValue()});
        }
        List<String[]> encoded = new ArrayList<>();
        for (String[] p : all) {
            encoded.add(new String[]{percentEncode(p[0]), percentEncode(p[1])});
        }
        Collections.sort(encoded, new Comparator<String[]>() {
            @Override
            public int compare(String[] a, String[] b) {
                int c = a[0].compareTo(b[0]);
                return c != 0 ? c : a[1].compareTo(b[1]);
            }
        });
        StringBuilder paramString = new StringBuilder();
        for (int i = 0; i < encoded.size(); i++) {
            if (i > 0) paramString.append('&');
            paramString.append(encoded.get(i)[0]).append('=').append(encoded.get(i)[1]);
        }
        String baseString = method.toUpperCase(Locale.US) + "&" + percentEncode(baseUrl) + "&"
                + percentEncode(paramString.toString());
        String key = percentEncode(consumerSecret) + "&" + percentEncode(tokenSecret == null ? "" : tokenSecret);
        Mac mac = Mac.getInstance("HmacSHA1");
        mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA1"));
        return Base64.getEncoder().encodeToString(mac.doFinal(baseString.getBytes(StandardCharsets.UTF_8)));
    }

    private static String nonce() {
        byte[] b = new byte[16];
        new SecureRandom().nextBytes(b);
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    static class HttpResult {
        int code;
        String body;
    }

    private static class BytesResult {
        int code;
        byte[] bytes;
        String body;
    }

    private String httpGetString(String url, String bearer, Map<String, String> headers) throws Exception {
        HttpResult r = authRequest("GET", url, null, bearer, headers);
        if (r.code < 200 || r.code >= 300) throw new ApiException(r.code);
        return r.body;
    }

    private String httpPostString(String url, String body, Map<String, String> headers) throws Exception {
        HttpResult r = authRequest("POST", url, body, null, headers);
        if (r.code < 200 || r.code >= 300) throw new ApiException(r.code);
        return r.body;
    }

    private HttpResult authRequest(String method, String url, String body, String bearer,
                                   Map<String, String> headers) throws Exception {
        try {
            return transport.request(method, url, body, bearer, headers);
        } catch (java.io.IOException failure) {
            // Network exceptions can include the original URL, which carries an SSO ticket or signature.
            throw new java.io.IOException("佳明授权网络连接失败，请稍后重试");
        }
    }

    private static HttpResult httpRequest(String method, String urlStr, String body,
                                          String bearer, Map<String, String> headers) throws Exception {
        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        try {
            return executeRequest(conn, method, body, bearer, headers);
        } finally {
            conn.disconnect();
        }
    }

    private static HttpResult executeRequest(HttpURLConnection conn, String method, String body,
                                             String bearer, Map<String, String> headers) throws Exception {
        conn.setRequestMethod(method);
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(30000);
        conn.setInstanceFollowRedirects(false);
        if (bearer != null && !bearer.isEmpty()) conn.setRequestProperty("Authorization", bearer);
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                conn.setRequestProperty(e.getKey(), e.getValue());
            }
        }
        conn.setRequestProperty("Accept", "application/json, text/plain, */*");
        if ("POST".equals(method)) {
            conn.setDoOutput(true);
            byte[] out = (body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8));
            conn.setFixedLengthStreamingMode(out.length);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(out);
            }
        }
        int code = conn.getResponseCode();
        InputStream is = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
        StringBuilder sb = new StringBuilder();
        if (is != null) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            }
        }
        HttpResult result = new HttpResult();
        result.code = code;
        result.body = sb.toString();
        return result;
    }

    private static BytesResult httpRequestBytes(String urlStr, String bearer, Map<String, String> headers) throws Exception {
        String current = urlStr;
        String auth = bearer;
        for (int hop = 0; hop < 6; hop++) {
            URL url = new URL(current);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(60000);
            conn.setInstanceFollowRedirects(false);
            if (auth != null && !auth.isEmpty()) conn.setRequestProperty("Authorization", auth);
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) conn.setRequestProperty(e.getKey(), e.getValue());
            }
            conn.setRequestProperty("Accept", "application/zip, application/octet-stream, */*");
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.isEmpty()) throw new RuntimeException("HTTP 重定向地址缺失");
                URL next = new URL(url, loc);
                if (!next.getHost().equalsIgnoreCase(url.getHost())) auth = null;
                current = next.toString();
                continue;
            }
            BytesResult result = new BytesResult();
            result.code = code;
            InputStream is = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
            if (is != null) {
                if (code >= 200 && code < 300) result.bytes = readAllBytes(is, 60L * 1024 * 1024);
                else result.body = new String(readAllBytes(is, 65536), StandardCharsets.UTF_8);
                is.close();
            }
            conn.disconnect();
            return result;
        }
        throw new RuntimeException("HTTP 重定向次数过多");
    }

    private static byte[] readAllBytes(InputStream is, long maxBytes) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        long total = 0;
        while ((n = is.read(buf)) != -1) {
            total += n;
            if (total > maxBytes) throw new RuntimeException("下载数据过大");
            bos.write(buf, 0, n);
        }
        return bos.toByteArray();
    }

    public static String postChatPublic(String urlStr, String apiKey, String model,
                                   String systemPrompt, String userPrompt) throws Exception {
        return postChat(urlStr, apiKey, model, systemPrompt, new JSONArray(), userPrompt);
    }

    /** Multi-turn variant: history is a JSONArray of {role, content} turns placed between system and user. */
    public static String postChatWithHistory(String urlStr, String apiKey, String model,
                                   String systemPrompt, JSONArray history, String userPrompt) throws Exception {
        return postChat(urlStr, apiKey, model, systemPrompt, history, userPrompt);
    }

    private static volatile HttpURLConnection activeChat;

    /** 停止正在进行的对话请求：断开连接，让阻塞中的读取立刻返回。 */
    public static void cancelActiveChat() {
        HttpURLConnection c = activeChat;
        activeChat = null;
        if (c != null) {
            try { c.disconnect(); } catch (Exception ignored) { }
        }
    }

    private static String postChat(String urlStr, String apiKey, String model,
                                   String systemPrompt, JSONArray history, String userPrompt) throws Exception {
        URL url = new URL(urlStr);
        if (!"https".equalsIgnoreCase(url.getProtocol()) || url.getHost().isEmpty() || url.getUserInfo() != null) {
            throw new IllegalArgumentException("HTTPS required");
        }
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        activeChat = conn;
        try {
            conn.setInstanceFollowRedirects(false);
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(90000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Authorization", "Bearer " + apiKey);
            JSONArray messages = new JSONArray()
                    .put(new JSONObject().put("role", "system").put("content", systemPrompt));
            if (history != null) {
                for (int i = 0; i < history.length(); i++) {
                    JSONObject turn = history.optJSONObject(i);
                    if (turn == null) continue;
                    String role = turn.optString("role", "");
                    String content = turn.optString("content", "");
                    if (!("user".equals(role) || "assistant".equals(role)) || content.trim().isEmpty()) continue;
                    messages.put(new JSONObject().put("role", role).put("content", content));
                }
            }
            messages.put(new JSONObject().put("role", "user").put("content", userPrompt));
            JSONObject body = new JSONObject().put("model", model).put("temperature", 0.2)
                    .put("max_tokens", 4096).put("messages", messages);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            int code = conn.getResponseCode();
            // Never display or log provider error bodies. Some services echo submitted credentials.
            if (code < 200 || code >= 300) throw new java.io.IOException("HTTP " + code);
            try (InputStream input = conn.getInputStream()) {
                return parseChatResponse(new String(readAllBytes(input, 1024 * 1024), StandardCharsets.UTF_8));
            }
        } finally {
            if (activeChat == conn) activeChat = null;
            conn.disconnect();
        }
    }

    static String parseChatResponse(String response) throws Exception {
        JSONArray choices = new JSONObject(response).optJSONArray("choices");
        JSONObject choice = choices == null ? null : choices.optJSONObject(0);
        JSONObject message = choice == null ? null : choice.optJSONObject("message");
        Object content = message == null ? null : message.opt("content");
        if (!(content instanceof String) || ((String) content).trim().isEmpty()
                || "length".equals(choice.optString("finish_reason"))) {
            throw new java.io.IOException("Missing or incomplete chat response");
        }
        return ((String) content).trim();
    }
}
