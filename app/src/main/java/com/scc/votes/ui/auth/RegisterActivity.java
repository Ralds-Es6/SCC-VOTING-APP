package com.scc.votes.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.scc.votes.R;
import com.scc.votes.data.repository.AuthRepository;
import com.scc.votes.model.User;
import com.scc.votes.ui.main.MainActivity;
import com.scc.votes.utils.ValidationUtils;

public class RegisterActivity extends AppCompatActivity {
    private TextInputLayout tilFullName, tilEmail, tilPassword, tilConfirmPassword;
    private TextInputEditText etFullName, etEmail, etPassword, etConfirmPassword;
    private MaterialButton btnCreateAccount;
    private AuthRepository authRepo;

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

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.tvGoToSignIn).setOnClickListener(v -> finish());
        btnCreateAccount.setOnClickListener(v -> attemptRegister());

        findViewById(R.id.btnGoogleRegister).setOnClickListener(v -> {
            new AlertDialog.Builder(this)
                    .setTitle("Continue with Google")
                    .setMessage("Register verified voter account using Google profile (Name & Email)?")
                    .setPositiveButton("Continue", (d, w) -> authRepo.signInWithGoogle(
                            null, "Maria Santos", "maria.santos@scc.edu.ph",
                            new AuthRepository.AuthCallback() {
                                @Override
                                public void onSuccess(User user) {
                                    openMain();
                                }

                                @Override
                                public void onError(String message) {
                                    Toast.makeText(RegisterActivity.this, message, Toast.LENGTH_SHORT).show();
                                }
                            }))
                    .setNegativeButton("Cancel", null)
                    .show();
        });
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

        btnCreateAccount.setEnabled(false);
        btnCreateAccount.setText("Creating account...");

        authRepo.register(name, email, password, new AuthRepository.AuthCallback() {
            @Override
            public void onSuccess(User user) {
                Toast.makeText(RegisterActivity.this, "Voter account created!", Toast.LENGTH_SHORT).show();
                openMain();
            }

            @Override
            public void onError(String message) {
                btnCreateAccount.setEnabled(true);
                btnCreateAccount.setText("Create Account");
                tilEmail.setError(message);
            }
        });
    }

    private void openMain() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
