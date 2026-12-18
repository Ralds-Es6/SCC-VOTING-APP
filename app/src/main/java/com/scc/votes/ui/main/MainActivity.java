package com.scc.votes.ui.main;

import android.content.Intent;
import android.os.Bundle;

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
import com.scc.votes.utils.SessionManager;

public class MainActivity extends AppCompatActivity {
    private BottomNavigationView bottomNav;
    private User currentUser;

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
        bottomNav = findViewById(R.id.bottomNav);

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

        // Auto-sync any queued offline votes when opening the app
        new ElectionRepository(this).syncPendingVotes((synced, remaining, msg) -> {});

        if (savedInstanceState == null) {
            bottomNav.setSelectedItemId(currentUser.isAdmin() ? R.id.nav_manage : R.id.nav_ballot);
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
