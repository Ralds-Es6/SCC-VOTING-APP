package com.scc.votes.data.remote;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.scc.votes.BuildConfig;
import com.scc.votes.model.Candidate;
import com.scc.votes.model.Election;
import com.scc.votes.model.PositionCategory;
import com.scc.votes.model.User;
import com.scc.votes.model.VoteRecord;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Lightweight HTTPS client for Supabase Auth & PostgREST endpoints.
 * Falls back cleanly to local SQLite offline mode when SUPABASE_URL is empty or
 * device is offline.
 */
public class SupabaseClient {
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private final OkHttpClient httpClient;
    private final Gson gson = new Gson();

    public static class AuthResult {
        public final boolean success;
        public final User user;
        public final String accessToken;
        public final String errorMessage;

        public AuthResult(boolean success, User user, String accessToken, String errorMessage) {
            this.success = success;
            this.user = user;
            this.accessToken = accessToken;
            this.errorMessage = errorMessage;
        }
    }

    public SupabaseClient() {
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .build();
    }

    public boolean isConfigured() {
        return BuildConfig.SUPABASE_URL != null && !BuildConfig.SUPABASE_URL.isEmpty()
                && BuildConfig.SUPABASE_ANON_KEY != null && !BuildConfig.SUPABASE_ANON_KEY.isEmpty();
    }

    private String baseUrl() {
        String url = BuildConfig.SUPABASE_URL;
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private Request.Builder baseRequest(String path, String bearerToken) {
        Request.Builder builder = new Request.Builder()
                .url(baseUrl() + path)
                .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                .addHeader("Content-Type", "application/json");
        if (bearerToken != null && !bearerToken.isEmpty()) {
            builder.addHeader("Authorization", "Bearer " + bearerToken);
        } else if (BuildConfig.SUPABASE_ANON_KEY.startsWith("eyJ")) {
            builder.addHeader("Authorization", "Bearer " + BuildConfig.SUPABASE_ANON_KEY);
        }
        return builder;
    }

    public AuthResult signInWithEmail(String email, String password) {
        if (!isConfigured())
            return new AuthResult(false, null, null, "Supabase not configured");
        try {
            JsonObject body = new JsonObject();
            body.addProperty("email", email);
            body.addProperty("password", password);

            Request req = baseRequest("/auth/v1/token?grant_type=password", null)
                    .post(RequestBody.create(gson.toJson(body), JSON))
                    .build();
            try (Response resp = httpClient.newCall(req).execute()) {
                String raw = resp.body() != null ? resp.body().string() : "";
                if (!resp.isSuccessful()) {
                    return new AuthResult(false, null, null, parseSupabaseError(raw, "Invalid credentials."));
                }
                AuthResult res = parseAuthResponse(raw, "email");
                if (res.success && res.user != null) ensureProfileRow(res.user, res.accessToken);
                return res;
            }
        } catch (Exception e) {
            return new AuthResult(false, null, null, e.getMessage());
        }
    }

    public AuthResult signUpWithEmail(String fullName, String email, String password) {
        if (!isConfigured())
            return new AuthResult(false, null, null, "Supabase not configured");
        try {
            JsonObject meta = new JsonObject();
            meta.addProperty("full_name", fullName);
            meta.addProperty("role", "voter");

            JsonObject body = new JsonObject();
            body.addProperty("email", email);
            body.addProperty("password", password);
            body.add("data", meta);

            Request req = baseRequest("/auth/v1/signup", null)
                    .post(RequestBody.create(gson.toJson(body), JSON))
                    .build();
            try (Response resp = httpClient.newCall(req).execute()) {
                String raw = resp.body() != null ? resp.body().string() : "";
                if (!resp.isSuccessful()) {
                    return new AuthResult(false, null, null, parseSupabaseError(raw, "Registration failed."));
                }
                AuthResult res = parseAuthResponse(raw, "email");
                if (res.success && res.user != null) ensureProfileRow(res.user, res.accessToken);
                return res;
            }
        } catch (Exception e) {
            return new AuthResult(false, null, null, e.getMessage());
        }
    }

    public AuthResult signInWithGoogleIdToken(String idToken) {
        if (!isConfigured())
            return new AuthResult(false, null, null, "Supabase not configured");
        try {
            JsonObject body = new JsonObject();
            body.addProperty("provider", "google");
            body.addProperty("id_token", idToken);

            Request req = baseRequest("/auth/v1/token?grant_type=id_token", null)
                    .post(RequestBody.create(gson.toJson(body), JSON))
                    .build();
            try (Response resp = httpClient.newCall(req).execute()) {
                String raw = resp.body() != null ? resp.body().string() : "";
                if (!resp.isSuccessful()) {
                    return new AuthResult(false, null, null, parseSupabaseError(raw, "Google sign-in failed."));
                }
                AuthResult res = parseAuthResponse(raw, "google");
                if (res.success && res.user != null) ensureProfileRow(res.user, res.accessToken);
                return res;
            }
        } catch (Exception e) {
            return new AuthResult(false, null, null, e.getMessage());
        }
    }

    public boolean pushVotes(List<VoteRecord> votes, String accessToken) {
        if (!isConfigured() || votes == null || votes.isEmpty())
            return false;
        try {
            JsonArray arr = new JsonArray();
            for (VoteRecord v : votes) {
                JsonObject obj = new JsonObject();
                obj.addProperty("id", v.id);
                obj.addProperty("election_id", v.electionId);
                obj.addProperty("category_id", v.categoryId);
                obj.addProperty("candidate_id", v.candidateId);
                obj.addProperty("user_id", v.userId);
                arr.add(obj);
            }
            Request req = baseRequest("/rest/v1/votes", accessToken)
                    .addHeader("Prefer", "resolution=ignore-duplicates")
                    .post(RequestBody.create(gson.toJson(arr), JSON))
                    .build();
            try (Response resp = httpClient.newCall(req).execute()) {
                return resp.isSuccessful() || resp.code() == 409;
            }
        } catch (IOException e) {
            return false;
        }
    }

    public static class OpResult {
        public final boolean success;
        public final String errorMessage;

        public OpResult(boolean success, String errorMessage) {
            this.success = success;
            this.errorMessage = errorMessage;
        }
    }

    private boolean isValidUuid(String s) {
        return s != null && s.matches("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");
    }

    public OpResult upsertElection(Election election, String accessToken) {
        if (!isConfigured()) return new OpResult(false, "Supabase not configured");
        if (accessToken == null || accessToken.isEmpty()) {
            return new OpResult(false, "Sign in with your registered Supabase Admin account to sync online.");
        }
        try {
            // Step 1: Upsert as 'draft' first so our immutability trigger allows adding categories & candidates
            String targetStatus = election.status != null ? election.status : Election.STATUS_DRAFT;
            JsonObject eObj = new JsonObject();
            eObj.addProperty("id", election.id);
            eObj.addProperty("title", election.title);
            eObj.addProperty("description", election.description != null ? election.description : "");
            eObj.addProperty("status", Election.STATUS_DRAFT);
            eObj.addProperty("results_released", election.resultsReleased);
            if (isValidUuid(election.createdBy)) {
                eObj.addProperty("created_by", election.createdBy);
            }

            Request eReq = baseRequest("/rest/v1/elections", accessToken)
                    .addHeader("Prefer", "resolution=merge-duplicates")
                    .post(RequestBody.create(gson.toJson(eObj), JSON))
                    .build();
            try (Response eResp = httpClient.newCall(eReq).execute()) {
                if (!eResp.isSuccessful()) {
                    String err = eResp.body() != null ? eResp.body().string() : ("HTTP " + eResp.code());
                    return new OpResult(false, parseSupabaseError(err, "Failed to save election (" + eResp.code() + ")"));
                }
            }

            // Step 2: Upsert categories & candidates while in 'draft'
            for (PositionCategory cat : election.categories) {
                JsonObject cObj = new JsonObject();
                cObj.addProperty("id", cat.id);
                cObj.addProperty("election_id", election.id);
                cObj.addProperty("name", cat.name);
                cObj.addProperty("sort_order", cat.sortOrder);

                Request cReq = baseRequest("/rest/v1/categories", accessToken)
                        .addHeader("Prefer", "resolution=merge-duplicates")
                        .post(RequestBody.create(gson.toJson(cObj), JSON))
                        .build();
                try (Response cResp = httpClient.newCall(cReq).execute()) {
                    if (!cResp.isSuccessful()) {
                        String err = cResp.body() != null ? cResp.body().string() : ("HTTP " + cResp.code());
                        return new OpResult(false, parseSupabaseError(err, "Failed to save category"));
                    }
                }

                for (Candidate cand : cat.candidates) {
                    JsonObject candObj = new JsonObject();
                    candObj.addProperty("id", cand.id);
                    candObj.addProperty("category_id", cat.id);
                    candObj.addProperty("full_name", cand.fullName);
                    candObj.addProperty("party_tagline", cand.partyTagline);
                    candObj.addProperty("photo_url", cand.photoUrl != null ? cand.photoUrl : "");

                    Request candReq = baseRequest("/rest/v1/candidates", accessToken)
                            .addHeader("Prefer", "resolution=merge-duplicates")
                            .post(RequestBody.create(gson.toJson(candObj), JSON))
                            .build();
                    try (Response candResp = httpClient.newCall(candReq).execute()) {
                        if (!candResp.isSuccessful()) {
                            String err = candResp.body() != null ? candResp.body().string() : ("HTTP " + candResp.code());
                            return new OpResult(false, parseSupabaseError(err, "Failed to save candidate"));
                        }
                    }
                }
            }

            // Step 3: Lock status to 'live' or 'closed' if requested
            if (!Election.STATUS_DRAFT.equalsIgnoreCase(targetStatus)) {
                return updateElectionStatusRemote(election.id, targetStatus, election.resultsReleased, accessToken);
            }
            return new OpResult(true, null);
        } catch (IOException e) {
            return new OpResult(false, e.getMessage());
        }
    }

    public OpResult updateElectionStatusRemote(String electionId, String status,
                                               boolean resultsReleased, String accessToken) {
        if (!isConfigured() || accessToken == null || accessToken.isEmpty()) {
            return new OpResult(false, "Not authenticated with Supabase");
        }
        try {
            JsonObject patch = new JsonObject();
            patch.addProperty("status", status);
            patch.addProperty("results_released", resultsReleased);
            Request req = baseRequest("/rest/v1/elections?id=eq." + electionId, accessToken)
                    .patch(RequestBody.create(gson.toJson(patch), JSON))
                    .build();
            try (Response resp = httpClient.newCall(req).execute()) {
                if (!resp.isSuccessful()) {
                    String err = resp.body() != null ? resp.body().string() : ("HTTP " + resp.code());
                    return new OpResult(false, parseSupabaseError(err, "Status update failed"));
                }
                return new OpResult(true, null);
            }
        } catch (IOException e) {
            return new OpResult(false, e.getMessage());
        }
    }

    public boolean deleteElection(String electionId, String accessToken) {
        if (!isConfigured())
            return false;
        try {
            Request req = baseRequest("/rest/v1/elections?id=eq." + electionId, accessToken)
                    .delete()
                    .build();
            try (Response resp = httpClient.newCall(req).execute()) {
                return resp.isSuccessful();
            }
        } catch (IOException e) {
            return false;
        }
    }

    public String uploadCandidatePhoto(File localFile, String fileName, String accessToken) {
        if (!isConfigured() || localFile == null || !localFile.exists()) return "";
        try {
            String uniqueName = System.currentTimeMillis() + "_" + fileName;
            String objectPath = "candidates/" + uniqueName;
            Request.Builder reqBuilder = new Request.Builder()
                    .url(baseUrl() + "/storage/v1/object/candidate-photos/" + objectPath)
                    .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                    .post(RequestBody.create(localFile, MediaType.get("image/jpeg")));
            if (accessToken != null && !accessToken.isEmpty()) {
                reqBuilder.addHeader("Authorization", "Bearer " + accessToken);
            } else if (BuildConfig.SUPABASE_ANON_KEY.startsWith("eyJ")) {
                reqBuilder.addHeader("Authorization", "Bearer " + BuildConfig.SUPABASE_ANON_KEY);
            }
            Request req = reqBuilder.build();
            try (Response resp = httpClient.newCall(req).execute()) {
                if (resp.isSuccessful()) {
                    return baseUrl() + "/storage/v1/object/public/candidate-photos/" + objectPath;
                }
            }
        } catch (IOException ignored) {}
        return "";
    }

    public static class CloudSnapshot {
        public final List<Election> elections = new ArrayList<>();
        public final List<VoteRecord> votes = new ArrayList<>();
    }

    public CloudSnapshot fetchCloudSnapshot(String accessToken) {
        if (!isConfigured()) return null;
        try {
            JsonArray electionsArr = getJsonArray("/rest/v1/elections?select=*&order=created_at.desc", accessToken);
            JsonArray categoriesArr = getJsonArray("/rest/v1/categories?select=*&order=sort_order.asc", accessToken);
            JsonArray candidatesArr = getJsonArray("/rest/v1/candidates?select=*", accessToken);
            JsonArray votesArr = getJsonArray("/rest/v1/votes?select=*", accessToken);

            if (electionsArr == null) return null;

            CloudSnapshot snap = new CloudSnapshot();
            Map<String, Election> electionMap = new HashMap<>();
            Map<String, PositionCategory> catMap = new HashMap<>();

            for (JsonElement el : electionsArr) {
                JsonObject o = el.getAsJsonObject();
                Election e = new Election(
                        getStr(o, "id"),
                        getStr(o, "title"),
                        getStr(o, "description"),
                        getStr(o, "status"),
                        o.has("results_released") && !o.get("results_released").isJsonNull()
                                && o.get("results_released").getAsBoolean(),
                        getStr(o, "created_by"),
                        System.currentTimeMillis()
                );
                snap.elections.add(e);
                electionMap.put(e.id, e);
            }

            if (categoriesArr != null) {
                for (JsonElement el : categoriesArr) {
                    JsonObject o = el.getAsJsonObject();
                    String electionId = getStr(o, "election_id");
                    Election parent = electionMap.get(electionId);
                    if (parent != null) {
                        int order = o.has("sort_order") && !o.get("sort_order").isJsonNull()
                                ? o.get("sort_order").getAsInt() : 0;
                        PositionCategory cat = new PositionCategory(
                                getStr(o, "id"), electionId, getStr(o, "name"), order);
                        parent.categories.add(cat);
                        catMap.put(cat.id, cat);
                    }
                }
            }

            if (candidatesArr != null) {
                for (JsonElement el : candidatesArr) {
                    JsonObject o = el.getAsJsonObject();
                    String catId = getStr(o, "category_id");
                    PositionCategory parent = catMap.get(catId);
                    if (parent != null) {
                        Candidate cand = new Candidate(
                                getStr(o, "id"),
                                catId,
                                getStr(o, "full_name"),
                                getStr(o, "party_tagline"),
                                getStr(o, "photo_url")
                        );
                        parent.candidates.add(cand);
                    }
                }
            }

            if (votesArr != null) {
                for (JsonElement el : votesArr) {
                    JsonObject o = el.getAsJsonObject();
                    snap.votes.add(new VoteRecord(
                            getStr(o, "id"),
                            getStr(o, "election_id"),
                            getStr(o, "category_id"),
                            getStr(o, "candidate_id"),
                            getStr(o, "user_id"),
                            System.currentTimeMillis(),
                            true
                    ));
                }
            }

            return snap;
        } catch (Exception e) {
            return null;
        }
    }

    private JsonArray getJsonArray(String path, String accessToken) throws IOException {
        Request req = baseRequest(path, accessToken).get().build();
        try (Response resp = httpClient.newCall(req).execute()) {
            if (!resp.isSuccessful() || resp.body() == null) return null;
            String raw = resp.body().string();
            JsonElement parsed = JsonParser.parseString(raw);
            return parsed.isJsonArray() ? parsed.getAsJsonArray() : null;
        }
    }

    private String getStr(JsonObject o, String key) {
        return (o.has(key) && !o.get(key).isJsonNull()) ? o.get(key).getAsString() : "";
    }

    private void ensureProfileRow(User user, String accessToken) {
        if (!isConfigured() || user == null || !isValidUuid(user.id)
                || accessToken == null || accessToken.isEmpty()) return;
        try {
            JsonObject obj = new JsonObject();
            obj.addProperty("id", user.id);
            obj.addProperty("full_name", user.fullName != null ? user.fullName : user.email);
            obj.addProperty("email", user.email.toLowerCase());
            obj.addProperty("role", user.role != null ? user.role : "voter");
            obj.addProperty("auth_provider", user.authProvider != null ? user.authProvider : "email");
            Request req = baseRequest("/rest/v1/profiles", accessToken)
                    .addHeader("Prefer", "resolution=ignore-duplicates")
                    .post(RequestBody.create(gson.toJson(obj), JSON))
                    .build();
            try (Response ignored = httpClient.newCall(req).execute()) {}
        } catch (IOException ignored) {}
    }

    private AuthResult parseAuthResponse(String raw, String provider) {
        JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
        String accessToken = root.has("access_token") && !root.get("access_token").isJsonNull()
                ? root.get("access_token").getAsString()
                : "";
        JsonObject userObj = root.has("user") && root.get("user").isJsonObject()
                ? root.getAsJsonObject("user")
                : root;

        String id = userObj.has("id") ? userObj.get("id").getAsString() : "";
        String email = userObj.has("email") ? userObj.get("email").getAsString() : "";
        String fullName = email;
        String role = "voter";

        if (userObj.has("user_metadata") && userObj.get("user_metadata").isJsonObject()) {
            JsonObject meta = userObj.getAsJsonObject("user_metadata");
            if (meta.has("full_name") && !meta.get("full_name").isJsonNull()) {
                fullName = meta.get("full_name").getAsString();
            } else if (meta.has("name") && !meta.get("name").isJsonNull()) {
                fullName = meta.get("name").getAsString();
            }
            if (meta.has("role") && !meta.get("role").isJsonNull()) {
                role = meta.get("role").getAsString();
            }
        }
        User user = new User(id, fullName, email, role, provider);
        return new AuthResult(true, user, accessToken, null);
    }

    private String parseSupabaseError(String raw, String fallback) {
        try {
            JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
            if (obj.has("error_description"))
                return obj.get("error_description").getAsString();
            if (obj.has("msg"))
                return obj.get("msg").getAsString();
            if (obj.has("message"))
                return obj.get("message").getAsString();
        } catch (Exception ignored) {
        }
        return fallback;
    }
}
