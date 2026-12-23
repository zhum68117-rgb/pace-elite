package com.pace.elite;

import android.content.SharedPreferences;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.*;

/** Exercises the production OAuth, sync and workout code without a WebView, device or external writes. */
public class GarminServiceTest {
    @Test public void runningDetailPrefersTotalStepsAndRetainsWorkoutAndFocus() throws Exception {
        GarminService service = signedIn((method, path, body) -> {
            if (path.endsWith("/activity/42")) return response(200, """
                {"activityId":42,"activityTypeDTO":{"typeKey":"running"},"summaryDTO":{
                "averageRunCadence":85,"avgDoubleCadence":170,"trainingEffectLabel":"TEMPO","activityTrainingLoad":88}}
                """);
            if (path.contains("/details?")) return response(200, """
                {"metricDescriptors":[{"key":"directRunCadence"},{"key":"directDoubleCadence"}],
                "activityDetailMetrics":[{"metrics":[81,166]},{"metrics":[85,null]},{"metrics":[91,180]}]}
                """);
            if (path.endsWith("/splits")) return response(200, """
                {"lapDTOs":[{"averageRunCadence":82,"avgDoubleCadence":168,"intensityType":"ACTIVE",
                "distanceM":1600,"durationSec":360,"wktStepIndex":2},{"averageRunCadence":87}]}
                """);
            return response(204, "");
        });
        JSONObject detail = service.performActivityDetail("42");
        JSONObject activity = detail.getJSONObject("activity");
        assertEquals("TEMPO", activity.getString("trainingEffectLabel"));
        assertEquals(88, activity.getInt("load"));
        assertEquals(170, activity.getInt("cadence"));
        assertEquals(166, detail.getJSONArray("samples").getJSONObject(0).getInt("cad"));
        assertEquals(170, detail.getJSONArray("samples").getJSONObject(1).getInt("cad"));
        JSONObject lap = detail.getJSONArray("splits").getJSONObject(0);
        assertEquals("ACTIVE", lap.getString("intensityType"));
        assertEquals(1600, lap.getInt("distanceM"));
        assertEquals(360, lap.getInt("durationSec"));
        assertEquals(2, lap.getInt("wktStepIndex"));
        assertEquals(168, lap.getInt("cadence"));
        assertEquals(174, detail.getJSONArray("splits").getJSONObject(1).getInt("cadence"));
    }

    private static final String WORKOUT = """
        [{"workoutName":"Easy","workoutSegments":[{"workoutSteps":[{"stepOrder":1}]}]}]
        """;
    private static final String DAY = "2026-12-15";
    private final Map<String, Object> values = new HashMap<>();
    private final List<String> calls = new ArrayList<>();
    private final String today = LocalDate.now().toString();

    // A transaction is visible only after apply(), like the Android SharedPreferences editor.
    private SharedPreferences preferences() {
        ClassLoader loader = getClass().getClassLoader();
        return (SharedPreferences) Proxy.newProxyInstance(loader, new Class[]{SharedPreferences.class},
                (proxy, method, args) -> {
                    if (method.getName().startsWith("get")) return values.getOrDefault(args[0], args[1]);
                    if (!method.getName().equals("edit")) throw new AssertionError(method);
                    Map<String, Object> pending = new HashMap<>();
                    return Proxy.newProxyInstance(loader, new Class[]{SharedPreferences.Editor.class},
                            (editor, operation, fields) -> {
                                String name = operation.getName();
                                if (name.startsWith("put")) pending.put((String) fields[0], fields[1]);
                                else if (name.equals("remove")) pending.put((String) fields[0], null);
                                else if (name.equals("apply")) {
                                    pending.forEach((key, value) -> {
                                        if (value == null) values.remove(key);
                                        else values.put(key, value);
                                    });
                                    return null;
                                } else throw new AssertionError(operation);
                                return editor;
                            });
                });
    }

    private static GarminService.HttpResult response(int code, String body) {
        GarminService.HttpResult response = new GarminService.HttpResult();
        response.code = code;
        response.body = body;
        return response;
    }

    interface Endpoint {
        GarminService.HttpResult respond(String method, String path, String body) throws Exception;
    }

    private GarminService signedIn(Endpoint endpoint) {
        values.put("oauth1Token", "fixture");
        values.put("oauth1Secret", "fixture-secret");
        values.put("accessToken", "access");
        values.put("expiresAt", Long.MAX_VALUE);
        values.put("account", "runner");
        return new GarminService(preferences(), (method, url, body, bearer, headers) -> {
            URI uri = URI.create(url);
            assertEquals("https", uri.getScheme());
            assertEquals("connectapi.garmin.cn", uri.getHost());
            String path = uri.getPath() + (uri.getQuery() == null ? "" : "?" + uri.getQuery());
            calls.add(method + " " + path);
            if (path.contains("/oauth/exchange/")) {
                assertNull(bearer);
                return response(200, "{\"access_token\":\"refreshed\"}");
            }
            assertEquals("Bearer " + values.get("accessToken"), bearer);
            if (path.startsWith("/workout-service/")) assertEquals("NT", headers.get("NK"));
            if (path.endsWith("/socialProfile")) return response(200, "{\"displayName\":\"runner\",\"profileId\":42}");
            return endpoint.respond(method, path, body);
        });
    }

    private GarminService login(String profile, String oauth) {
        return new GarminService(preferences(), (method, url, body, bearer, headers) -> {
            calls.add(method);
            if (url.endsWith("oauth_consumer.json")) return response(503, "");
            assertEquals("connectapi.garmin.cn", URI.create(url).getHost());
            if (url.contains("/preauthorized?")) {
                assertTrue(url.contains("ticket=test%2Bticket"));
                assertTrue(headers.get("Authorization").startsWith("OAuth "));
                return response(200, "oauth_token=fixture&oauth_token_secret=first%2Bsecret");
            }
            if (url.contains("/exchange/")) {
                assertEquals("POST", method);
                return response(200, oauth);
            }
            assertTrue(url.endsWith("/socialProfile"));
            assertEquals("Bearer verified", bearer);
            return response(200, profile);
        });
    }

    @Test public void onlyOfficialHttpsOriginsCanCompleteLogin() {
        assertTrue(GarminService.isTrustedLoginUrl("https://sso.garmin.cn/sso/embed"));
        assertTrue(GarminService.isTrustedLoginUrl("https://connect.garmin.cn/modern?ticket=example"));
        assertFalse(GarminService.isTrustedLoginUrl("http://sso.garmin.cn/"));
        assertFalse(GarminService.isTrustedLoginUrl("https://sso.garmin.cn.example.org/"));
        assertFalse(GarminService.isTrustedLoginUrl("https://bad.example@connect.garmin.cn/"));
        assertFalse(GarminService.isTrustedLoginUrl("https://connect.garmin.cn:444/"));
        assertFalse(GarminService.isTrustedLoginUrl(null));
    }

    @Test public void loginUpgradesLegacyDisplayNameAndAllowsRenameForSameProfile() throws Exception {
        GarminService service = login("{\"displayName\":\"runner\",\"profileId\":42}", "{\"access_token\":\"verified\"}");
        service.connectWithTicket("test+ticket", "runner");
        assertTrue(service.hasGarminSession());
        assertEquals("id:42", service.status().getString("cacheAccount"));
        assertEquals("first+secret", values.get("oauth1Secret"));
        assertEquals(List.of("GET", "GET", "POST", "GET"), calls);
        login("{\"displayName\":\"renamed\",\"profileId\":42}", "{\"access_token\":\"verified\"}")
                .connectWithTicket("test+ticket", "id:42");
        assertEquals("renamed", values.get("account"));
        service.logout();
        assertFalse(service.hasGarminSession());
        assertFalse(values.containsKey("accessToken"));
        assertFalse(values.containsKey("oauth1Secret"));
    }

    @Test public void failedLoginNeverCommitsPartialCredentials() {
        values.put("accessToken", "previous");
        Map<String, Object> before = new HashMap<>(values);
        GarminService wrong = login("{\"displayName\":\"runner\",\"profileId\":99}", "{\"access_token\":\"verified\"}");
        assertThrows(IllegalStateException.class, () -> wrong.connectWithTicket("test+ticket", "id:42"));
        assertEquals(before, values);
        GarminService invalid = login("{}", "{\"access_token\":null}");
        assertThrows(IllegalStateException.class, () -> invalid.connectWithTicket("test+ticket"));
        assertEquals(before, values);
        GarminService noProfile = login("{}", "{\"access_token\":\"verified\"}");
        assertThrows(IllegalStateException.class, () -> noProfile.connectWithTicket("test+ticket"));
        assertEquals(before, values);
    }

    @Test public void syncCursorUnderstandsLocalDatesAndZoneOffsets() {
        ZoneId zone = ZoneId.of("Asia/Shanghai");
        LocalDate end = LocalDate.parse(DAY);
        assertEquals(end, GarminService.previousSyncDate(DAY, end, zone));
        assertEquals(end, GarminService.previousSyncDate(DAY + " 08:01", end, zone));
        assertEquals(end, GarminService.previousSyncDate("2026-12-14T20:00:00Z", end, zone));
        assertNull(GarminService.previousSyncDate("2026-12-16", end, zone));
        assertNull(GarminService.previousSyncDate("2026-12-15 invalid", end, zone));
        assertNull(GarminService.previousSyncDate("2026-02-29", end, zone));
    }

    private JSONObject activity(int id) throws Exception {
        return new JSONObject().put("activityId", id).put("startTimeLocal", today + " 07:00:00");
    }

    private JSONObject activity(int id, LocalDate date) throws Exception {
        return new JSONObject().put("activityId", id).put("startTimeLocal", date + " 07:00:00");
    }

    /** Newest-first dataset of `count` daily activities ending today. */
    private List<JSONObject> dailyHistory(int count) throws Exception {
        LocalDate end = LocalDate.now();
        List<JSONObject> rows = new ArrayList<>();
        for (int i = 0; i < count; i++) rows.add(activity(50_000 + i, end.minusDays(i)));
        return rows;
    }

    /**
     * Emulates the activity-list search endpoint over `dataset`: filters by the optional date window,
     * applies `start`/`limit`, and answers HTTP 204 (null) once an offset reaches `offsetCap`.
     */
    private static JSONArray searchDataset(List<JSONObject> dataset, String path, int offsetCap) throws Exception {
        int start = Integer.parseInt(path.replaceAll(".*[?&]start=(\\d+).*", "$1"));
        int limit = Integer.parseInt(path.replaceAll(".*[?&]limit=(\\d+).*", "$1"));
        boolean dated = path.contains("startDate=");
        String from = dated ? path.replaceAll(".*[?&]startDate=([0-9-]+).*", "$1") : "";
        String to = dated ? path.replaceAll(".*[?&]endDate=([0-9-]+).*", "$1") : "";
        if (start >= offsetCap) return null;
        JSONArray out = new JSONArray();
        int skipped = 0;
        for (JSONObject row : dataset) {
            String date = row.getString("startTimeLocal").substring(0, 10);
            if (dated && (date.compareTo(from) < 0 || date.compareTo(to) > 0)) continue;
            if (skipped < start) { skipped++; continue; }
            if (out.length() >= limit) break;
            out.put(row);
        }
        return out;
    }

    @Test public void moreThanOnePageAndDuplicateIdsAreMerged() throws Exception {
        GarminService service = signedIn((method, path, body) -> {
            if (!path.startsWith("/activitylist-")) return response(204, "");
            assertTrue(path.endsWith("startDate=" + today + "&endDate=" + today));
            JSONArray rows = new JSONArray();
            if (path.contains("start=0&limit=50")) {
                for (int i = 1; i <= 50; i++) rows.put(activity(i));
            } else {
                assertTrue(path.contains("start=50&limit=50"));
                rows.put(activity(50)).put(activity(51));
            }
            return response(200, rows.toString());
        });
        JSONObject result = service.performGarminSync(60, today + " 06:00");
        assertTrue(result.getBoolean("ok"));
        assertEquals(51, result.getJSONArray("activities").length());
        assertFalse(values.containsKey("syncedAt"));
        assertEquals(1, calls.stream().filter(call -> call.endsWith("/hrv-service/hrv/" + today)).count());
    }

    @Test public void initialSyncFetchesCompleteActivityHistoryBeyondTwoHundred() throws Exception {
        GarminService service = signedIn((method, path, body) -> {
            if (!path.startsWith("/activitylist-")) return response(204, "");
            if (path.contains("limit=1&")) return response(204, ""); // probe: nothing older exists
            assertFalse(path.contains("startDate="));
            int start = Integer.parseInt(path.replaceAll(".*[?&]start=(\\d+).*", "$1"));
            int limit = Integer.parseInt(path.replaceAll(".*[?&]limit=(\\d+).*", "$1"));
            JSONArray rows = new JSONArray();
            for (int i = start; i < Math.min(245, start + limit); i++) rows.put(activity(10_000 + i));
            return response(200, rows.toString());
        });
        JSONObject result = service.performGarminSync(60);
        assertEquals(245, result.getJSONArray("activities").length());
        assertFalse(result.getBoolean("incremental"));
        assertTrue(result.getBoolean("activityHistoryComplete"));
        assertTrue(calls.stream().anyMatch(call -> call.contains("limit=1&startDate=2007-01-01")));
    }

    @Test public void cappedOffsetServerStillBackfillsCompleteHistory() throws Exception {
        List<JSONObject> dataset = dailyHistory(320);
        GarminService service = signedIn((method, path, body) -> {
            if (!path.startsWith("/activitylist-")) return response(204, "");
            JSONArray rows = searchDataset(dataset, path, 200);
            return rows == null ? response(204, "") : response(200, rows.toString());
        });
        JSONObject result = service.performGarminSync(60);
        assertEquals(320, result.getJSONArray("activities").length());
        assertTrue(result.getBoolean("activityHistoryComplete"));
        assertFalse(result.has("historyNotice"));
        assertTrue(calls.stream().anyMatch(call -> call.contains("startDate=") && call.contains("limit=100")));
    }

    @Test public void repeatedOffsetPageFallsBackToDateWindowsBeyondTwoHundred() throws Exception {
        List<JSONObject> dataset = dailyHistory(320);
        GarminService service = signedIn((method, path, body) -> {
            if (!path.startsWith("/activitylist-")) return response(204, "");
            JSONArray rows = searchDataset(dataset, path.replaceAll("start=\\d+", "start=0"), 10_000);
            return rows == null ? response(204, "") : response(200, rows.toString());
        });
        JSONObject result = service.performGarminSync(60);
        assertEquals(320, result.getJSONArray("activities").length());
        assertTrue(result.getBoolean("activityHistoryComplete"));
    }

    @Test public void interruptedHistoryBackfillKeepsProgressAndResumesFromStoredOffset() throws Exception {
        List<JSONObject> dataset = dailyHistory(320);
        int[] failuresLeft = {1};
        GarminService service = signedIn((method, path, body) -> {
            if (!path.startsWith("/activitylist-")) return response(204, "");
            if (!path.contains("startDate=") && path.contains("start=200&") && failuresLeft[0]-- > 0) {
                return response(502, "");
            }
            JSONArray rows = searchDataset(dataset, path, 10_000);
            return rows == null ? response(204, "") : response(200, rows.toString());
        });
        JSONObject first = service.performGarminSync(60, "", false, true);
        assertEquals(200, first.getJSONArray("activities").length());
        assertFalse(first.getBoolean("activityHistoryComplete"));
        assertTrue(first.has("historyNotice"));
        assertEquals(200, ((Number) values.get("historyResumeOffset")).intValue());

        JSONObject second = service.performGarminSync(60, first.getString("syncedAt"), false, true);
        assertEquals(120, second.getJSONArray("activities").length());
        assertTrue(second.getBoolean("activityHistoryComplete"));
        assertFalse(values.containsKey("historyResumeOffset"));
        assertFalse(second.has("historyNotice"));
    }

    @Test public void historyBackfillWithRecentCursorOnlyFetchesRecentHealth() throws Exception {
        List<JSONObject> dataset = dailyHistory(230);
        GarminService service = signedIn((method, path, body) -> {
            if (!path.startsWith("/activitylist-")) return response(204, "");
            JSONArray rows = searchDataset(dataset, path, 10_000);
            return rows == null ? response(204, "") : response(200, rows.toString());
        });
        JSONObject result = service.performGarminSync(60, today + " 06:00", false, true);
        assertFalse(result.getBoolean("incremental"));
        assertTrue(result.getBoolean("activityHistoryComplete"));
        assertEquals(230, result.getJSONArray("activities").length());
        long sleepCalls = calls.stream().filter(call -> call.contains("dailySleepData")).count();
        assertTrue("backfill must keep health on the delta window, saw " + sleepCalls, sleepCalls <= 2);
    }

    @Test public void longHistoryBackfillResumesFromDateCursorAcrossSyncs() throws Exception {
        List<JSONObject> dataset = dailyHistory(1400);
        GarminService service = signedIn((method, path, body) -> {
            if (!path.startsWith("/activitylist-")) return response(204, "");
            JSONArray rows = searchDataset(dataset, path, 200);
            return rows == null ? response(204, "") : response(200, rows.toString());
        });
        JSONObject first = service.performGarminSync(60);
        assertFalse(first.getBoolean("activityHistoryComplete"));
        assertTrue(first.has("historyNotice"));
        assertEquals(200 + 36 * 30, first.getJSONArray("activities").length());
        String resumeBefore = String.valueOf(values.get("historyResumeBefore"));
        assertFalse(resumeBefore.isEmpty());

        JSONObject second = service.performGarminSync(60, first.getString("syncedAt"), false, true);
        assertTrue(second.getBoolean("activityHistoryComplete"));
        assertEquals(1400 - (200 + 36 * 30), second.getJSONArray("activities").length());
        assertFalse(values.containsKey("historyResumeBefore"));
        assertFalse(second.has("historyNotice"));
    }

    @Test public void repeatedActivityPageStopsWithoutAdvancingCursor() throws Exception {
        JSONArray rows = new JSONArray();
        for (int i = 1; i <= 50; i++) rows.put(activity(i));
        GarminService service = signedIn((method, path, body) -> response(200, rows.toString()));
        assertThrows(IllegalStateException.class, () -> service.performGarminSync(60, today));
        assertEquals(3, calls.size());
        assertFalse(values.containsKey("syncedAt"));
    }

    @Test public void activityApiFailureCannotLookLikeSuccessfulSync() {
        GarminService service = signedIn((method, path, body) -> response(503, "private response"));
        Exception failure = assertThrows(Exception.class, () -> service.performGarminSync(60, today));
        assertTrue(failure.getMessage().contains("503"));
        assertFalse(failure.getMessage().contains("private"));
        assertEquals(2, calls.size());
        assertFalse(values.containsKey("syncedAt"));
    }

    @Test public void partialHealthFailureRetainsCursorAndSuccessfulData() throws Exception {
        GarminService service = signedIn((method, path, body) -> {
            if (path.startsWith("/sleep-service/")) return response(500, "retry later");
            if (path.contains("dailyHeartRate")) return response(200, "{\"restingHeartRate\":48}");
            return response(204, "");
        });
        String previous = today + " 04:00";
        JSONObject result = service.performGarminSync(60, previous);
        assertFalse(result.getBoolean("ok"));
        assertFalse(result.getString("warning").isEmpty());
        assertEquals(previous, result.getString("syncedAt"));
        assertEquals(48, result.getJSONArray("health").getJSONObject(0).getInt("rhr"));
    }

    @Test public void hrvRangeAndVo2IgnoreMissingValuesInsteadOfDroppingLaterRows() throws Exception {
        GarminService service = signedIn((method, path, body) -> {
            if (path.startsWith("/hrv-service/")) {
                return response(200, "{\"hrvSummaries\":[{\"hrvSummary\":{\"calendarDate\":\"" + today +
                        "\",\"lastNightAvg\":71,\"baseline\":{\"balancedLow\":60}}}]}");
            }
            if (path.contains("maxmet")) return response(200,
                    "[{}, {\"calendarDate\":\"" + today + "\",\"generic\":{\"vo2MaxValue\":52.5}}]");
            if (path.contains("trainingstatus")) return response(200, "{\"trainingStatus\":2}");
            if (path.contains("trainingloadbalance")) return response(200, "[{\"anaerobic\":10}]");
            return response(204, "");
        });
        JSONObject result = service.performGarminSync(60, today);
        assertTrue(result.getBoolean("ok"));
        JSONObject health = result.getJSONArray("health").getJSONObject(0);
        assertEquals(71, health.getInt("hrv"));
        assertEquals(60, health.getInt("hrvLow"));
        assertEquals(52.5, health.getDouble("vo2"), 0.001);
        assertEquals(2, result.getJSONObject("trainingStatus").getInt("trainingStatus"));
        assertEquals(10, result.getJSONArray("loadBalance").getJSONObject(0).getInt("anaerobic"));
        assertEquals(1, calls.stream().filter(call -> call.contains("/hrv-service/")).count());
    }

    @Test public void incrementalSyncStillFetchesDeviceLoadBalanceWithoutNewActivities() throws Exception {
        String latest = "/metrics-service/metrics/trainingloadbalance/latest/" + today;
        GarminService service = signedIn((method, path, body) -> {
            if (path.startsWith("/activitylist-")) return response(200, "[]");
            if (path.equals(latest)) return response(200, """
                {"metricsTrainingLoadBalanceDTOMap":{
                    "101":{"primaryTrainingDevice":false,"monthlyLoadAerobicLow":321},
                    "202":{"primaryTrainingDevice":true,"calendarDate":"%s",
                           "trainingBalanceFeedbackPhrase":"AEROBIC_HIGH_SHORTAGE",
                           "monthlyLoadAerobicLow":620.5,"monthlyLoadAerobicHigh":125,
                           "monthlyLoadAerobicHighTargetMin":200,"monthlyLoadAerobicHighTargetMax":420,
                           "monthlyLoadAnaerobic":0}}}
                """.formatted(today));
            return response(204, "");
        });
        JSONObject result = service.performGarminSync(60, today + " 06:00");
        assertTrue(result.getBoolean("ok"));
        assertTrue(result.getBoolean("incremental"));
        assertEquals(0, result.getJSONArray("activities").length());
        assertEquals(1, calls.stream().filter(("GET " + latest)::equals).count());
        JSONObject devices = result.getJSONObject("loadBalance").getJSONObject("metricsTrainingLoadBalanceDTOMap");
        assertEquals(321, devices.getJSONObject("101").getInt("monthlyLoadAerobicLow"));
        JSONObject primary = devices.getJSONObject("202");
        assertTrue(primary.getBoolean("primaryTrainingDevice"));
        assertEquals(today, primary.getString("calendarDate"));
        assertEquals("AEROBIC_HIGH_SHORTAGE", primary.getString("trainingBalanceFeedbackPhrase"));
        assertEquals(620.5, primary.getDouble("monthlyLoadAerobicLow"), 0.001);
        assertEquals(125, primary.getInt("monthlyLoadAerobicHigh"));
        assertEquals(200, primary.getInt("monthlyLoadAerobicHighTargetMin"));
        assertEquals(420, primary.getInt("monthlyLoadAerobicHighTargetMax"));
        assertEquals(0, primary.getInt("monthlyLoadAnaerobic"));
    }

    @Test public void aggregatedLoadBalanceSurvivesUnsupportedStandaloneEndpoint() throws Exception {
        String aggregated = "/metrics-service/metrics/trainingstatus/aggregated/" + today;
        String latest = "/metrics-service/metrics/trainingloadbalance/latest/" + today;
        GarminService service = signedIn((method, path, body) -> {
            if (path.startsWith("/activitylist-")) return response(200, "[]");
            if (path.equals(latest)) return response(404, "");
            if (path.equals(aggregated)) return response(200, """
                {"mostRecentTrainingLoadBalance":{"metricsTrainingLoadBalanceDTOMap":{
                    "303":{"primaryTrainingDevice":true,"monthlyLoadAerobicLow":580,
                           "monthlyLoadAerobicHigh":240,"monthlyLoadAnaerobic":110,
                           "trainingBalanceFeedbackPhrase":"BALANCED"}}}}
                """);
            return response(204, "");
        });
        JSONObject result = service.performGarminSync(60, today);
        assertTrue(result.getBoolean("ok"));
        assertTrue(calls.contains("GET " + latest));
        assertTrue(calls.contains("GET " + aggregated));
        JSONObject focus = result.getJSONObject("trainingStatus").getJSONObject("mostRecentTrainingLoadBalance")
                .getJSONObject("metricsTrainingLoadBalanceDTOMap").getJSONObject("303");
        assertEquals("BALANCED", focus.getString("trainingBalanceFeedbackPhrase"));
        assertEquals(110, focus.getInt("monthlyLoadAnaerobic"));
    }

    @Test public void rateLimitAbortsFurtherRequests() {
        GarminService service = signedIn((method, path, body) -> {
            if (path.startsWith("/hrv-service/")) return response(429, "");
            return response(204, "");
        });
        assertThrows(Exception.class, () -> service.performGarminSync(60, today));
        assertEquals(3, calls.size());
    }

    @Test public void invalidDateOrMalformedBatchDoesNotCreateAnyWorkouts() {
        GarminService service = signedIn((method, path, body) -> { throw new AssertionError(path); });
        assertThrows(IllegalArgumentException.class, () -> service.pushWorkouts(WORKOUT, "2026-02-29"));
        String badBatch = WORKOUT.trim().substring(0, WORKOUT.trim().length() - 1) + ",{}]";
        assertThrows(IllegalArgumentException.class, () -> service.pushWorkouts(badBatch, DAY));
        assertTrue(calls.isEmpty());
    }

    @Test public void tokenRefreshAndScheduleUseCorrectDateAndId() throws Exception {
        GarminService service = signedIn((method, path, body) -> {
            if (path.endsWith("/workout")) {
                if (values.get("accessToken").equals("access")) return response(401, "");
                return response(201, "{\"workoutId\":123}");
            }
            assertEquals("/workout-service/schedule/123", path);
            assertEquals(DAY, new JSONObject(body).getString("date"));
            return response(204, "");
        });
        JSONObject result = service.pushWorkouts(WORKOUT, DAY);
        assertTrue(result.getBoolean("ok"));
        assertTrue(result.getJSONArray("results").getJSONObject(0).getBoolean("scheduled"));
        assertEquals(4, calls.size());
        assertEquals("refreshed", values.get("accessToken"));
    }

    @Test public void scheduleFailureCleansOnlyCreatedWorkoutAndReportsCleanupError() throws Exception {
        for (int cleanupCode : new int[]{204, 500}) {
            calls.clear();
            GarminService service = signedIn((method, path, body) -> {
                if (path.endsWith("/workout")) return response(200, "{\"workoutId\":123}");
                if (path.contains("/schedule/")) return response(400, "");
                assertEquals("DELETE", method);
                assertEquals("/workout-service/workout/123", path);
                return response(cleanupCode, "");
            });
            JSONObject result = service.pushWorkouts(WORKOUT, DAY);
            assertFalse(result.getBoolean("ok"));
            JSONObject row = result.getJSONArray("results").getJSONObject(0);
            assertEquals(cleanupCode == 204, row.getBoolean("cleanupOk"));
            if (cleanupCode == 500) assertTrue(row.getString("error").contains("123"));
            assertEquals(3, calls.size());
        }
    }

    @Test public void missingWorkoutIdCannotCauseScheduleOrDelete() throws Exception {
        GarminService service = signedIn((method, path, body) -> response(200, "{}"));
        assertFalse(service.pushWorkouts(WORKOUT, DAY).getBoolean("ok"));
        assertEquals(1, calls.size());
    }

    @Test public void oneSessionCanLoginSyncAndScheduleWithoutLeavingTheFixture() throws Exception {
        GarminService service = new GarminService(preferences(), (method, url, body, bearer, headers) -> {
            String path = URI.create(url).getPath();
            calls.add(method + " " + path);
            if (path.endsWith("oauth_consumer.json")) return response(200, "{}");
            assertEquals("connectapi.garmin.cn", URI.create(url).getHost());
            if (path.endsWith("preauthorized")) return response(200, "oauth_token=demo&oauth_token_secret=demo-secret");
            if (path.endsWith("/exchange/user/2.0")) return response(200, "{\"access_token\":\"demo-verified\"}");
            assertEquals("Bearer demo-verified", bearer);
            if (path.endsWith("/socialProfile")) return response(200, "{\"displayName\":\"runner\",\"profileId\":42}");
            if (path.endsWith("/activities")) return response(200, new JSONArray().put(activity(1)).toString());
            if (path.endsWith("/dailySleepData")) return response(200, "{\"dailySleepDTO\":{\"sleepTimeSeconds\":28800}}");
            if (path.endsWith("/workout")) return response(201, "{\"workoutId\":42}");
            if (path.endsWith("/schedule/42")) {
                assertEquals("POST", method);
                assertEquals(today, new JSONObject(body).getString("date"));
                return response(204, "");
            }
            assertEquals("GET", method);
            return response(204, "");
        });
        service.connectWithTicket("synthetic-ticket");
        JSONObject delta = service.performGarminSync(60, today + " 00:00");
        assertTrue(delta.getBoolean("incremental"));
        assertEquals("id:42", delta.getJSONObject("profile").getString("cacheAccount"));
        assertEquals(1, delta.getJSONArray("activities").length());
        assertEquals(8, delta.getJSONArray("health").getJSONObject(0).getInt("sleepH"));
        assertTrue(service.pushWorkouts(WORKOUT, today).getBoolean("ok"));
        assertEquals("POST /workout-service/schedule/42", calls.get(calls.size() - 1));
    }

    @Test public void sparseDeltaDoesNotInventZeroesAndPreservesExplicitZero() throws Exception {
        GarminService service = signedIn((method, path, body) -> {
            if (!path.startsWith("/activitylist-")) return response(204, "");
            JSONObject row = activity(1).put("distance", 0).put("activityName", JSONObject.NULL)
                    .put("summaryDTO", new JSONObject().put("activityTrainingLoad", 72.0));
            return response(200, new JSONArray().put(row).toString());
        });
        JSONObject row = service.performGarminSync(60, today).getJSONArray("activities").getJSONObject(0);
        assertEquals(0, row.getInt("distanceM"));
        assertEquals(72, row.getInt("load"));
        assertFalse(row.has("avgHR"));
        assertFalse(row.has("name"));
        assertFalse(row.has("typeKey"));
        assertFalse(row.has("teAnaerobic"));
    }

    @Test public void activityUsesLocalStartOrConvertsGmtAcrossMidnight() throws Exception {
        ZoneId zone = ZoneId.of("Asia/Shanghai");
        JSONObject row = new JSONObject().put("startTimeGMT", "2026-12-14 19:01:20");
        assertEquals("2026-12-15 03:01:20", GarminService.activityStart(row, zone));
        row.put("startTimeLocal", "2026-12-14 21:01:20");
        assertEquals("2026-12-14 21:01:20", GarminService.activityStart(row, zone));
    }

    @Test public void sessionChangeDuringUnauthorizedWriteCannotReplayOnDifferentUser() throws Exception {
        GarminService service = signedIn((method, path, body) -> {
            values.put("oauth1Token", "different-session");
            return response(401, "");
        });
        assertFalse(service.pushWorkouts(WORKOUT, DAY).getBoolean("ok"));
        assertEquals(1, calls.size());
        assertEquals(Long.MAX_VALUE, values.get("expiresAt"));
    }

    @Test public void malformedCredentialsAreNeverIncludedInLoginErrors() {
        GarminService service = login("{}", "{\"access_token\":\"do-not-expose\"");
        Exception error = assertThrows(IllegalStateException.class, () -> service.connectWithTicket("test+ticket"));
        assertFalse(error.getMessage().contains("do-not-expose"));
        assertFalse(service.hasGarminSession());
    }

    @Test public void malformedCreatedIdCannotScheduleOrDeleteAnUnrelatedWorkout() throws Exception {
        GarminService service = signedIn((method, path, body) -> response(200, "{\"workoutId\":123.5}"));
        assertFalse(service.pushWorkouts(WORKOUT, DAY).getBoolean("ok"));
        assertEquals(1, calls.size());
    }

    @Test public void optionalMissingMetricsDoNotBreakInitialImportOrOverwriteOldStatus() throws Exception {
        GarminService service = signedIn((method, path, body) -> {
            if (path.startsWith("/activitylist-")) return response(200, "[]");
            if (path.contains("trainingstatus")) return response(200, "{}");
            if (path.contains("trainingloadbalance")) return response(200, "[]");
            if (path.contains("dailySleepData")) return response(200, "null");
            if (path.contains("dailyHeartRate")) return response(200, "");
            if (path.contains("dailyStress")) return response(200, "[]");
            if (path.contains("maxmet")) return response(403, "");
            return response(404, "");
        });
        JSONObject result = service.performGarminSync(2);
        assertFalse(result.getBoolean("incremental"));
        assertTrue(result.getBoolean("ok"));
        assertFalse(result.has("warning"));
        assertFalse(result.has("trainingStatus"));
        assertFalse(result.has("loadBalance"));
        assertTrue(result.getString("syncedAt").startsWith(today));
        assertEquals(0, result.getJSONArray("health").length());
        assertEquals(2, calls.stream().filter(call -> call.contains("dailySleepData")).count());
    }

    @Test public void malformedActivityResponseCannotLeakPayloadIntoPersistentError() {
        GarminService service = signedIn((method, path, body) -> response(200, "sensitive profile"));
        Exception error = assertThrows(IllegalStateException.class, () -> service.performGarminSync(60, today));
        assertFalse(error.getMessage().contains("sensitive"));
        assertFalse(values.containsKey("syncedAt"));
    }

    @Test public void networkExceptionDoesNotExposeTicketUrl() {
        GarminService service = new GarminService(preferences(), (method, url, body, bearer, headers) -> {
            if (url.endsWith("oauth_consumer.json")) return response(200, "{}");
            throw new java.io.IOException("connection failed: " + url);
        });
        Exception error = assertThrows(java.io.IOException.class, () -> service.connectWithTicket("sensitive-ticket"));
        assertFalse(error.getMessage().contains("sensitive-ticket"));
        assertFalse(service.hasGarminSession());
    }

    @Test public void profileSyncRequestsRunningThresholdOnlyWhenRequested() throws Exception {
        String endpoint = "/biometric-service/biometric/latestLactateThreshold";
        GarminService service = signedIn((method, path, body) -> {
            if (path.equals(endpoint)) return response(200,
                "[{\"heartRateCycling\":188},{\"hearRate\":171,\"calendarDate\":\"2026-12-01\"}," +
                "{\"heartRate\":176,\"calendarDate\":\"2026-11-30\"}]");
            return response(204, "");
        });
        JSONObject result = service.performGarminSync(60, today, true);
        assertEquals(171, result.getJSONObject("profile").getInt("runningLthr"));
        assertFalse(result.getJSONObject("profile").has("name"));
        assertFalse(service.performGarminSync(60, today).getJSONObject("profile").has("runningLthr"));
        assertEquals(1, calls.stream().filter(call -> call.endsWith(endpoint)).count());
    }

    @Test public void unsupportedThresholdDoesNotInvalidateHealthSync() throws Exception {
        GarminService service = signedIn((method, path, body) -> {
            if (path.endsWith("latestLactateThreshold")) return response(404, "");
            if (path.contains("dailyHeartRate")) return response(200,"{\"restingHeartRate\":48}");
            return response(204, "");
        });
        JSONObject result = service.performGarminSync(60, today, true);
        assertTrue(result.getBoolean("ok"));
        assertFalse(result.getJSONObject("profile").has("runningLthr"));
        assertEquals(48, result.getJSONArray("health").getJSONObject(0).getInt("rhr"));
        assertEquals(0, GarminService.runningThreshold("{\"maxHeartRate\":201}"));
        assertEquals(0, GarminService.runningThreshold("{\"sport\":\"CYCLING\",\"heartRate\":177}"));
        assertEquals(0, GarminService.runningThreshold("invalid"));
    }

    @Test public void fetchesCurrentGarminRaceTimesForDisplayName() throws Exception {
        String endpoint = "/metrics-service/metrics/racepredictions/latest/runner";
        GarminService service = signedIn((method,path,body) -> {
            if (path.equals(endpoint)) return response(200, """
                {"calendarDate":"2026-12-15","time5K":1180,"time10K":2481,
                "timeHalfMarathon":5530,"timeMarathon":11690,"userProfilePK":42}
                """);
            return response(204,"");
        });
        JSONObject data = service.performGarminSync(60,today).getJSONObject("racePredictions");
        assertEquals("2026-12-15",data.getString("calendarDate"));
        assertEquals(1180,data.getInt("time5K"));
        assertEquals(2481,data.getInt("time10K"));
        assertEquals(5530,data.getInt("timeHalfMarathon"));
        assertEquals(11690,data.getInt("timeMarathon"));
        assertFalse(data.has("userProfilePK"));
        assertEquals(1,calls.stream().filter(call -> call.equals("GET " + endpoint)).count());
    }

    @Test public void keepsOnlyValidRaceTimesFromLatestSnapshot() throws Exception {
        JSONObject data = GarminService.racePredictions("""
            [{"calendarDate":"2026-12-15","time5K":null,"time10K":"2440","timeMarathon":-1,"timeHalfMarathon":0},
             {"calendarDate":"2026-12-14","time5K":1240}]
            """);
        assertEquals(2440,data.getInt("time10K"));
        assertEquals(2,data.length());
        assertNull(GarminService.racePredictions("{}"));
        assertNull(GarminService.racePredictions(null));
    }

    @Test public void roundedPredictionMustStillFitTheClock() throws Exception {
        JSONObject snapshot = GarminService.racePredictions(
                "{\"time5K\":1180.9,\"time10K\":86399.95,\"timeMarathon\":0.9}");
        assertEquals(1, snapshot.length());
        assertEquals(1181, snapshot.getInt("time5K"));
    }

    @Test public void optionalPredictionCannotBlockHealthSync() throws Exception {
        for (int code : new int[]{200,204,403,404,500}) {
            GarminService service = signedIn((method,path,body) -> {
                if (path.contains("/racepredictions/")) return response(code,"{broken");
                if (path.contains("dailyHeartRate")) return response(200,"{\"restingHeartRate\":48}");
                return response(204,"");
            });
            JSONObject result = service.performGarminSync(60,today);
            assertTrue(result.getBoolean("ok"));
            assertFalse(result.has("racePredictions"));
            assertEquals(48,result.getJSONArray("health").getJSONObject(0).getInt("rhr"));
        }
    }

    @Test public void predictionRefreshOnlyReadsIdentityAndLatestTimes() throws Exception {
        values.put("cacheAccount","id:42");
        GarminService service = signedIn((method,path,body) -> {
            assertEquals("GET",method);
            assertEquals("/metrics-service/metrics/racepredictions/latest/runner",path);
            return response(200,"{\"time5K\":1175,\"time10K\":2500}");
        });
        JSONObject result = service.refreshPredictions();
        assertEquals(2,calls.size());
        assertEquals(1,result.length());
        assertEquals(1175,result.getJSONObject("racePredictions").getInt("time5K"));
        assertFalse(result.has("syncedAt"));
        assertFalse(result.has("activities"));
    }

    @Test public void predictionRefreshRejectsDifferentOwnerAndStaleSession() throws Exception {
        values.put("cacheAccount","id:99");
        GarminService service = signedIn((method,path,body) -> {
            values.remove("oauth1Token");
            return response(200,"{\"time10K\":2650}");
        });
        assertThrows(IllegalStateException.class,service::refreshPredictions);
        assertEquals(1,calls.size());
        values.put("cacheAccount","id:42");
        assertThrows(IllegalStateException.class,service::refreshPredictions);
        assertEquals(3,calls.size());
    }

    @Test public void unsupportedPredictionsHaveNoFakeTimes() throws Exception {
        for (int status : new int[]{204,403,404}) {
            GarminService service = signedIn((method,path,body) -> response(status,""));
            assertEquals(0,service.refreshPredictions().length());
        }
    }
}
