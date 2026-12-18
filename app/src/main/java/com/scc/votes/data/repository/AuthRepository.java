package com.scc.votes.data.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.scc.votes.data.local.SqliteHelper;
import com.scc.votes.data.remote.SupabaseClient;
import com.scc.votes.model.User;
import com.scc.votes.utils.NetworkUtils;
import com.scc.votes.utils.SessionManager;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AuthRepository {
    public interface AuthCallback {
        void onSuccess(User user);
        void onError(String message);
    }

    private final Context appContext;
    private final SqliteHelper db;
    private final SupabaseClient supabase;
    private final SessionManager session;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public AuthRepository(Context context) {
        this.appContext = context.getApplicationContext();
        this.db = SqliteHelper.getInstance(appContext);
        this.supabase = new SupabaseClient();
        this.session = new SessionManager(appContext);
    }

    public void login(String email, String password, AuthCallback callback) {
        executor.execute(() -> {
            String remoteError = null;
            if (supabase.isConfigured() && NetworkUtils.isOnline(appContext)) {
                SupabaseClient.AuthResult remote = supabase.signInWithEmail(email, password);
                if (remote.success && remote.user != null) {
                    User saved = db.upsertOAuthUser(remote.user.id, remote.user.fullName,
                            remote.user.email, remote.user.role, "email");
                    session.saveSession(saved, remote.accessToken);
                    mainHandler.post(() -> callback.onSuccess(saved));
                    return;
                }
                remoteError = remote.errorMessage;
            }
            // Local SQLite fallback (for offline mode or built-in local demo accounts)
            User localUser = db.authenticateLocalUser(email, password);
            if (localUser != null) {
                session.saveSession(localUser, "");
                mainHandler.post(() -> callback.onSuccess(localUser));
            } else {
                final String finalMsg = (remoteError != null && !remoteError.isEmpty())
                        ? remoteError : "Invalid email or password.";
                mainHandler.post(() -> callback.onError(finalMsg));
            }
        });
    }

    public void register(String fullName, String email, String password, AuthCallback callback) {
        executor.execute(() -> {
            if (supabase.isConfigured() && NetworkUtils.isOnline(appContext)) {
                SupabaseClient.AuthResult remote = supabase.signUpWithEmail(fullName, email, password);
                if (remote.success && remote.user != null) {
                    User saved = db.upsertOAuthUser(remote.user.id, fullName, email, "voter", "email");
                    session.saveSession(saved, remote.accessToken);
                    mainHandler.post(() -> callback.onSuccess(saved));
                    return;
                }
            }
            User created = db.registerLocalUser(fullName, email, password, "voter");
            if (created != null) {
                session.saveSession(created, "");
                mainHandler.post(() -> callback.onSuccess(created));
            } else {
                mainHandler.post(() -> callback.onError("An account with this email already exists."));
            }
        });
    }

    public void signInWithGoogle(String idToken, String displayName, String email, AuthCallback callback) {
        executor.execute(() -> {
            if (supabase.isConfigured() && NetworkUtils.isOnline(appContext) && idToken != null && !idToken.isEmpty()) {
                SupabaseClient.AuthResult remote = supabase.signInWithGoogleIdToken(idToken);
                if (remote.success && remote.user != null) {
                    User saved = db.upsertOAuthUser(remote.user.id, remote.user.fullName,
                            remote.user.email, remote.user.role, "google");
                    session.saveSession(saved, remote.accessToken);
                    mainHandler.post(() -> callback.onSuccess(saved));
                    return;
                }
            }
            // Fallback local Google profile upsert when testing offline or before Supabase keys are added
            String safeName = (displayName != null && !displayName.trim().isEmpty()) ? displayName : "SCC Google Voter";
            String safeEmail = (email != null && !email.trim().isEmpty()) ? email : "google.voter@scc.edu.ph";
            User saved = db.upsertOAuthUser(null, safeName, safeEmail, "voter", "google");
            session.saveSession(saved, "");
            mainHandler.post(() -> callback.onSuccess(saved));
        });
    }
}
