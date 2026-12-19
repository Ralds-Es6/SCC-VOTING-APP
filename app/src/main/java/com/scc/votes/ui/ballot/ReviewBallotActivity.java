package com.scc.votes.ui.ballot;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.scc.votes.R;
import com.scc.votes.data.repository.ElectionRepository;
import com.scc.votes.model.Candidate;
import com.scc.votes.model.Election;
import com.scc.votes.model.PositionCategory;
import com.scc.votes.model.User;
import com.scc.votes.utils.AppNotifier;
import com.scc.votes.utils.ButtonLoadingHelper;
import com.scc.votes.utils.CandidatePhotoHelper;
import com.scc.votes.utils.SessionManager;

import java.util.HashMap;
import java.util.Map;

public class ReviewBallotActivity extends AppCompatActivity {
    public static final String EXTRA_ELECTION_ID = "extra_election_id";
    public static final String EXTRA_SELECTIONS = "extra_selections";

    private ElectionRepository repo;
    private Election election;
    private Map<String, String> selections;
    private User currentUser;
    private MaterialButton btnConfirmCast;

    @SuppressWarnings("unchecked")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_review_ballot);

        repo = new ElectionRepository(this);
        currentUser = new SessionManager(this).getCurrentUser();

        String electionId = getIntent().getStringExtra(EXTRA_ELECTION_ID);
        selections = (HashMap<String, String>) getIntent().getSerializableExtra(EXTRA_SELECTIONS);

        if (electionId == null || selections == null || currentUser == null) {
            finish();
            return;
        }

        election = repo.getElectionById(electionId);
        if (election == null) {
            finish();
            return;
        }

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());

        TextView tvTitle = findViewById(R.id.tvReviewElectionTitle);
        tvTitle.setText(election.title.toUpperCase());

        LinearLayout containerRows = findViewById(R.id.containerReviewRows);
        btnConfirmCast = findViewById(R.id.btnConfirmCast);

        renderSummaryRows(containerRows);

        btnConfirmCast.setOnClickListener(v -> submitOfficialBallot());
    }

    private void renderSummaryRows(LinearLayout container) {
        container.removeAllViews();
        float dp = getResources().getDisplayMetrics().density;

        int rendered = 0;
        for (PositionCategory cat : election.categories) {
            String chosenCandId = selections.get(cat.id);
            Candidate chosen = null;
            if (chosenCandId != null) {
                for (Candidate c : cat.candidates) {
                    if (c.id.equals(chosenCandId)) {
                        chosen = c;
                        break;
                    }
                }
            }

            if (rendered > 0) {
                View divider = new View(this);
                divider.setBackgroundColor(ContextCompat.getColor(this, R.color.border_subtle));
                LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, (int) (1 * dp));
                divLp.topMargin = (int) (10 * dp);
                divLp.bottomMargin = (int) (10 * dp);
                divider.setLayoutParams(divLp);
                container.addView(divider);
            }

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding((int) (4 * dp), (int) (4 * dp), (int) (4 * dp), (int) (4 * dp));

            int avSize = (int) (42 * dp);
            MaterialCardView avatarCard = new MaterialCardView(this);
            avatarCard.setRadius(avSize / 2f);
            avatarCard.setCardElevation(0f);
            avatarCard.setStrokeWidth(0);
            avatarCard.setCardBackgroundColor(ContextCompat.getColor(this,
                    chosen != null ? R.color.scc_mint : R.color.badge_gray_bg));
            LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(avSize, avSize);
            avLp.setMarginEnd((int) (12 * dp));
            avatarCard.setLayoutParams(avLp);

            FrameLayout avatarFrame = new FrameLayout(this);
            avatarFrame.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            TextView tvAvatar = new TextView(this);
            tvAvatar.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            tvAvatar.setTextSize(13f);
            tvAvatar.setTypeface(null, Typeface.BOLD);
            tvAvatar.setGravity(Gravity.CENTER);
            tvAvatar.setTextColor(ContextCompat.getColor(this, chosen != null ? R.color.scc_green : R.color.text_muted));

            ImageView ivPhoto = new ImageView(this);
            ivPhoto.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            ivPhoto.setScaleType(ImageView.ScaleType.CENTER_CROP);

            CandidatePhotoHelper.bindAvatar(this,
                    chosen != null ? chosen.photoUrl : "",
                    chosen != null ? chosen.getInitials() : "--",
                    ivPhoto, tvAvatar);

            avatarFrame.addView(tvAvatar);
            avatarFrame.addView(ivPhoto);
            avatarCard.addView(avatarFrame);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvPos = new TextView(this);
            tvPos.setText(cat.name.toUpperCase());
            tvPos.setTextSize(10f);
            tvPos.setTypeface(null, Typeface.BOLD);
            tvPos.setTextColor(ContextCompat.getColor(this, R.color.text_muted));

            TextView tvCand = new TextView(this);
            tvCand.setText(chosen != null ? chosen.fullName : "Abstained / Not selected");
            tvCand.setTextSize(15f);
            tvCand.setTypeface(null, Typeface.BOLD);
            tvCand.setTextColor(ContextCompat.getColor(this,
                    chosen != null ? R.color.text_primary : R.color.text_muted));

            TextView tvParty = new TextView(this);
            tvParty.setText(chosen != null ? chosen.partyTagline : "Tap Change to pick a candidate");
            tvParty.setTextSize(12f);
            tvParty.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));

            col.addView(tvPos);
            col.addView(tvCand);
            col.addView(tvParty);

            TextView tvChange = new TextView(this);
            tvChange.setText("Change");
            tvChange.setTextSize(12f);
            tvChange.setTypeface(null, Typeface.BOLD);
            tvChange.setTextColor(ContextCompat.getColor(this, R.color.scc_green));
            tvChange.setPadding((int) (8 * dp), (int) (6 * dp), (int) (4 * dp), (int) (6 * dp));
            tvChange.setOnClickListener(v -> finish());

            row.addView(avatarCard);
            row.addView(col);
            row.addView(tvChange);
            container.addView(row);
            rendered++;
        }
    }

    private void submitOfficialBallot() {
        ButtonLoadingHelper.start(btnConfirmCast, "Submitting Official Ballot...",
                ContextCompat.getColor(this, R.color.white));

        repo.castOfficialBallot(election.id, currentUser.id, selections,
                (success, syncedImmediately, message) -> ButtonLoadingHelper.finish(btnConfirmCast, () -> {
                    if (success) {
                        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                        finish();
                    } else {
                        AppNotifier.error(this, "Ballot Not Cast", message);
                    }
                }));
    }
}
