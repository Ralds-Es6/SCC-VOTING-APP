package com.scc.votes.ui.results;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.tabs.TabLayout;
import com.scc.votes.R;
import com.scc.votes.data.repository.ElectionRepository;
import com.scc.votes.model.Candidate;
import com.scc.votes.model.Election;
import com.scc.votes.model.PositionCategory;
import com.scc.votes.model.User;
import com.scc.votes.utils.CandidatePhotoHelper;
import com.scc.votes.utils.SessionManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ResultsFragment extends Fragment {
    private static final String ARG_ELECTION_ID = "arg_election_id";

    private ElectionRepository repo;
    private User currentUser;
    private TextView tvResultsTopTitle, tvResultsLiveBadge;
    private LinearLayout containerElectionSwitcher, containerSections;
    private TabLayout tabLayoutCategories;
    private SwipeRefreshLayout swipeResults;

    private List<Election> availableElections = new ArrayList<>();
    private Election currentElection;
    private String selectedElectionId = null;
    private String selectedCategoryFilter = null; // null = All Positions
    private boolean updatingTabs = false;

    public static ResultsFragment newInstance(String electionId) {
        ResultsFragment frag = new ResultsFragment();
        Bundle args = new Bundle();
        args.putString(ARG_ELECTION_ID, electionId);
        frag.setArguments(args);
        return frag;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_results, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        repo = new ElectionRepository(requireContext());
        currentUser = new SessionManager(requireContext()).getCurrentUser();

        tvResultsTopTitle = view.findViewById(R.id.tvResultsTopTitle);
        tvResultsLiveBadge = view.findViewById(R.id.tvResultsLiveBadge);
        containerElectionSwitcher = view.findViewById(R.id.containerElectionSwitcher);
        tabLayoutCategories = view.findViewById(R.id.tabLayoutResultsCategories);
        containerSections = view.findViewById(R.id.containerResultsSections);
        swipeResults = view.findViewById(R.id.swipeResults);

        if (getArguments() != null) {
            selectedElectionId = getArguments().getString(ARG_ELECTION_ID);
        }

        if (currentUser != null && currentUser.isAdmin()) {
            tvResultsTopTitle.setText("Official Tallies");
        }

        tabLayoutCategories.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                if (updatingTabs) return;
                selectedCategoryFilter = tab.getTag() != null ? tab.getTag().toString() : null;
                renderResultsSections();
            }
            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });

        swipeResults.setColorSchemeResources(R.color.scc_green, R.color.scc_gold);
        swipeResults.setOnRefreshListener(() -> repo.syncPendingVotes((synced, rem, msg) -> {
            swipeResults.setRefreshing(false);
            loadResults();
        }));
    }

    @Override
    public void onResume() {
        super.onResume();
        loadResults();
        if (repo.isCloudConfigured()) {
            repo.syncPendingVotes((synced, rem, msg) -> {
                if (isAdded() && synced) {
                    loadResults();
                }
            });
        }
    }

    private void loadResults() {
        availableElections = repo.getAllElections(false);
        if (availableElections.isEmpty()) {
            containerElectionSwitcher.removeAllViews();
            tabLayoutCategories.removeAllTabs();
            containerSections.removeAllViews();
            return;
        }

        currentElection = null;
        if (selectedElectionId != null) {
            for (Election e : availableElections) {
                if (e.id.equals(selectedElectionId)) {
                    currentElection = e;
                    break;
                }
            }
        }
        if (currentElection == null) {
            currentElection = availableElections.get(0);
            selectedElectionId = currentElection.id;
        }

        renderElectionSwitcher();

        boolean isAdmin = currentUser != null && currentUser.isAdmin();
        boolean canViewTallies = isAdmin || currentElection.resultsReleased;

        if (!canViewTallies) {
            tvResultsLiveBadge.setText("Results Sealed");
            tvResultsLiveBadge.setBackgroundResource(R.drawable.bg_pill_gold);
            tvResultsLiveBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_gold_dark));
            tabLayoutCategories.setVisibility(View.GONE);
            renderSealedNoticeForVoter();
            return;
        }

        tabLayoutCategories.setVisibility(View.VISIBLE);
        if (currentElection.resultsReleased) {
            tvResultsLiveBadge.setText("Official Released ✓");
            tvResultsLiveBadge.setBackgroundResource(R.drawable.bg_pill_mint);
            tvResultsLiveBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_green));
        } else {
            tvResultsLiveBadge.setText("Admin Tally • Sealed");
            tvResultsLiveBadge.setBackgroundResource(R.drawable.bg_pill_gold);
            tvResultsLiveBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_gold_dark));
        }

        rebuildCategoryTabs();
        renderResultsSections();
    }

    private void renderElectionSwitcher() {
        containerElectionSwitcher.removeAllViews();
        float dp = getResources().getDisplayMetrics().density;
        for (Election e : availableElections) {
            boolean active = e.id.equals(selectedElectionId);
            TextView pill = new TextView(requireContext());
            String suffix = e.resultsReleased ? " ✓" : " (Sealed)";
            pill.setText(e.title + suffix);
            pill.setTextSize(11f);
            pill.setTypeface(null, Typeface.BOLD);
            pill.setPadding((int) (11 * dp), (int) (6 * dp), (int) (11 * dp), (int) (6 * dp));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd((int) (8 * dp));
            pill.setLayoutParams(lp);

            if (active) {
                pill.setBackgroundResource(R.drawable.bg_pill_green);
                pill.setTextColor(ContextCompat.getColor(requireContext(), R.color.white));
            } else {
                pill.setBackgroundResource(R.drawable.bg_pill_gray);
                pill.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
            }

            pill.setOnClickListener(v -> {
                selectedElectionId = e.id;
                selectedCategoryFilter = null;
                loadResults();
            });
            containerElectionSwitcher.addView(pill);
        }
    }

    private void rebuildCategoryTabs() {
        updatingTabs = true;
        tabLayoutCategories.removeAllTabs();
        tabLayoutCategories.addTab(tabLayoutCategories.newTab().setText("All").setTag(null));
        for (PositionCategory cat : currentElection.categories) {
            tabLayoutCategories.addTab(tabLayoutCategories.newTab().setText(cat.name).setTag(cat.id));
        }
        // Restore selected tab
        int selIdx = 0;
        if (selectedCategoryFilter != null) {
            for (int i = 0; i < currentElection.categories.size(); i++) {
                if (currentElection.categories.get(i).id.equals(selectedCategoryFilter)) {
                    selIdx = i + 1;
                    break;
                }
            }
        }
        TabLayout.Tab t = tabLayoutCategories.getTabAt(selIdx);
        if (t != null) t.select();
        updatingTabs = false;
    }

    private void renderSealedNoticeForVoter() {
        containerSections.removeAllViews();
        float dp = getResources().getDisplayMetrics().density;

        LinearLayout card = new LinearLayout(requireContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setBackgroundResource(R.drawable.bg_card_leading);
        int pad = (int) (22 * dp);
        card.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = (int) (12 * dp);
        card.setLayoutParams(lp);

        ImageView ivLock = new ImageView(requireContext());
        ivLock.setImageResource(R.drawable.ic_lock);
        int iconSize = (int) (44 * dp);
        ivLock.setLayoutParams(new LinearLayout.LayoutParams(iconSize, iconSize));

        TextView tvTitle = new TextView(requireContext());
        tvTitle.setText("Official Results Are Sealed");
        tvTitle.setTextSize(18f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_gold_dark));
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = (int) (12 * dp);
        tvTitle.setLayoutParams(tLp);

        TextView tvDesc = new TextView(requireContext());
        tvDesc.setText("To maintain strict election integrity, live vote tallies for \""
                + currentElection.title
                + "\" are hidden from voters.\n\nFinal official results and winners will unlock here once the SCC Election Admin closes voting and officially releases the tally.");
        tvDesc.setTextSize(13f);
        tvDesc.setGravity(Gravity.CENTER);
        tvDesc.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.topMargin = (int) (8 * dp);
        tvDesc.setLayoutParams(dLp);

        TextView tvHint = new TextView(requireContext());
        tvHint.setText("Tip: Select a completed election above (marked ✓) to view released official results.");
        tvHint.setTextSize(12f);
        tvHint.setTypeface(null, Typeface.BOLD);
        tvHint.setGravity(Gravity.CENTER);
        tvHint.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_green));
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hLp.topMargin = (int) (14 * dp);
        tvHint.setLayoutParams(hLp);

        card.addView(ivLock);
        card.addView(tvTitle);
        card.addView(tvDesc);
        card.addView(tvHint);
        containerSections.addView(card);
    }

    private String formatVotes(int count) {
        return count == 1 ? "1 vote" : count + " votes";
    }

    private void renderResultsSections() {
        containerSections.removeAllViews();
        float dp = getResources().getDisplayMetrics().density;

        for (PositionCategory cat : currentElection.categories) {
            if (selectedCategoryFilter != null && !selectedCategoryFilter.equals(cat.id)) {
                continue;
            }

            // Distinct Elevated Block per Position Category
            MaterialCardView categoryBlock = new MaterialCardView(requireContext());
            categoryBlock.setRadius(16 * dp);
            categoryBlock.setCardElevation(2 * dp);
            categoryBlock.setStrokeWidth((int) (1.2f * dp));
            categoryBlock.setStrokeColor(ContextCompat.getColor(requireContext(), R.color.scc_mint_border));
            categoryBlock.setCardBackgroundColor(ContextCompat.getColor(requireContext(), R.color.surface_white));
            LinearLayout.LayoutParams blockLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blockLp.topMargin = (int) (4 * dp);
            blockLp.bottomMargin = (int) (16 * dp);
            categoryBlock.setLayoutParams(blockLp);

            LinearLayout blockContent = new LinearLayout(requireContext());
            blockContent.setOrientation(LinearLayout.VERTICAL);

            // Distinct Full-Width Mint Header Strip for the Category Block
            LinearLayout headerRow = new LinearLayout(requireContext());
            headerRow.setOrientation(LinearLayout.HORIZONTAL);
            headerRow.setGravity(Gravity.CENTER_VERTICAL);
            headerRow.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.scc_mint));
            headerRow.setPadding((int) (14 * dp), (int) (11 * dp), (int) (14 * dp), (int) (11 * dp));

            TextView tvHeader = new TextView(requireContext());
            tvHeader.setText(cat.name.toUpperCase());
            tvHeader.setTextSize(13f);
            tvHeader.setLetterSpacing(0.06f);
            tvHeader.setTypeface(null, Typeface.BOLD);
            tvHeader.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_green));
            tvHeader.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvVotesPill = new TextView(requireContext());
            tvVotesPill.setText(formatVotes(cat.totalVotes));
            tvVotesPill.setTextSize(11f);
            tvVotesPill.setTypeface(null, Typeface.BOLD);
            tvVotesPill.setBackgroundResource(R.drawable.bg_card_default);
            tvVotesPill.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_green));
            tvVotesPill.setPadding((int) (10 * dp), (int) (3 * dp), (int) (10 * dp), (int) (3 * dp));

            headerRow.addView(tvHeader);
            headerRow.addView(tvVotesPill);
            blockContent.addView(headerRow);

            // Candidates List Container inside the Category Block
            LinearLayout candidatesWrap = new LinearLayout(requireContext());
            candidatesWrap.setOrientation(LinearLayout.VERTICAL);
            int wrapPad = (int) (12 * dp);
            candidatesWrap.setPadding(wrapPad, wrapPad, wrapPad, wrapPad);

            List<Candidate> sorted = new ArrayList<>(cat.candidates);
            Collections.sort(sorted, (a, b) -> Integer.compare(b.voteCount, a.voteCount));

            int rank = 1;
            for (int i = 0; i < sorted.size(); i++) {
                Candidate cand = sorted.get(i);
                boolean isLeading = (rank == 1 && cand.voteCount > 0);
                int pct = cat.totalVotes > 0 ? Math.round((cand.voteCount * 100f) / cat.totalVotes) : 0;

                if (i > 0 && !isLeading) {
                    View divider = new View(requireContext());
                    divider.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.border_subtle));
                    LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, (int) (1 * dp));
                    divLp.topMargin = (int) (6 * dp);
                    divLp.bottomMargin = (int) (10 * dp);
                    divider.setLayoutParams(divLp);
                    candidatesWrap.addView(divider);
                }

                LinearLayout card = new LinearLayout(requireContext());
                card.setOrientation(LinearLayout.VERTICAL);
                if (isLeading) {
                    card.setBackgroundResource(R.drawable.bg_card_leading);
                    int pad = (int) (12 * dp);
                    card.setPadding(pad, pad, pad, pad);
                } else {
                    card.setPadding((int) (4 * dp), (int) (2 * dp), (int) (4 * dp), (int) (4 * dp));
                }
                LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (isLeading && i < sorted.size() - 1) {
                    cardLp.bottomMargin = (int) (6 * dp);
                }
                card.setLayoutParams(cardLp);

                // Flex Row: Circular Identity Photo + Name/Party + Rank/Stats
                LinearLayout topRow = new LinearLayout(requireContext());
                topRow.setOrientation(LinearLayout.HORIZONTAL);
                topRow.setGravity(Gravity.CENTER_VERTICAL);

                int avSize = (int) (42 * dp);
                MaterialCardView avatarCard = new MaterialCardView(requireContext());
                avatarCard.setRadius(avSize / 2f);
                avatarCard.setCardElevation(0f);
                avatarCard.setStrokeWidth((int) (1.5f * dp));
                avatarCard.setStrokeColor(ContextCompat.getColor(requireContext(),
                        isLeading ? R.color.scc_gold : R.color.border_subtle));
                avatarCard.setCardBackgroundColor(ContextCompat.getColor(requireContext(),
                        isLeading ? R.color.white : R.color.badge_gray_bg));
                LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(avSize, avSize);
                avLp.setMarginEnd((int) (10 * dp));
                avatarCard.setLayoutParams(avLp);

                FrameLayout avFrame = new FrameLayout(requireContext());
                avFrame.setLayoutParams(new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

                TextView tvInit = new TextView(requireContext());
                tvInit.setLayoutParams(new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                tvInit.setGravity(Gravity.CENTER);
                tvInit.setTextSize(13f);
                tvInit.setTypeface(null, Typeface.BOLD);
                tvInit.setTextColor(ContextCompat.getColor(requireContext(),
                        isLeading ? R.color.scc_gold_dark : R.color.text_primary));

                ImageView ivPhoto = new ImageView(requireContext());
                ivPhoto.setLayoutParams(new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                ivPhoto.setScaleType(ImageView.ScaleType.CENTER_CROP);

                CandidatePhotoHelper.bindAvatar(requireContext(), cand.photoUrl, cand.getInitials(), ivPhoto, tvInit);
                avFrame.addView(tvInit);
                avFrame.addView(ivPhoto);
                avatarCard.addView(avFrame);

                LinearLayout infoCol = new LinearLayout(requireContext());
                infoCol.setOrientation(LinearLayout.VERTICAL);
                infoCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView tvName = new TextView(requireContext());
                tvName.setText(String.format("%02d  %s", rank, cand.fullName));
                tvName.setTextSize(15f);
                tvName.setTypeface(null, Typeface.BOLD);
                tvName.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));

                TextView tvParty = new TextView(requireContext());
                tvParty.setText(cand.partyTagline);
                tvParty.setTextSize(12f);
                tvParty.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));

                infoCol.addView(tvName);
                infoCol.addView(tvParty);

                LinearLayout statsCol = new LinearLayout(requireContext());
                statsCol.setOrientation(LinearLayout.VERTICAL);
                statsCol.setGravity(Gravity.END);

                TextView tvPct = new TextView(requireContext());
                tvPct.setText(pct + "%");
                tvPct.setTextSize(16f);
                tvPct.setTypeface(null, Typeface.BOLD);
                tvPct.setTextColor(ContextCompat.getColor(requireContext(),
                        isLeading ? R.color.scc_gold_dark : R.color.text_primary));

                TextView tvCount = new TextView(requireContext());
                tvCount.setText(formatVotes(cand.voteCount));
                tvCount.setTextSize(11f);
                tvCount.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));

                statsCol.addView(tvPct);
                statsCol.addView(tvCount);

                topRow.addView(avatarCard);
                topRow.addView(infoCol);
                topRow.addView(statsCol);

                if (isLeading) {
                    TextView tvLead = new TextView(requireContext());
                    tvLead.setText(currentElection.resultsReleased ? "★ Official Winner" : "★ Leading");
                    tvLead.setTextSize(11f);
                    tvLead.setTypeface(null, Typeface.BOLD);
                    tvLead.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_gold_dark));
                    LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    lLp.topMargin = (int) (6 * dp);
                    tvLead.setLayoutParams(lLp);
                    card.addView(topRow);
                    card.addView(tvLead);
                } else {
                    card.addView(topRow);
                }

                ProgressBar bar = new ProgressBar(requireContext(), null, android.R.attr.progressBarStyleHorizontal);
                bar.setMax(100);
                bar.setProgress(pct);
                bar.setProgressTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(),
                        isLeading ? R.color.scc_gold : R.color.scc_green)));
                bar.setProgressBackgroundTintList(ColorStateList.valueOf(
                        ContextCompat.getColor(requireContext(), R.color.border_subtle)));
                LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, (int) (6 * dp));
                barLp.topMargin = (int) (8 * dp);
                bar.setLayoutParams(barLp);

                card.addView(bar);
                candidatesWrap.addView(card);
                rank++;
            }

            blockContent.addView(candidatesWrap);
            categoryBlock.addView(blockContent);
            containerSections.addView(categoryBlock);
        }
    }
}
