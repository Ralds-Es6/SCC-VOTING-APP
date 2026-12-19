package com.scc.votes.ui.main;

import android.content.Intent;
import android.net.ConnectivityManager;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.scc.votes.R;
import com.scc.votes.data.repository.ElectionRepository;
import com.scc.votes.model.User;
import com.scc.votes.ui.admin.AdminDashboardFragment;
import com.scc.votes.ui.auth.LoginActivity;
import com.scc.votes.ui.ballot.BallotFragment;
import com.scc.votes.ui.profile.ProfileFragment;
import com.scc.votes.ui.results.ResultsFragment;
import com.scc.votes.utils.AppNotifier;
import com.scc.votes.utils.NetworkUtils;
import com.scc.votes.utils.SessionManager;

public class MainActivity extends AppCompatActivity {
    public static final String EXTRA_WELCOME_MESSAGE = "extra_welcome_message";

    private BottomNavigationView bottomNav;
    private View mainOfflineStrip;
    private TextView tvMainOfflineStrip;
    private User currentUser;
    private ElectionRepository electionRepo;
    private ConnectivityManager.NetworkCallback networkCallback;
    private boolean wasOffline = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        SessionManager session = new SessionManager(this);
        currentUser = session.getCurrentUser();
        if (currentUser == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        setContentView(R.layout.activity_main);
        electionRepo = new ElectionRepository(this);
        bottomNav = findViewById(R.id.bottomNav);
        mainOfflineStrip = findViewById(R.id.mainOfflineStrip);
        tvMainOfflineStrip = findViewById(R.id.tvMainOfflineStrip);

        bottomNav.getMenu().clear();
        bottomNav.inflateMenu(currentUser.isAdmin() ? R.menu.bottom_nav_admin : R.menu.bottom_nav_voter);

        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_ballot && !currentUser.isAdmin()) {
                switchFragment(new BallotFragment());
                return true;
            } else if (id == R.id.nav_results) {
                switchFragment(new ResultsFragment());
                return true;
            } else if (id == R.id.nav_manage && currentUser.isAdmin()) {
                switchFragment(new AdminDashboardFragment());
                return true;
            } else if (id == R.id.nav_profile) {
                switchFragment(new ProfileFragment());
                return true;
            }
            return false;
        });

        boolean onlineNow = NetworkUtils.isOnline(this);
        wasOffline = !onlineNow;
        updateConnectionBanner(onlineNow);

        networkCallback = NetworkUtils.registerNetworkListener(this, isOnline -> {
            updateConnectionBanner(isOnline);
            if (isOnline && wasOffline) {
                wasOffline = false;
                int pending = electionRepo.getPendingVoteCount();
                if (pending > 0) {
                    electionRepo.syncPendingVotes((synced, remaining, msg) -> {
                        updateConnectionBanner(true);
                        if (synced && remaining == 0) {
                            AppNotifier.success(MainActivity.this, "Back online · Votes submitted",
                                    "Your saved ballot has been submitted.");
                        }
                    });
                } else {
                    AppNotifier.success(MainActivity.this, "Back online", "You're connected again.");
                }
            } else if (!isOnline) {
                wasOffline = true;
            }
        });

        // Auto-sync any queued offline votes when opening the app
        int initialPending = electionRepo.getPendingVoteCount();
        electionRepo.syncPendingVotes((synced, remaining, msg) -> {
            updateConnectionBanner(NetworkUtils.isOnline(this));
            if (initialPending > 0 && synced && remaining == 0) {
                AppNotifier.success(MainActivity.this, "Saved ballot submitted",
                        "Your offline votes have been submitted.");
            }
        });

        if (savedInstanceState == null) {
            bottomNav.setSelectedItemId(currentUser.isAdmin() ? R.id.nav_manage : R.id.nav_ballot);
            String welcome = getIntent().getStringExtra(EXTRA_WELCOME_MESSAGE);
            if (welcome != null && !welcome.isEmpty()) {
                bottomNav.post(() -> AppNotifier.success(MainActivity.this, welcome));
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateConnectionBanner(NetworkUtils.isOnline(this));
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        NetworkUtils.unregisterNetworkListener(this, networkCallback);
    }

    public void updateConnectionBanner(boolean isOnline) {
        if (mainOfflineStrip == null || tvMainOfflineStrip == null) return;
        int pending = electionRepo != null ? electionRepo.getPendingVoteCount() : 0;
        if (!isOnline) {
            if (pending > 0) {
                tvMainOfflineStrip.setText("You're offline · " + pending + " vote(s) saved and will submit once reconnected.");
            } else {
                tvMainOfflineStrip.setText("You're offline · Votes cast now will submit automatically once reconnected.");
            }
            mainOfflineStrip.setVisibility(View.VISIBLE);
        } else if (pending > 0) {
            tvMainOfflineStrip.setText(pending + " saved vote(s) waiting to send · Tap Refresh in Profile.");
            mainOfflineStrip.setVisibility(View.VISIBLE);
        } else {
            mainOfflineStrip.setVisibility(View.GONE);
        }
    }

    public void openResultsTab(String electionId) {
        bottomNav.setSelectedItemId(R.id.nav_results);
        switchFragment(ResultsFragment.newInstance(electionId));
    }

    private void switchFragment(Fragment fragment) {
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragmentContainer, fragment)
                .commit();
    }
}
