package com.scc.votes.ui.auth;

import android.content.Intent;
import android.net.ConnectivityManager;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialException;

import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.scc.votes.BuildConfig;
import com.scc.votes.R;
import com.scc.votes.data.repository.AuthRepository;
import com.scc.votes.model.User;
import com.scc.votes.ui.main.MainActivity;
import com.scc.votes.utils.AppNotifier;
import com.scc.votes.utils.ButtonLoadingHelper;
import com.scc.votes.utils.NetworkUtils;
import com.scc.votes.utils.SessionManager;
import com.scc.votes.utils.ValidationUtils;

import java.util.concurrent.Executors;

public class LoginActivity extends AppCompatActivity {
    private TextInputLayout tilEmail, tilPassword;
    private TextInputEditText etEmail, etPassword;
    private MaterialButton btnSignIn, btnGoogleSignIn;
    private View offlineBanner;
    private AuthRepository authRepo;
    private ConnectivityManager.NetworkCallback networkCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        SessionManager session = new SessionManager(this);
        if (session.isLoggedIn()) {
            openMain(null);
            return;
        }

        setContentView(R.layout.activity_login);
        authRepo = new AuthRepository(this);

        tilEmail = findViewById(R.id.tilEmail);
        tilPassword = findViewById(R.id.tilPassword);
        etEmail = findViewById(R.id.etEmail);
        etPassword = findViewById(R.id.etPassword);
        btnSignIn = findViewById(R.id.btnSignIn);
        btnGoogleSignIn = findViewById(R.id.btnGoogleSignIn);
        offlineBanner = findViewById(R.id.offlineBanner);

        if (offlineBanner != null) {
            TextView tvTitle = offlineBanner.findViewById(R.id.tvBannerTitle);
            TextView tvSub = offlineBanner.findViewById(R.id.tvBannerSubtitle);
            if (tvTitle != null) tvTitle.setText("You're offline");
            if (tvSub != null) tvSub.setText("You can still sign in with a previously used email. Internet is required for Google Sign-In or new accounts.");
        }

        updateOfflineBanner(NetworkUtils.isOnline(this));
        networkCallback = NetworkUtils.registerNetworkListener(this, this::updateOfflineBanner);

        btnSignIn.setOnClickListener(v -> attemptLogin());
        btnGoogleSignIn.setOnClickListener(v -> startGoogleSignIn());

        findViewById(R.id.tvGoToRegister).setOnClickListener(v ->
                startActivity(new Intent(this, RegisterActivity.class)));

        findViewById(R.id.btnFillVoter).setOnClickListener(v -> {
            etEmail.setText("gerald.quinto@scc.edu.ph");
            etPassword.setText("voter1234");
            tilEmail.setError(null);
            tilPassword.setError(null);
        });

        findViewById(R.id.btnFillAdmin).setOnClickListener(v -> {
            etEmail.setText("scc.admin@gmail.com");
            etPassword.setText("admin1234");
            tilEmail.setError(null);
            tilPassword.setError(null);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateOfflineBanner(NetworkUtils.isOnline(this));
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        NetworkUtils.unregisterNetworkListener(this, networkCallback);
    }

    private void updateOfflineBanner(boolean isOnline) {
        if (offlineBanner == null) return;
        boolean needsCloud = BuildConfig.SUPABASE_URL != null && !BuildConfig.SUPABASE_URL.isEmpty();
        offlineBanner.setVisibility((needsCloud && !isOnline) ? View.VISIBLE : View.GONE);
    }

    private void attemptLogin() {
        String email = etEmail.getText() != null ? etEmail.getText().toString().trim() : "";
        String password = etPassword.getText() != null ? etPassword.getText().toString() : "";

        String emailErr = ValidationUtils.validateEmail(email);
        String passErr = ValidationUtils.validateRequiredText(password, "Password");

        tilEmail.setError(emailErr);
        tilPassword.setError(passErr);

        if (emailErr != null || passErr != null) return;

        ButtonLoadingHelper.start(btnSignIn, "Signing in...",
                ContextCompat.getColor(this, R.color.white));

        authRepo.login(email, password, new AuthRepository.AuthCallback() {
            @Override
            public void onSuccess(User user) {
                ButtonLoadingHelper.finish(btnSignIn, () ->
                        openMain("Welcome back, " + user.fullName + "!"));
            }

            @Override
            public void onError(String message) {
                ButtonLoadingHelper.finish(btnSignIn, () ->
                        AppNotifier.error(LoginActivity.this, "Sign-In Failed", message));
            }
        });
    }

    private void startGoogleSignIn() {
        boolean needsCloud = BuildConfig.SUPABASE_URL != null && !BuildConfig.SUPABASE_URL.isEmpty();
        if (needsCloud && !NetworkUtils.isOnline(this)) {
            updateOfflineBanner(false);
            AppNotifier.pulseBanner(offlineBanner);
            return;
        }

        if (BuildConfig.GOOGLE_WEB_CLIENT_ID != null && !BuildConfig.GOOGLE_WEB_CLIENT_ID.isEmpty()) {
            ButtonLoadingHelper.start(btnGoogleSignIn, "Connecting to Google...",
                    ContextCompat.getColor(this, R.color.scc_green));

            CredentialManager credentialManager = CredentialManager.create(this);
            GetSignInWithGoogleOption googleOption = new GetSignInWithGoogleOption.Builder(
                    BuildConfig.GOOGLE_WEB_CLIENT_ID
            ).build();

            GetCredentialRequest request = new GetCredentialRequest.Builder()
                    .addCredentialOption(googleOption)
                    .build();

            credentialManager.getCredentialAsync(
                    this,
                    request,
                    null,
                    Executors.newSingleThreadExecutor(),
                    new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                        @Override
                        public void onResult(GetCredentialResponse result) {
                            Credential cred = result.getCredential();
                            if (cred instanceof CustomCredential
                                    && GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(cred.getType())) {
                                GoogleIdTokenCredential googleCred = GoogleIdTokenCredential.createFrom(cred.getData());
                                Log.d("SCC_GOOGLE_AUTH", "Got Google ID token for " + googleCred.getId());
                                runOnUiThread(() -> ButtonLoadingHelper.updateText(btnGoogleSignIn, "Signing in..."));
                                authRepo.signInWithGoogle(
                                        googleCred.getIdToken(),
                                        googleCred.getDisplayName(),
                                        googleCred.getId(),
                                        new AuthRepository.AuthCallback() {
                                            @Override
                                            public void onSuccess(User user) {
                                                ButtonLoadingHelper.finish(btnGoogleSignIn, () ->
                                                        openMain("Signed in with Google as " + user.fullName));
                                            }

                                            @Override
                                            public void onError(String message) {
                                                Log.e("SCC_GOOGLE_AUTH", "Supabase Google sign-in error: " + message);
                                                ButtonLoadingHelper.finish(btnGoogleSignIn, () ->
                                                        AppNotifier.error(LoginActivity.this, "Google Sign-In Failed", message));
                                            }
                                        });
                            } else {
                                runOnUiThread(() -> ButtonLoadingHelper.finish(btnGoogleSignIn, () ->
                                        AppNotifier.error(LoginActivity.this, "Google Sign-In Failed", "Couldn't complete Google Sign-In. Please try again.")));
                            }
                        }

                        @Override
                        public void onError(@NonNull GetCredentialException e) {
                            Log.e("SCC_GOOGLE_AUTH", "Credential Manager error: " + e.getClass().getSimpleName() + ": " + e.getMessage());
                            runOnUiThread(() -> {
                                ButtonLoadingHelper.restore(btnGoogleSignIn);
                                AppNotifier.warning(LoginActivity.this, "Google Sign-In Cancelled", e.getMessage());
                            });
                        }
                    });
        } else {
            // Demo Google OAuth picker when GOOGLE_WEB_CLIENT_ID is not yet set in local.properties
            String[] demoGoogleAccounts = {
                    "Gerald Quinto (gerald.quinto@scc.edu.ph)",
                    "Carlos Mendoza (carlos.mendoza@scc.edu.ph)"
            };
            new AlertDialog.Builder(this)
                    .setTitle("Continue with Google (Demo)")
                    .setItems(demoGoogleAccounts, (dialog, which) -> {
                        String name = which == 0 ? "Gerald Quinto" : "Carlos Mendoza";
                        String email = which == 0 ? "gerald.quinto@scc.edu.ph" : "carlos.mendoza@scc.edu.ph";
                        authRepo.signInWithGoogle(null, name, email, new AuthRepository.AuthCallback() {
                            @Override
                            public void onSuccess(User user) {
                                openMain("Signed in with Google as " + user.fullName);
                            }

                            @Override
                            public void onError(String message) {
                                AppNotifier.error(LoginActivity.this, "Sign-In Failed", message);
                            }
                        });
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        }
    }

    private void openMain(String welcomeMessage) {
        Intent intent = new Intent(this, MainActivity.class);
        if (welcomeMessage != null && !welcomeMessage.isEmpty()) {
            intent.putExtra(MainActivity.EXTRA_WELCOME_MESSAGE, welcomeMessage);
        }
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
