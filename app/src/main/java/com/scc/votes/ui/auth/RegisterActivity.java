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
import com.scc.votes.utils.ValidationUtils;

import java.util.concurrent.Executors;

public class RegisterActivity extends AppCompatActivity {
    private TextInputLayout tilFullName, tilEmail, tilPassword, tilConfirmPassword;
    private TextInputEditText etFullName, etEmail, etPassword, etConfirmPassword;
    private MaterialButton btnCreateAccount, btnGoogleRegister;
    private View offlineBanner;
    private AuthRepository authRepo;
    private ConnectivityManager.NetworkCallback networkCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);
        authRepo = new AuthRepository(this);

        tilFullName = findViewById(R.id.tilFullName);
        tilEmail = findViewById(R.id.tilEmail);
        tilPassword = findViewById(R.id.tilPassword);
        tilConfirmPassword = findViewById(R.id.tilConfirmPassword);

        etFullName = findViewById(R.id.etFullName);
        etEmail = findViewById(R.id.etEmail);
        etPassword = findViewById(R.id.etPassword);
        etConfirmPassword = findViewById(R.id.etConfirmPassword);
        btnCreateAccount = findViewById(R.id.btnCreateAccount);
        btnGoogleRegister = findViewById(R.id.btnGoogleRegister);
        offlineBanner = findViewById(R.id.offlineBanner);

        if (offlineBanner != null) {
            TextView tvTitle = offlineBanner.findViewById(R.id.tvBannerTitle);
            TextView tvSub = offlineBanner.findViewById(R.id.tvBannerSubtitle);
            if (tvTitle != null) tvTitle.setText("Internet required to register");
            if (tvSub != null) tvSub.setText("Connect to Wi-Fi or mobile data to create and verify your voter account.");
        }

        updateOfflineBanner(NetworkUtils.isOnline(this));
        networkCallback = NetworkUtils.registerNetworkListener(this, this::updateOfflineBanner);

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.tvGoToSignIn).setOnClickListener(v -> finish());
        btnCreateAccount.setOnClickListener(v -> attemptRegister());
        btnGoogleRegister.setOnClickListener(v -> startGoogleRegister());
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

    private void attemptRegister() {
        String name = etFullName.getText() != null ? etFullName.getText().toString().trim() : "";
        String email = etEmail.getText() != null ? etEmail.getText().toString().trim() : "";
        String password = etPassword.getText() != null ? etPassword.getText().toString() : "";
        String confirm = etConfirmPassword.getText() != null ? etConfirmPassword.getText().toString() : "";

        String nameErr = ValidationUtils.validateFullName(name);
        String emailErr = ValidationUtils.validateEmail(email);
        String passErr = ValidationUtils.validatePassword(password);
        String confirmErr = ValidationUtils.validateConfirmPassword(password, confirm);

        tilFullName.setError(nameErr);
        tilEmail.setError(emailErr);
        tilPassword.setError(passErr);
        tilConfirmPassword.setError(confirmErr);

        if (nameErr != null || emailErr != null || passErr != null || confirmErr != null) {
            return;
        }

        boolean needsCloud = BuildConfig.SUPABASE_URL != null && !BuildConfig.SUPABASE_URL.isEmpty();
        if (needsCloud && !NetworkUtils.isOnline(this)) {
            updateOfflineBanner(false);
            AppNotifier.pulseBanner(offlineBanner);
            return;
        }

        ButtonLoadingHelper.start(btnCreateAccount, "Creating account...",
                ContextCompat.getColor(this, R.color.white));

        authRepo.register(name, email, password, new AuthRepository.AuthCallback() {
            @Override
            public void onSuccess(User user) {
                ButtonLoadingHelper.finish(btnCreateAccount, () ->
                        openMain("Voter account created! Welcome, " + user.fullName + "."));
            }

            @Override
            public void onError(String message) {
                ButtonLoadingHelper.finish(btnCreateAccount, () ->
                        AppNotifier.error(RegisterActivity.this, "Registration Failed", message));
            }
        });
    }

    private void startGoogleRegister() {
        boolean needsCloud = BuildConfig.SUPABASE_URL != null && !BuildConfig.SUPABASE_URL.isEmpty();
        if (needsCloud && !NetworkUtils.isOnline(this)) {
            updateOfflineBanner(false);
            AppNotifier.pulseBanner(offlineBanner);
            return;
        }

        if (BuildConfig.GOOGLE_WEB_CLIENT_ID != null && !BuildConfig.GOOGLE_WEB_CLIENT_ID.isEmpty()) {
            ButtonLoadingHelper.start(btnGoogleRegister, "Connecting to Google...",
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
                                runOnUiThread(() -> ButtonLoadingHelper.updateText(btnGoogleRegister, "Creating account..."));
                                authRepo.signInWithGoogle(
                                        googleCred.getIdToken(),
                                        googleCred.getDisplayName(),
                                        googleCred.getId(),
                                        new AuthRepository.AuthCallback() {
                                            @Override
                                            public void onSuccess(User user) {
                                                ButtonLoadingHelper.finish(btnGoogleRegister, () ->
                                                        openMain("Signed in with Google as " + user.fullName));
                                            }

                                            @Override
                                            public void onError(String message) {
                                                Log.e("SCC_GOOGLE_AUTH", "Supabase Google register error: " + message);
                                                ButtonLoadingHelper.finish(btnGoogleRegister, () ->
                                                        AppNotifier.error(RegisterActivity.this, "Google Sign-In Failed", message));
                                            }
                                        });
                            } else {
                                runOnUiThread(() -> ButtonLoadingHelper.finish(btnGoogleRegister, () ->
                                        AppNotifier.error(RegisterActivity.this, "Google Sign-In Failed", "Couldn't complete Google Sign-In. Please try again.")));
                            }
                        }

                        @Override
                        public void onError(@NonNull GetCredentialException e) {
                            Log.e("SCC_GOOGLE_AUTH", "Credential Manager error: " + e.getMessage());
                            runOnUiThread(() -> {
                                ButtonLoadingHelper.restore(btnGoogleRegister);
                                AppNotifier.warning(RegisterActivity.this, "Google Sign-In Cancelled", e.getMessage());
                            });
                        }
                    });
        } else {
            new AlertDialog.Builder(this)
                    .setTitle("Continue with Google (Demo)")
                    .setMessage("Register demo voter account using Google profile (Name & Email)?")
                    .setPositiveButton("Continue", (d, w) -> authRepo.signInWithGoogle(
                            null, "Maria Santos", "maria.santos@scc.edu.ph",
                            new AuthRepository.AuthCallback() {
                                @Override
                                public void onSuccess(User user) {
                                    openMain("Signed in with Google as " + user.fullName);
                                }

                                @Override
                                public void onError(String message) {
                                    AppNotifier.error(RegisterActivity.this, "Registration Failed", message);
                                }
                            }))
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
