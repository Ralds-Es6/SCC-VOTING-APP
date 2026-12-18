package com.scc.votes.data.remote;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.scc.votes.BuildConfig;
import com.scc.votes.model.Candidate;
import com.scc.votes.model.Election;
import com.scc.votes.model.PositionCategory;
import com.scc.votes.model.User;
import com.scc.votes.model.VoteRecord;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Lightweight HTTPS client for Supabase Auth & PostgREST endpoints.
 * Falls back cleanly to local SQLite offline mode when SUPABASE_URL is empty or device is offline.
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
        String token = (bearerToken != null && !bearerToken.isEmpty())
                ? bearerToken : BuildConfig.SUPABASE_ANON_KEY;
        return new Request.Builder()
                .url(baseUrl() + path)
                .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + token)
                .addHeader("Content-Type", "application/json");
    }

    public AuthResult signInWithEmail(String email, String password) {
        if (!isConfigured()) return new AuthResult(false, null, null, "Supabase not configured");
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
                return parseAuthResponse(raw, "email");
            }
        } catch (Exception e) {
            return new AuthResult(false, null, null, e.getMessage());
        }
    }

    public AuthResult signUpWithEmail(String fullName, String email, String password) {
        if (!isConfigured()) return new AuthResult(false, null, null, "Supabase not configured");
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
                return parseAuthResponse(raw, "email");
            }
        } catch (Exception e) {
            return new AuthResult(false, null, null, e.getMessage());
        }
    }

    public AuthResult signInWithGoogleIdToken(String idToken) {
        if (!isConfigured()) return new AuthResult(false, null, null, "Supabase not configured");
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
                return parseAuthResponse(raw, "google");
            }
        } catch (Exception e) {
            return new AuthResult(false, null, null, e.getMessage());
        }
    }

    public boolean pushVotes(List<VoteRecord> votes, String accessToken) {
        if (!isConfigured() || votes == null || votes.isEmpty()) return false;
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

    public boolean upsertElection(Election election, String accessToken) {
        if (!isConfigured()) return false;
        try {
            JsonObject eObj = new JsonObject();
            eObj.addProperty("id", election.id);
            eObj.addProperty("title", election.title);
            eObj.addProperty("description", election.description);
            eObj.addProperty("status", election.status);
            eObj.addProperty("results_released", election.resultsReleased);
            if (election.createdBy != null) eObj.addProperty("created_by", election.createdBy);

            Request eReq = baseRequest("/rest/v1/elections", accessToken)
                    .addHeader("Prefer", "resolution=merge-duplicates")
                    .post(RequestBody.create(gson.toJson(eObj), JSON))
                    .build();
            try (Response eResp = httpClient.newCall(eReq).execute()) {
                if (!eResp.isSuccessful()) return false;
            }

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
                    if (!cResp.isSuccessful()) return false;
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
                        if (!candResp.isSuccessful()) return false;
                    }
                }
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    public boolean deleteElection(String electionId, String accessToken) {
        if (!isConfigured()) return false;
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

    private AuthResult parseAuthResponse(String raw, String provider) {
        JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
        String accessToken = root.has("access_token") && !root.get("access_token").isJsonNull()
                ? root.get("access_token").getAsString() : "";
        JsonObject userObj = root.has("user") && root.get("user").isJsonObject()
                ? root.getAsJsonObject("user") : root;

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
            if (obj.has("error_description")) return obj.get("error_description").getAsString();
            if (obj.has("msg")) return obj.get("msg").getAsString();
            if (obj.has("message")) return obj.get("message").getAsString();
        } catch (Exception ignored) {}
        return fallback;
    }
}
