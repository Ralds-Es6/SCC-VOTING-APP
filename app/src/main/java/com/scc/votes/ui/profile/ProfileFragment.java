package com.scc.votes.ui.profile;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.scc.votes.R;
import com.scc.votes.data.repository.ElectionRepository;
import com.scc.votes.model.Election;
import com.scc.votes.model.User;
import com.scc.votes.ui.auth.LoginActivity;
import com.scc.votes.ui.main.MainActivity;
import com.scc.votes.utils.AppNotifier;
import com.scc.votes.utils.ButtonLoadingHelper;
import com.scc.votes.utils.NetworkUtils;
import com.scc.votes.utils.SessionManager;

import java.util.List;

public class ProfileFragment extends Fragment {
    private SessionManager session;
    private ElectionRepository repo;
    private User user;

    private TextView tvSyncStatusSub, tvSyncDetail;
    private TextView tvProfileKpi1Label, tvProfileKpi1Value, tvProfileKpi2Label, tvProfileKpi2Value;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_profile, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        session = new SessionManager(requireContext());
        repo = new ElectionRepository(requireContext());
        user = session.getCurrentUser();

        TextView tvHeaderTitle = view.findViewById(R.id.tvProfileHeaderTitle);
        TextView tvHeaderRoleChip = view.findViewById(R.id.tvHeaderRoleChip);
        MaterialCardView cardAvatar = view.findViewById(R.id.cardProfileAvatar);
        TextView tvAvatar = view.findViewById(R.id.tvProfileAvatar);
        TextView tvName = view.findViewById(R.id.tvProfileName);
        TextView tvEmail = view.findViewById(R.id.tvProfileEmail);
        TextView tvRoleBadge = view.findViewById(R.id.tvProfileRoleBadge);
        TextView tvAuthBadge = view.findViewById(R.id.tvProfileAuthBadge);

        tvProfileKpi1Label = view.findViewById(R.id.tvProfileKpi1Label);
        tvProfileKpi1Value = view.findViewById(R.id.tvProfileKpi1Value);
        tvProfileKpi2Label = view.findViewById(R.id.tvProfileKpi2Label);
        tvProfileKpi2Value = view.findViewById(R.id.tvProfileKpi2Value);

        TextView tvSyncCardTitle = view.findViewById(R.id.tvSyncCardTitle);
        tvSyncStatusSub = view.findViewById(R.id.tvSyncStatusSub);
        tvSyncDetail = view.findViewById(R.id.tvSyncDetail);
        MaterialButton btnSyncNow = view.findViewById(R.id.btnSyncNow);

        LinearLayout cardRoleNotice = view.findViewById(R.id.cardRoleNotice);
        TextView tvRoleNoticeTitle = view.findViewById(R.id.tvRoleNoticeTitle);
        TextView tvRoleNoticeBody = view.findViewById(R.id.tvRoleNoticeBody);
        TextView tvPrivilegeValue = view.findViewById(R.id.tvPrivilegeValue);

        if (user != null) {
            tvAvatar.setText(user.getInitials());
            tvName.setText(user.fullName);
            tvEmail.setText(user.email);

            boolean isGoogle = "google".equalsIgnoreCase(user.authProvider);
            tvAuthBadge.setText(isGoogle ? "Google Account" : "SCC Email");

            if (user.isAdmin()) {
                tvHeaderTitle.setText("Admin Profile");
                tvHeaderRoleChip.setText("★ Admin");
                tvHeaderRoleChip.setBackgroundResource(R.drawable.bg_pill_gold);
                tvHeaderRoleChip.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_gold_dark));

                cardAvatar.setCardBackgroundColor(ContextCompat.getColor(requireContext(), R.color.scc_gold_tint));
                cardAvatar.setStrokeColor(ContextCompat.getColor(requireContext(), R.color.scc_gold));
                tvAvatar.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_gold_dark));

                tvRoleBadge.setText("★ Election Officer");
                tvRoleBadge.setBackgroundResource(R.drawable.bg_pill_gold);
                tvRoleBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_gold_dark));

                tvProfileKpi1Label.setText("ELECTIONS MANAGED");
                tvProfileKpi2Label.setText("TOTAL TURNOUT");

                cardRoleNotice.setBackgroundResource(R.drawable.bg_card_leading);
                tvRoleNoticeTitle.setText("Admin Compliance & Separation of Duties");
                tvRoleNoticeTitle.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_gold_dark));
                tvRoleNoticeBody.setText("Admin accounts manage elections, monitor tallies, and release official results. Voting is strictly disabled on Admin accounts to uphold election integrity.");

                tvPrivilegeValue.setText("Manage & Release Only");
                tvSyncCardTitle.setText("Election Data Sync");
                btnSyncNow.setText("Refresh");
            } else {
                tvHeaderTitle.setText("Student Voter Profile");
                tvHeaderRoleChip.setText("Voter");
                tvHeaderRoleChip.setBackgroundResource(R.drawable.bg_pill_mint);
                tvHeaderRoleChip.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_green));

                tvRoleBadge.setText(isGoogle ? "✓ Verified Google Voter" : "✓ Verified Student Voter");
                tvRoleBadge.setBackgroundResource(R.drawable.bg_pill_mint);
                tvRoleBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_green));

                tvProfileKpi1Label.setText("BALLOTS CAST");
                tvProfileKpi2Label.setText("PENDING VOTES");

                tvPrivilegeValue.setText("1 Vote / Position");
                tvSyncCardTitle.setText("Offline Vote Sync");
                btnSyncNow.setText("Sync Now");
            }
        }

        btnSyncNow.setOnClickListener(v -> {
            boolean isAdmin = user != null && user.isAdmin();
            String busyLabel = isAdmin ? "Refreshing..." : "Syncing...";
            tvSyncStatusSub.setText(busyLabel);
            ButtonLoadingHelper.start(btnSyncNow, busyLabel,
                    ContextCompat.getColor(requireContext(), R.color.scc_green));
            repo.syncPendingVotes((synced, remaining, message) -> {
                if (!isAdded()) return;
                ButtonLoadingHelper.finish(btnSyncNow, () -> {
                    if (!isAdded()) return;
                    if (synced && remaining == 0) {
                        AppNotifier.success(requireActivity(), isAdmin ? "Up to Date" : "Votes Synced", message);
                    } else if (!NetworkUtils.isOnline(requireContext())) {
                        AppNotifier.warning(requireActivity(), "You're Offline", message);
                    } else {
                        AppNotifier.info(requireActivity(), isAdmin ? "Election Data Sync" : "Offline Vote Sync", message);
                    }
                    refreshStatsAndSync();
                    if (requireActivity() instanceof MainActivity) {
                        ((MainActivity) requireActivity()).updateConnectionBanner(NetworkUtils.isOnline(requireContext()));
                    }
                });
            });
        });

        view.findViewById(R.id.btnSignOut).setOnClickListener(v -> {
            session.clearSession();
            Intent intent = new Intent(requireContext(), LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
        });

        refreshStatsAndSync();
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshStatsAndSync();
    }

    private void refreshStatsAndSync() {
        int pending = repo.getPendingVoteCount();
        String backendMode = repo.isCloudConfigured() ? "Supabase Cloud" : "Local SQLite Mode";

        if (user != null && user.isAdmin()) {
            List<Election> all = repo.getAllElections(true);
            int totalVoters = 0;
            for (Election e : all) totalVoters += e.totalVotes;
            tvProfileKpi1Value.setText(String.valueOf(all.size()));
            tvProfileKpi2Value.setText(String.valueOf(totalVoters));
        } else {
            int ballotsCast = user != null ? repo.getUserCastElectionCount(user.id) : 0;
            tvProfileKpi1Value.setText(String.valueOf(ballotsCast));
            tvProfileKpi2Value.setText(String.valueOf(pending));
        }

        boolean isAdmin = user != null && user.isAdmin();
        if (pending == 0) {
            tvSyncStatusSub.setText(isAdmin ? "Up to date" : "All votes synced");
            tvSyncStatusSub.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_green));
            tvSyncDetail.setText(isAdmin
                    ? "Tap Refresh to load the latest elections and voter turnout."
                    : "Voted offline? Tap Sync Now when online so your vote counts.");
        } else {
            tvSyncStatusSub.setText(pending + " vote(s) saved offline");
            tvSyncStatusSub.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_gold_dark));
            tvSyncDetail.setText("Tap Sync Now when online so your offline votes count.");
        }
    }
}
