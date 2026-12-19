package com.scc.votes.ui.ballot;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.tabs.TabLayout;
import com.scc.votes.R;
import com.scc.votes.data.repository.ElectionRepository;
import com.scc.votes.model.Candidate;
import com.scc.votes.model.Election;
import com.scc.votes.model.PositionCategory;
import com.scc.votes.model.User;
import com.scc.votes.ui.main.MainActivity;
import com.scc.votes.utils.CandidatePhotoHelper;
import com.scc.votes.utils.NetworkUtils;
import com.scc.votes.utils.SessionManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class BallotFragment extends Fragment {
    private ElectionRepository repo;
    private User currentUser;
    private List<Election> liveElections = new ArrayList<>();
    private Election activeElection;

    private TextView tvSyncBadge, tvHeaderAvatar, tvElectionTitle, tvElectionStatus;
    private TextView tvProgressLabel, tvProgressPct, tvActiveCategoryTitle, tvActiveCategoryHint, tvActiveCategoryState;
    private ProgressBar progressBallot;
    private TabLayout tabLayoutCategories;
    private HorizontalScrollView scrollElectionChips;
    private LinearLayout containerBallotElectionChips, containerCandidateGrid, cardAlreadyVoted, bottomSubmitBar;
    private MaterialButton btnPrevCategory, btnNextCategory, btnReviewSubmit;

    // categoryId -> candidateId
    private final Map<String, String> selectedMap = new LinkedHashMap<>();
    private int activeTabIndex = 0;
    private boolean alreadyVoted = false;
    private boolean updatingTabs = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_ballot, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        repo = new ElectionRepository(requireContext());
        currentUser = new SessionManager(requireContext()).getCurrentUser();

        tvSyncBadge = view.findViewById(R.id.tvSyncBadge);
        tvHeaderAvatar = view.findViewById(R.id.tvHeaderAvatar);
        tvElectionTitle = view.findViewById(R.id.tvElectionTitle);
        tvElectionStatus = view.findViewById(R.id.tvElectionStatus);
        tvProgressLabel = view.findViewById(R.id.tvProgressLabel);
        tvProgressPct = view.findViewById(R.id.tvProgressPct);
        tvActiveCategoryTitle = view.findViewById(R.id.tvActiveCategoryTitle);
        tvActiveCategoryHint = view.findViewById(R.id.tvActiveCategoryHint);
        tvActiveCategoryState = view.findViewById(R.id.tvActiveCategoryState);
        progressBallot = view.findViewById(R.id.progressBallot);
        tabLayoutCategories = view.findViewById(R.id.tabLayoutCategories);
        scrollElectionChips = view.findViewById(R.id.scrollElectionChips);
        containerBallotElectionChips = view.findViewById(R.id.containerBallotElectionChips);
        containerCandidateGrid = view.findViewById(R.id.containerCandidateGrid);
        cardAlreadyVoted = view.findViewById(R.id.cardAlreadyVoted);
        bottomSubmitBar = view.findViewById(R.id.bottomSubmitBar);
        btnPrevCategory = view.findViewById(R.id.btnPrevCategory);
        btnNextCategory = view.findViewById(R.id.btnNextCategory);
        btnReviewSubmit = view.findViewById(R.id.btnReviewSubmit);

        if (currentUser != null) {
            tvHeaderAvatar.setText(currentUser.getInitials());
        }

        tabLayoutCategories.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                if (updatingTabs) return;
                activeTabIndex = tab.getPosition();
                renderActiveCategoryGrid();
            }
            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });

        btnPrevCategory.setOnClickListener(v -> {
            if (activeTabIndex > 0) {
                activeTabIndex--;
                selectTabSafely(activeTabIndex);
                renderActiveCategoryGrid();
            }
        });

        btnNextCategory.setOnClickListener(v -> {
            if (activeElection != null && activeTabIndex < activeElection.categories.size() - 1) {
                activeTabIndex++;
                selectTabSafely(activeTabIndex);
                renderActiveCategoryGrid();
            }
        });

        view.findViewById(R.id.btnViewResultsShortcut).setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity && activeElection != null) {
                ((MainActivity) getActivity()).openResultsTab(activeElection.id);
            }
        });

        btnReviewSubmit.setOnClickListener(v -> openReviewScreen());
    }

    @Override
    public void onResume() {
        super.onResume();
        loadBallot();
        if (repo.isCloudConfigured()) {
            repo.syncPendingVotes((synced, remaining, msg) -> {
                if (isAdded() && synced) {
                    loadBallot();
                }
            });
        }
    }

    private void loadBallot() {
        updateSyncBadge();
        List<Election> allPublic = repo.getAllElections(false);
        liveElections.clear();
        for (Election e : allPublic) {
            if (e.isLive()) liveElections.add(e);
        }
        if (liveElections.isEmpty() && !allPublic.isEmpty()) {
            liveElections.add(allPublic.get(0));
        }

        if (liveElections.isEmpty()) {
            tvElectionTitle.setText("No Active Elections");
            tvElectionStatus.setText("Standby");
            tabLayoutCategories.removeAllTabs();
            containerCandidateGrid.removeAllViews();
            bottomSubmitBar.setVisibility(View.GONE);
            scrollElectionChips.setVisibility(View.GONE);
            return;
        }

        // Preserve previously selected election if still present
        if (activeElection != null) {
            Election matched = null;
            for (Election e : liveElections) {
                if (e.id.equals(activeElection.id)) {
                    matched = e;
                    break;
                }
            }
            activeElection = matched != null ? matched : liveElections.get(0);
        } else {
            activeElection = liveElections.get(0);
        }

        renderElectionSwitcher();
        tvElectionTitle.setText(activeElection.title);
        tvElectionStatus.setText(activeElection.isLive() ? "Live • Locked" : "Closed");

        Map<String, String> existingVotes = currentUser != null
                ? repo.getUserVotes(activeElection.id, currentUser.id)
                : new HashMap<>();

        alreadyVoted = !existingVotes.isEmpty();
        if (alreadyVoted) {
            selectedMap.clear();
            selectedMap.putAll(existingVotes);
        }

        boolean isAdmin = currentUser != null && currentUser.isAdmin();
        boolean canVote = activeElection.isLive() && !alreadyVoted && !isAdmin;
        cardAlreadyVoted.setVisibility(alreadyVoted ? View.VISIBLE : View.GONE);
        bottomSubmitBar.setVisibility(canVote ? View.VISIBLE : View.GONE);

        if (activeTabIndex >= activeElection.categories.size()) {
            activeTabIndex = 0;
        }

        rebuildCategoryTabs();
        renderActiveCategoryGrid();
    }

    private void renderElectionSwitcher() {
        if (liveElections.size() <= 1) {
            scrollElectionChips.setVisibility(View.GONE);
            return;
        }
        scrollElectionChips.setVisibility(View.VISIBLE);
        containerBallotElectionChips.removeAllViews();
        float dp = getResources().getDisplayMetrics().density;
        for (Election e : liveElections) {
            boolean selected = e.id.equals(activeElection.id);
            TextView chip = new TextView(requireContext());
            chip.setText(e.title);
            chip.setTextSize(11f);
            chip.setTypeface(null, Typeface.BOLD);
            chip.setPadding((int) (10 * dp), (int) (5 * dp), (int) (10 * dp), (int) (5 * dp));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd((int) (8 * dp));
            chip.setLayoutParams(lp);
            if (selected) {
                chip.setBackgroundResource(R.drawable.bg_pill_mint);
                chip.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_green));
            } else {
                chip.setBackgroundResource(R.drawable.bg_pill_gray);
                chip.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
            }
            chip.setOnClickListener(v -> {
                activeElection = e;
                activeTabIndex = 0;
                selectedMap.clear();
                loadBallot();
            });
            containerBallotElectionChips.addView(chip);
        }
    }

    private void rebuildCategoryTabs() {
        updatingTabs = true;
        tabLayoutCategories.removeAllTabs();
        for (PositionCategory cat : activeElection.categories) {
            boolean done = selectedMap.containsKey(cat.id);
            TabLayout.Tab tab = tabLayoutCategories.newTab();
            tab.setText(done ? cat.name + " ✓" : cat.name);
            tabLayoutCategories.addTab(tab);
        }
        selectTabSafely(activeTabIndex);
        updatingTabs = false;
    }

    private void selectTabSafely(int index) {
        TabLayout.Tab tab = tabLayoutCategories.getTabAt(index);
        if (tab != null && !tab.isSelected()) {
            updatingTabs = true;
            tab.select();
            updatingTabs = false;
        }
    }

    private void updateProgressHeader() {
        int total = activeElection.categories.size();
        int done = selectedMap.size();
        int pct = total > 0 ? (done * 100) / total : 0;

        tvProgressLabel.setText(done + " of " + total + " positions completed");
        tvProgressPct.setText(pct + "%");
        progressBallot.setProgress(pct);
        btnReviewSubmit.setText("Review (" + done + "/" + total + ")");

        // Update tab checkmarks without resetting scroll
        for (int i = 0; i < total; i++) {
            PositionCategory cat = activeElection.categories.get(i);
            TabLayout.Tab t = tabLayoutCategories.getTabAt(i);
            if (t != null) {
                t.setText(selectedMap.containsKey(cat.id) ? cat.name + " ✓" : cat.name);
            }
        }

        btnPrevCategory.setEnabled(activeTabIndex > 0);
        btnPrevCategory.setAlpha(activeTabIndex > 0 ? 1f : 0.4f);
        boolean hasNext = activeTabIndex < total - 1;
        btnNextCategory.setEnabled(hasNext);
        btnNextCategory.setAlpha(hasNext ? 1f : 0.4f);
    }

    private void renderActiveCategoryGrid() {
        containerCandidateGrid.removeAllViews();
        if (activeElection == null || activeElection.categories.isEmpty()) return;

        updateProgressHeader();

        PositionCategory cat = activeElection.categories.get(activeTabIndex);
        boolean isCatSelected = selectedMap.containsKey(cat.id);
        boolean canVote = activeElection.isLive() && !alreadyVoted
                && (currentUser == null || !currentUser.isAdmin());

        tvActiveCategoryTitle.setText(cat.name);
        tvActiveCategoryHint.setText(cat.candidates.size() + " official candidates • Select 1");
        if (isCatSelected) {
            tvActiveCategoryState.setText("Selected ✓");
            tvActiveCategoryState.setBackgroundResource(R.drawable.bg_pill_mint);
            tvActiveCategoryState.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_green));
        } else {
            tvActiveCategoryState.setText("Choose 1");
            tvActiveCategoryState.setBackgroundResource(R.drawable.bg_pill_gray);
            tvActiveCategoryState.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
        }

        float dp = getResources().getDisplayMetrics().density;
        int gap = (int) (10 * dp);

        // Render candidates in a sleek 2-column Grid using Flex rows
        List<Candidate> cands = cat.candidates;
        for (int i = 0; i < cands.size(); i += 2) {
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = gap;
            row.setLayoutParams(rowLp);

            View leftCard = buildCandidateGridCard(cat, cands.get(i), canVote);
            LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            leftLp.setMarginEnd(gap / 2);
            leftCard.setLayoutParams(leftLp);
            row.addView(leftCard);

            if (i + 1 < cands.size()) {
                View rightCard = buildCandidateGridCard(cat, cands.get(i + 1), canVote);
                LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                rightLp.setMarginStart(gap / 2);
                rightCard.setLayoutParams(rightLp);
                row.addView(rightCard);
            } else {
                // Invisible spacer so odd last card keeps exact 50% grid width
                View spacer = new View(requireContext());
                LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(0, 1, 1f);
                spLp.setMarginStart(gap / 2);
                spacer.setLayoutParams(spLp);
                row.addView(spacer);
            }

            containerCandidateGrid.addView(row);
        }
    }

    private View buildCandidateGridCard(PositionCategory cat, Candidate cand, boolean canVote) {
        View card = LayoutInflater.from(requireContext())
                .inflate(R.layout.item_candidate_grid_card, containerCandidateGrid, false);

        boolean isSelected = cand.id.equals(selectedMap.get(cat.id));

        LinearLayout root = card.findViewById(R.id.cardCandidateRoot);
        MaterialCardView photoFrame = card.findViewById(R.id.cardPhotoFrame);
        TextView tvInitials = card.findViewById(R.id.tvGridInitials);
        ImageView ivPhoto = card.findViewById(R.id.ivGridPhoto);
        TextView tvName = card.findViewById(R.id.tvGridName);
        TextView tvParty = card.findViewById(R.id.tvGridParty);
        TextView tvSelectPill = card.findViewById(R.id.tvGridSelectPill);

        tvName.setText(cand.fullName);
        tvParty.setText(cand.partyTagline);

        CandidatePhotoHelper.bindAvatar(requireContext(), cand.photoUrl, cand.getInitials(), ivPhoto, tvInitials);

        if (isSelected) {
            root.setBackgroundResource(R.drawable.bg_card_selected);
            photoFrame.setStrokeColor(ContextCompat.getColor(requireContext(), R.color.scc_green));
            photoFrame.setCardBackgroundColor(ContextCompat.getColor(requireContext(), R.color.scc_green));
            tvInitials.setTextColor(ContextCompat.getColor(requireContext(), R.color.white));
            tvSelectPill.setText("✓ Selected");
            tvSelectPill.setBackgroundResource(R.drawable.bg_pill_green);
            tvSelectPill.setTextColor(ContextCompat.getColor(requireContext(), R.color.white));
        } else {
            root.setBackgroundResource(R.drawable.bg_card_default);
            photoFrame.setStrokeColor(ContextCompat.getColor(requireContext(), R.color.border_subtle));
            photoFrame.setCardBackgroundColor(ContextCompat.getColor(requireContext(), R.color.badge_gray_bg));
            tvInitials.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));
            tvSelectPill.setText(canVote ? "Tap to Vote" : "Candidate");
            tvSelectPill.setBackgroundResource(R.drawable.bg_pill_gray);
            tvSelectPill.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
        }

        if (canVote) {
            root.setOnClickListener(v -> {
                selectedMap.put(cat.id, cand.id);
                renderActiveCategoryGrid();
            });
        }
        return card;
    }

    private void updateSyncBadge() {
        int pending = repo.getPendingVoteCount();
        boolean online = NetworkUtils.isOnline(requireContext());
        if (pending > 0) {
            tvSyncBadge.setText("• " + pending + " Pending");
            tvSyncBadge.setBackgroundResource(R.drawable.bg_pill_gold);
            tvSyncBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_gold_dark));
        } else if (!online) {
            tvSyncBadge.setText("• Offline");
            tvSyncBadge.setBackgroundResource(R.drawable.bg_pill_gray);
            tvSyncBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
        } else {
            tvSyncBadge.setText("• Online");
            tvSyncBadge.setBackgroundResource(R.drawable.bg_pill_mint);
            tvSyncBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_green));
        }
    }

    private void openReviewScreen() {
        if (activeElection == null) return;
        if (selectedMap.isEmpty()) {
            Toast.makeText(requireContext(), "Please select at least one candidate first.", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(requireContext(), ReviewBallotActivity.class);
        intent.putExtra(ReviewBallotActivity.EXTRA_ELECTION_ID, activeElection.id);
        intent.putExtra(ReviewBallotActivity.EXTRA_SELECTIONS, new HashMap<>(selectedMap));
        startActivity(intent);
    }
}
