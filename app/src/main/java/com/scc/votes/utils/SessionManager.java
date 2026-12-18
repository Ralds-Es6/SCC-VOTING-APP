package com.scc.votes.utils;

import android.content.Context;
import android.content.SharedPreferences;

import com.scc.votes.model.User;

public class SessionManager {
    private static final String PREF_NAME = "scc_votes_session";
    private static final String KEY_USER_ID = "user_id";
    private static final String KEY_FULL_NAME = "full_name";
    private static final String KEY_EMAIL = "email";
    private static final String KEY_ROLE = "role";
    private static final String KEY_PROVIDER = "auth_provider";
    private static final String KEY_ACCESS_TOKEN = "access_token";

    private final SharedPreferences prefs;

    public SessionManager(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public void saveSession(User user, String accessToken) {
        prefs.edit()
                .putString(KEY_USER_ID, user.id)
                .putString(KEY_FULL_NAME, user.fullName)
                .putString(KEY_EMAIL, user.email)
                .putString(KEY_ROLE, user.role)
                .putString(KEY_PROVIDER, user.authProvider)
                .putString(KEY_ACCESS_TOKEN, accessToken != null ? accessToken : "")
                .apply();
    }

    public boolean isLoggedIn() {
        return prefs.getString(KEY_USER_ID, null) != null;
    }

    public User getCurrentUser() {
        String id = prefs.getString(KEY_USER_ID, null);
        if (id == null) return null;
        return new User(
                id,
                prefs.getString(KEY_FULL_NAME, "SCC Voter"),
                prefs.getString(KEY_EMAIL, ""),
                prefs.getString(KEY_ROLE, "voter"),
                prefs.getString(KEY_PROVIDER, "email")
        );
    }

    public String getAccessToken() {
        return prefs.getString(KEY_ACCESS_TOKEN, "");
    }

    public void clearSession() {
        prefs.edit().clear().apply();
    }
}
