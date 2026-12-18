package com.scc.votes.ui.admin;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.tabs.TabLayout;
import com.scc.votes.R;
import com.scc.votes.data.repository.ElectionRepository;
import com.scc.votes.model.Election;
import com.scc.votes.ui.main.MainActivity;

import java.util.List;

public class AdminDashboardFragment extends Fragment {
    private ElectionRepository repo;
    private TextView tvKpiLive, tvKpiDrafts, tvKpiTotal, tvKpiVoters;
    private TabLayout tabLayoutStatus;
    private SwipeRefreshLayout swipeAdmin;
    private LinearLayout containerElections;
    private String activeFilter = "all"; // all, draft, live, closed

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_admin_dashboard, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        repo = new ElectionRepository(requireContext());

        tvKpiLive = view.findViewById(R.id.tvKpiLive);
        tvKpiDrafts = view.findViewById(R.id.tvKpiDrafts);
        tvKpiTotal = view.findViewById(R.id.tvKpiTotal);
        tvKpiVoters = view.findViewById(R.id.tvKpiVoters);
        tabLayoutStatus = view.findViewById(R.id.tabLayoutAdminStatus);
        swipeAdmin = view.findViewById(R.id.swipeAdmin);
        containerElections = view.findViewById(R.id.containerAdminElections);

        swipeAdmin.setColorSchemeResources(R.color.scc_green, R.color.scc_gold);
        swipeAdmin.setOnRefreshListener(() -> repo.syncPendingVotes((synced, rem, msg) -> {
            if (!isAdded()) return;
            swipeAdmin.setRefreshing(false);
            renderElections();
            Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show();
        }));

        tabLayoutStatus.addTab(tabLayoutStatus.newTab().setText("All").setTag("all"));
        tabLayoutStatus.addTab(tabLayoutStatus.newTab().setText("Drafts").setTag(Election.STATUS_DRAFT));
        tabLayoutStatus.addTab(tabLayoutStatus.newTab().setText("Live").setTag(Election.STATUS_LIVE));
        tabLayoutStatus.addTab(tabLayoutStatus.newTab().setText("Closed").setTag(Election.STATUS_CLOSED));

        tabLayoutStatus.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                activeFilter = tab.getTag() != null ? tab.getTag().toString() : "all";
                renderElections();
            }
            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });

        view.findViewById(R.id.fabNewElection).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), EditDraftActivity.class)));
    }

    @Override
    public void onResume() {
        super.onResume();
        renderElections();
        if (repo.isCloudConfigured()) {
            repo.syncPendingVotes((synced, rem, msg) -> {
                if (isAdded() && synced) {
                    renderElections();
                }
            });
        }
    }

    private void renderElections() {
        containerElections.removeAllViews();
        List<Election> all = repo.getAllElections(true);
        float dp = getResources().getDisplayMetrics().density;

        int liveCount = 0, draftCount = 0, totalVoters = 0;
        for (Election e : all) {
            if (e.isLive()) liveCount++;
            if (e.isDraft()) draftCount++;
            totalVoters += e.totalVotes;
        }
        tvKpiLive.setText(String.valueOf(liveCount));
        tvKpiDrafts.setText(String.valueOf(draftCount));
        tvKpiTotal.setText(String.valueOf(all.size()));
        tvKpiVoters.setText(String.valueOf(totalVoters));

        int shown = 0;
        for (Election e : all) {
            if (!"all".equals(activeFilter) && !activeFilter.equalsIgnoreCase(e.status)) {
                continue;
            }
            shown++;

            LinearLayout card = new LinearLayout(requireContext());
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_card_default);
            int pad = (int) (14 * dp);
            card.setPadding(pad, pad, pad, pad);
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cardLp.bottomMargin = (int) (12 * dp);
            card.setLayoutParams(cardLp);

            // Header Flex Row: Title + Status Pill
            LinearLayout header = new LinearLayout(requireContext());
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);

            TextView tvTitle = new TextView(requireContext());
            tvTitle.setText(e.title);
            tvTitle.setTextSize(16f);
            tvTitle.setTypeface(null, Typeface.BOLD);
            tvTitle.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));
            tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvStatus = new TextView(requireContext());
            tvStatus.setTextSize(11f);
            tvStatus.setTypeface(null, Typeface.BOLD);
            tvStatus.setPadding((int) (9 * dp), (int) (3 * dp), (int) (9 * dp), (int) (3 * dp));
            if (e.isDraft()) {
                tvStatus.setText("Draft");
                tvStatus.setBackgroundResource(R.drawable.bg_pill_gray);
                tvStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
            } else if (e.isLive()) {
                tvStatus.setText("• Live");
                tvStatus.setBackgroundResource(R.drawable.bg_pill_mint);
                tvStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_green));
            } else {
                tvStatus.setText("Closed");
                tvStatus.setBackgroundResource(R.drawable.bg_pill_gray);
                tvStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_muted));
            }

            header.addView(tvTitle);
            header.addView(tvStatus);
            card.addView(header);

            // 2-Column Metadata Grid Row (Positions | Voters)
            LinearLayout metaGrid = new LinearLayout(requireContext());
            metaGrid.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams mgLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mgLp.topMargin = (int) (8 * dp);
            metaGrid.setLayoutParams(mgLp);

            metaGrid.addView(makeMetaBox("POSITIONS", String.valueOf(e.categories.size()), (int) (4 * dp), true));
            metaGrid.addView(makeMetaBox("VOTERS CAST", String.valueOf(e.totalVotes), (int) (4 * dp), false));
            card.addView(metaGrid);

            if (e.isLive()) {
                TextView tvLockBanner = new TextView(requireContext());
                tvLockBanner.setText("Ballot Locked — Candidate edits disabled");
                tvLockBanner.setTextSize(11f);
                tvLockBanner.setTypeface(null, Typeface.BOLD);
                tvLockBanner.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_gold_dark));
                tvLockBanner.setBackgroundResource(R.drawable.bg_pill_gold);
                tvLockBanner.setPadding((int) (10 * dp), (int) (5 * dp), (int) (10 * dp), (int) (5 * dp));
                LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lLp.topMargin = (int) (8 * dp);
                tvLockBanner.setLayoutParams(lLp);
                card.addView(tvLockBanner);
            } else if (e.isClosed()) {
                TextView tvReleaseBanner = new TextView(requireContext());
                if (!e.resultsReleased) {
                    tvReleaseBanner.setText("Tallies Sealed — Hidden from Voters until Released");
                    tvReleaseBanner.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_gold_dark));
                    tvReleaseBanner.setBackgroundResource(R.drawable.bg_pill_gold);
                } else {
                    tvReleaseBanner.setText("Official Results Released ✓ (Public to Voters)");
                    tvReleaseBanner.setTextColor(ContextCompat.getColor(requireContext(), R.color.scc_green));
                    tvReleaseBanner.setBackgroundResource(R.drawable.bg_pill_mint);
                }
                tvReleaseBanner.setTextSize(11f);
                tvReleaseBanner.setTypeface(null, Typeface.BOLD);
                tvReleaseBanner.setPadding((int) (10 * dp), (int) (5 * dp), (int) (10 * dp), (int) (5 * dp));
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rLp.topMargin = (int) (8 * dp);
                tvReleaseBanner.setLayoutParams(rLp);
                card.addView(tvReleaseBanner);
            }

            // Action Buttons Flex Row
            LinearLayout actions = new LinearLayout(requireContext());
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            aLp.topMargin = (int) (10 * dp);
            actions.setLayoutParams(aLp);

            if (e.isDraft()) {
                actions.addView(makeActionChip("Edit", R.drawable.bg_card_default, R.color.text_primary, v -> {
                    Intent intent = new Intent(requireContext(), EditDraftActivity.class);
                    intent.putExtra(EditDraftActivity.EXTRA_ELECTION_ID, e.id);
                    startActivity(intent);
                }));
                actions.addView(makeActionChip("Publish", R.drawable.bg_pill_green, R.color.white, v -> confirmPublish(e)));
                actions.addView(makeSpacer());
                actions.addView(makeActionChip("Delete", R.drawable.bg_card_default, R.color.danger_red, v -> confirmDelete(e)));
            } else if (e.isLive()) {
                actions.addView(makeActionChip("Live Tally", R.drawable.bg_pill_gold, R.color.scc_gold_dark, v -> {
                    if (getActivity() instanceof MainActivity) {
                        ((MainActivity) getActivity()).openResultsTab(e.id);
                    }
                }));
                actions.addView(makeActionChip("Close Voting", R.drawable.bg_pill_mint, R.color.scc_green, v -> confirmClose(e)));
                actions.addView(makeSpacer());
                actions.addView(makeActionChip("Delete", R.drawable.bg_card_default, R.color.danger_red, v -> confirmDelete(e)));
            } else {
                if (!e.resultsReleased) {
                    actions.addView(makeActionChip("Release Results", R.drawable.bg_pill_green, R.color.white, v -> confirmReleaseResults(e)));
                    actions.addView(makeActionChip("Preview Tally", R.drawable.bg_pill_mint, R.color.scc_green, v -> {
                        if (getActivity() instanceof MainActivity) {
                            ((MainActivity) getActivity()).openResultsTab(e.id);
                        }
                    }));
                } else {
                    actions.addView(makeActionChip("Official Results", R.drawable.bg_pill_mint, R.color.scc_green, v -> {
                        if (getActivity() instanceof MainActivity) {
                            ((MainActivity) getActivity()).openResultsTab(e.id);
                        }
                    }));
                }
                actions.addView(makeSpacer());
                actions.addView(makeActionChip("Delete", R.drawable.bg_card_default, R.color.danger_red, v -> confirmDelete(e)));
            }

            card.addView(actions);
            containerElections.addView(card);
        }

        if (shown == 0) {
            TextView empty = new TextView(requireContext());
            empty.setText("No elections in this tab yet. Tap '+ New Election' to create one.");
            empty.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
            empty.setPadding(0, (int) (24 * dp), 0, 0);
            containerElections.addView(empty);
        }
    }

    private LinearLayout makeMetaBox(String label, String value, int halfGap, boolean isLeft) {
        float dp = getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_pill_gray);
        box.setPadding((int) (10 * dp), (int) (7 * dp), (int) (10 * dp), (int) (7 * dp));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (isLeft) lp.setMarginEnd(halfGap); else lp.setMarginStart(halfGap);
        box.setLayoutParams(lp);

        TextView tvL = new TextView(requireContext());
        tvL.setText(label);
        tvL.setTextSize(9f);
        tvL.setTypeface(null, Typeface.BOLD);
        tvL.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_muted));

        TextView tvV = new TextView(requireContext());
        tvV.setText(value);
        tvV.setTextSize(14f);
        tvV.setTypeface(null, Typeface.BOLD);
        tvV.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));

        box.addView(tvL);
        box.addView(tvV);
        return box;
    }

    private View makeSpacer() {
        View spacer = new View(requireContext());
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        return spacer;
    }

    private TextView makeActionChip(String text, int bgRes, int textColorRes, View.OnClickListener listener) {
        float dp = getResources().getDisplayMetrics().density;
        TextView tv = new TextView(requireContext());
        tv.setText(text);
        tv.setTextSize(12f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setBackgroundResource(bgRes);
        tv.setTextColor(ContextCompat.getColor(requireContext(), textColorRes));
        tv.setPadding((int) (12 * dp), (int) (7 * dp), (int) (12 * dp), (int) (7 * dp));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd((int) (8 * dp));
        tv.setLayoutParams(lp);
        tv.setOnClickListener(listener);
        return tv;
    }

    private void confirmPublish(Election e) {
        new AlertDialog.Builder(requireContext())
                .setTitle("Publish & Lock Ballot?")
                .setMessage("Once \"" + e.title + "\" is published, candidate names and categories are permanently locked to ensure election integrity.")
                .setPositiveButton("Publish & Lock", (d, w) -> {
                    repo.publishElection(e.id);
                    Toast.makeText(requireContext(), "Election published and ballot locked!", Toast.LENGTH_SHORT).show();
                    renderElections();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmClose(Election e) {
        new AlertDialog.Builder(requireContext())
                .setTitle("Close Voting?")
                .setMessage("Closing \"" + e.title + "\" stops new votes. Tallies remain sealed from voters until you tap 'Release Results'.")
                .setPositiveButton("Close Voting", (d, w) -> {
                    repo.closeElection(e.id);
                    Toast.makeText(requireContext(), "Voting closed. Review tallies and tap Release Results when ready.", Toast.LENGTH_LONG).show();
                    renderElections();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmReleaseResults(Election e) {
        new AlertDialog.Builder(requireContext())
                .setTitle("Release Official Results?")
                .setMessage("Publishing official results for \"" + e.title + "\" will make the final candidate tallies and winners visible to all SCC voters.")
                .setPositiveButton("Release Official Results", (d, w) -> {
                    repo.releaseOfficialResults(e.id);
                    Toast.makeText(requireContext(), "Official results are now public to voters!", Toast.LENGTH_LONG).show();
                    renderElections();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmDelete(Election e) {
        new AlertDialog.Builder(requireContext())
                .setTitle("Delete Election?")
                .setMessage("Permanently delete \"" + e.title + "\" and all its candidate records?")
                .setPositiveButton("Delete", (d, w) -> {
                    repo.deleteElection(e.id);
                    Toast.makeText(requireContext(), "Election deleted.", Toast.LENGTH_SHORT).show();
                    renderElections();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
