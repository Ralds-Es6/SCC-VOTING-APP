package com.scc.votes.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialException;

import com.google.android.libraries.identity.googleid.GetGoogleIdOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.scc.votes.BuildConfig;
import com.scc.votes.R;
import com.scc.votes.data.repository.AuthRepository;
import com.scc.votes.model.User;
import com.scc.votes.ui.main.MainActivity;
import com.scc.votes.utils.SessionManager;
import com.scc.votes.utils.ValidationUtils;

import java.util.concurrent.Executors;

public class LoginActivity extends AppCompatActivity {
    private TextInputLayout tilEmail, tilPassword;
    private TextInputEditText etEmail, etPassword;
    private MaterialButton btnSignIn, btnGoogleSignIn;
    private AuthRepository authRepo;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        SessionManager session = new SessionManager(this);
        if (session.isLoggedIn()) {
            openMain();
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

    private void attemptLogin() {
        String email = etEmail.getText() != null ? etEmail.getText().toString().trim() : "";
        String password = etPassword.getText() != null ? etPassword.getText().toString() : "";

        String emailErr = ValidationUtils.validateEmail(email);
        String passErr = ValidationUtils.validateRequiredText(password, "Password");

        tilEmail.setError(emailErr);
        tilPassword.setError(passErr);

        if (emailErr != null || passErr != null) return;

        btnSignIn.setEnabled(false);
        btnSignIn.setText("Signing in...");

        authRepo.login(email, password, new AuthRepository.AuthCallback() {
            @Override
            public void onSuccess(User user) {
                Toast.makeText(LoginActivity.this, "Welcome, " + user.fullName + "!", Toast.LENGTH_SHORT).show();
                openMain();
            }

            @Override
            public void onError(String message) {
                btnSignIn.setEnabled(true);
                btnSignIn.setText("Sign In");
                tilPassword.setError(message);
            }
        });
    }

    private void startGoogleSignIn() {
        if (BuildConfig.GOOGLE_WEB_CLIENT_ID != null && !BuildConfig.GOOGLE_WEB_CLIENT_ID.isEmpty()) {
            CredentialManager credentialManager = CredentialManager.create(this);
            GetGoogleIdOption googleIdOption = new GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
                    .build();

            GetCredentialRequest request = new GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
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
                                authRepo.signInWithGoogle(
                                        googleCred.getIdToken(),
                                        googleCred.getDisplayName(),
                                        googleCred.getId(),
                                        new AuthRepository.AuthCallback() {
                                            @Override
                                            public void onSuccess(User user) {
                                                openMain();
                                            }

                                            @Override
                                            public void onError(String message) {
                                                Toast.makeText(LoginActivity.this, message, Toast.LENGTH_LONG).show();
                                            }
                                        });
                            }
                        }

                        @Override
                        public void onError(@NonNull GetCredentialException e) {
                            runOnUiThread(() -> Toast.makeText(LoginActivity.this,
                                    "Google Sign-In cancelled: " + e.getMessage(), Toast.LENGTH_SHORT).show());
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
                                Toast.makeText(LoginActivity.this, "Signed in with Google as " + user.fullName, Toast.LENGTH_SHORT).show();
                                openMain();
                            }

                            @Override
                            public void onError(String message) {
                                Toast.makeText(LoginActivity.this, message, Toast.LENGTH_SHORT).show();
                            }
                        });
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        }
    }

    private void openMain() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
