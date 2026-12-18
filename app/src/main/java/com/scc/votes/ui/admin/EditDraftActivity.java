package com.scc.votes.ui.admin;

import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.scc.votes.R;
import com.scc.votes.data.repository.ElectionRepository;
import com.scc.votes.model.Candidate;
import com.scc.votes.model.Election;
import com.scc.votes.model.PositionCategory;
import com.scc.votes.model.User;
import com.scc.votes.utils.CandidatePhotoHelper;
import com.scc.votes.utils.SessionManager;

import java.util.ArrayList;
import java.util.List;

public class EditDraftActivity extends AppCompatActivity {
    public static final String EXTRA_ELECTION_ID = "extra_election_id";

    private static final String[] QUICK_POSITIONS = {
            "President", "Vice President", "Secretary", "Treasurer", "Auditor", "Muse", "Escort"
    };

    private static class CategoryFormHolder {
        View rootView;
        TextView tvCategoryBadge, tvCandCountPill, btnToggleCollapse;
        TextInputLayout tilCategoryName;
        TextInputEditText etCategoryName;
        LinearLayout layoutCandidatesBody, candidatesContainer;
        final List<CandidateFormHolder> candidateHolders = new ArrayList<>();
        boolean collapsed = false;
    }

    private static class CandidateFormHolder {
        View rootView;
        TextView tvAvatar, tvLabel, btnPickPhoto;
        ImageView ivPhoto;
        TextInputLayout tilName;
        TextInputEditText etName, etParty;
        String photoUrl = "";
    }

    private ElectionRepository repo;
    private User currentUser;
    private Election editingElection;

    private TextInputLayout tilTitle;
    private TextInputEditText etTitle, etDesc, etCustomCategory;
    private TextView tvCategoryCount;
    private LinearLayout containerQuickPresets, containerCategories;
    private final List<CategoryFormHolder> categoryHolders = new ArrayList<>();

    private CandidateFormHolder activePhotoTarget = null;
    private ActivityResultLauncher<String> photoPickerLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_edit_draft);

        repo = new ElectionRepository(this);
        currentUser = new SessionManager(this).getCurrentUser();

        photoPickerLauncher = registerForActivityResult(
                new ActivityResultContracts.GetContent(),
                uri -> {
                    if (uri != null && activePhotoTarget != null) {
                        String savedPath = CandidatePhotoHelper.saveCompressedPhoto(this, uri);
                        if (!savedPath.isEmpty()) {
                            activePhotoTarget.photoUrl = savedPath;
                            activePhotoTarget.btnPickPhoto.setText("Change Photo ✓");
                            CandidatePhotoHelper.bindAvatar(this, savedPath,
                                    activePhotoTarget.tvAvatar.getText().toString(),
                                    activePhotoTarget.ivPhoto, activePhotoTarget.tvAvatar);
                            Toast.makeText(this, "Candidate identity photo attached!", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(this, "Could not load selected image.", Toast.LENGTH_SHORT).show();
                        }
                    }
                }
        );

        tilTitle = findViewById(R.id.tilElectionTitle);
        etTitle = findViewById(R.id.etElectionTitle);
        etDesc = findViewById(R.id.etElectionDesc);
        etCustomCategory = findViewById(R.id.etCustomCategory);
        tvCategoryCount = findViewById(R.id.tvCategoryCount);
        containerQuickPresets = findViewById(R.id.containerQuickPresets);
        containerCategories = findViewById(R.id.containerDraftCategories);

        TextView tvHeaderTitle = findViewById(R.id.tvEditorHeaderTitle);
        ImageButton btnDelete = findViewById(R.id.btnDeleteDraft);
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());

        setupQuickPresetChips();

        findViewById(R.id.btnAddCustomCategory).setOnClickListener(v -> {
            String custom = etCustomCategory.getText() != null ? etCustomCategory.getText().toString().trim() : "";
            if (custom.isEmpty()) {
                Toast.makeText(this, "Type a custom position name (e.g. Muse, Escort).", Toast.LENGTH_SHORT).show();
                return;
            }
            addCategoryCard(custom, null);
            etCustomCategory.setText("");
            Toast.makeText(this, "Added custom position: " + custom, Toast.LENGTH_SHORT).show();
        });

        String electionId = getIntent().getStringExtra(EXTRA_ELECTION_ID);
        if (electionId != null) {
            editingElection = repo.getElectionById(electionId);
            if (editingElection == null || !editingElection.isDraft()) {
                Toast.makeText(this, "Published elections are locked and cannot be edited.", Toast.LENGTH_LONG).show();
                finish();
                return;
            }
            tvHeaderTitle.setText("Edit Draft");
            btnDelete.setVisibility(View.VISIBLE);
            btnDelete.setOnClickListener(v -> confirmDeleteDraft());

            etTitle.setText(editingElection.title);
            etDesc.setText(editingElection.description);
            for (PositionCategory cat : editingElection.categories) {
                addCategoryCard(cat.name, cat.candidates);
            }
        } else {
            addCategoryCard("President", null);
        }

        findViewById(R.id.btnAddCategory).setOnClickListener(v -> addCategoryCard("", null));
        findViewById(R.id.btnSaveDraft).setOnClickListener(v -> saveElection(false));
        findViewById(R.id.btnPublishLock).setOnClickListener(v -> {
            Election built = buildAndValidateElection(Election.STATUS_LIVE);
            if (built == null) return;
            new AlertDialog.Builder(this)
                    .setTitle("Publish & Lock Ballot?")
                    .setMessage("Once published, categories, candidate names, and identity photos are permanently locked. Tallies stay sealed until you release official results.")
                    .setPositiveButton("Publish & Lock", (d, w) -> persistAndFinish(built, true))
                    .setNegativeButton("Cancel", null)
                    .show();
        });
    }

    private void setupQuickPresetChips() {
        containerQuickPresets.removeAllViews();
        float dp = getResources().getDisplayMetrics().density;
        for (String preset : QUICK_POSITIONS) {
            TextView chip = new TextView(this);
            chip.setText("+ " + preset);
            chip.setTextSize(11f);
            chip.setTypeface(null, Typeface.BOLD);
            chip.setBackgroundResource(R.drawable.bg_card_default);
            chip.setTextColor(ContextCompat.getColor(this, R.color.scc_green));
            chip.setPadding((int) (10 * dp), (int) (6 * dp), (int) (10 * dp), (int) (6 * dp));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd((int) (6 * dp));
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                addCategoryCard(preset, null);
                Toast.makeText(this, "Added " + preset + " position", Toast.LENGTH_SHORT).show();
            });
            containerQuickPresets.addView(chip);
        }
    }

    private void addCategoryCard(String initialCatName, List<Candidate> initialCandidates) {
        View card = LayoutInflater.from(this).inflate(R.layout.item_draft_category, containerCategories, false);
        CategoryFormHolder holder = new CategoryFormHolder();
        holder.rootView = card;
        holder.tvCategoryBadge = card.findViewById(R.id.tvCategoryBadge);
        holder.tvCandCountPill = card.findViewById(R.id.tvCandCountPill);
        holder.btnToggleCollapse = card.findViewById(R.id.btnToggleCollapse);
        holder.tilCategoryName = card.findViewById(R.id.tilCategoryName);
        holder.etCategoryName = card.findViewById(R.id.etCategoryName);
        holder.layoutCandidatesBody = card.findViewById(R.id.layoutCandidatesBody);
        holder.candidatesContainer = card.findViewById(R.id.containerCandidates);

        holder.etCategoryName.setText(initialCatName != null ? initialCatName : "");

        holder.btnToggleCollapse.setOnClickListener(v -> {
            holder.collapsed = !holder.collapsed;
            holder.layoutCandidatesBody.setVisibility(holder.collapsed ? View.GONE : View.VISIBLE);
            holder.btnToggleCollapse.setText(holder.collapsed ? "Show" : "Hide");
        });

        card.findViewById(R.id.btnRemoveCategory).setOnClickListener(v -> {
            if (categoryHolders.size() <= 1) {
                Toast.makeText(this, "At least one position category is required.", Toast.LENGTH_SHORT).show();
                return;
            }
            categoryHolders.remove(holder);
            containerCategories.removeView(card);
            refreshCategoryNumbering();
        });

        card.findViewById(R.id.btnAddCandidate).setOnClickListener(v -> addCandidateRow(holder, "", "", ""));

        if (initialCandidates != null && !initialCandidates.isEmpty()) {
            for (Candidate c : initialCandidates) {
                addCandidateRow(holder, c.fullName, c.partyTagline, c.photoUrl);
            }
        } else {
            addCandidateRow(holder, "", "", "");
            addCandidateRow(holder, "", "", "");
        }

        categoryHolders.add(holder);
        containerCategories.addView(card);
        refreshCategoryNumbering();
    }

    private void addCandidateRow(CategoryFormHolder catHolder, String name, String party, String photoUrl) {
        View row = LayoutInflater.from(this).inflate(R.layout.item_draft_candidate, catHolder.candidatesContainer, false);
        CandidateFormHolder cHolder = new CandidateFormHolder();
        cHolder.rootView = row;
        cHolder.tvAvatar = row.findViewById(R.id.tvCandAvatar);
        cHolder.ivPhoto = row.findViewById(R.id.ivCandPhoto);
        cHolder.tvLabel = row.findViewById(R.id.tvCandLabel);
        cHolder.btnPickPhoto = row.findViewById(R.id.btnPickPhoto);
        cHolder.tilName = row.findViewById(R.id.tilCandName);
        cHolder.etName = row.findViewById(R.id.etCandName);
        cHolder.etParty = row.findViewById(R.id.etCandParty);
        cHolder.photoUrl = photoUrl != null ? photoUrl : "";

        cHolder.etName.setText(name != null ? name : "");
        cHolder.etParty.setText(party != null ? party : "");
        if (!cHolder.photoUrl.isEmpty()) {
            cHolder.btnPickPhoto.setText("Change Photo ✓");
        }

        View.OnClickListener pickListener = v -> {
            activePhotoTarget = cHolder;
            photoPickerLauncher.launch("image/*");
        };
        row.findViewById(R.id.cardCandPhotoPicker).setOnClickListener(pickListener);
        cHolder.btnPickPhoto.setOnClickListener(pickListener);

        cHolder.etName.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                updateCandidateAvatar(cHolder, catHolder.candidateHolders.indexOf(cHolder) + 1);
            }
        });

        row.findViewById(R.id.chipPartyForward).setOnClickListener(v -> cHolder.etParty.setText("Campus Forward"));
        row.findViewById(R.id.chipPartyFirst).setOnClickListener(v -> cHolder.etParty.setText("Student First"));
        row.findViewById(R.id.chipPartyIndep).setOnClickListener(v -> cHolder.etParty.setText("Independent"));

        row.findViewById(R.id.btnRemoveCandidate).setOnClickListener(v -> {
            if (catHolder.candidateHolders.size() <= 2) {
                Toast.makeText(this, "Each position needs at least 2 candidates.", Toast.LENGTH_SHORT).show();
                return;
            }
            catHolder.candidateHolders.remove(cHolder);
            catHolder.candidatesContainer.removeView(row);
            refreshCandidateNumbering(catHolder);
        });

        catHolder.candidateHolders.add(cHolder);
        catHolder.candidatesContainer.addView(row);
        refreshCandidateNumbering(catHolder);
    }

    private void updateCandidateAvatar(CandidateFormHolder cHolder, int fallbackIndex) {
        String text = cHolder.etName.getText() != null ? cHolder.etName.getText().toString().trim() : "";
        String initials;
        if (text.isEmpty()) {
            initials = "C" + Math.max(1, fallbackIndex);
        } else {
            String[] parts = text.split("\\s+");
            if (parts.length == 1) {
                initials = parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
            } else {
                initials = (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase();
            }
        }
        CandidatePhotoHelper.bindAvatar(this, cHolder.photoUrl, initials, cHolder.ivPhoto, cHolder.tvAvatar);
    }

    private void refreshCategoryNumbering() {
        for (int i = 0; i < categoryHolders.size(); i++) {
            CategoryFormHolder h = categoryHolders.get(i);
            h.tvCategoryBadge.setText(String.format("POSITION %02d", i + 1));
            refreshCandidateNumbering(h);
        }
        int count = categoryHolders.size();
        tvCategoryCount.setText(count + (count == 1 ? " position" : " positions"));
    }

    private void refreshCandidateNumbering(CategoryFormHolder catHolder) {
        int count = catHolder.candidateHolders.size();
        catHolder.tvCandCountPill.setText(count + (count == 1 ? " candidate" : " candidates"));
        for (int i = 0; i < count; i++) {
            CandidateFormHolder ch = catHolder.candidateHolders.get(i);
            ch.tvLabel.setText("Candidate " + (i + 1));
            updateCandidateAvatar(ch, i + 1);
        }
    }

    private void saveElection(boolean publish) {
        Election built = buildAndValidateElection(publish ? Election.STATUS_LIVE : Election.STATUS_DRAFT);
        if (built == null) return;
        persistAndFinish(built, publish);
    }

    private Election buildAndValidateElection(String targetStatus) {
        String title = etTitle.getText() != null ? etTitle.getText().toString().trim() : "";
        String desc = etDesc.getText() != null ? etDesc.getText().toString().trim() : "";

        if (title.isEmpty()) {
            tilTitle.setError("Election title is required.");
            return null;
        }
        tilTitle.setError(null);

        Election e = new Election();
        e.id = editingElection != null ? editingElection.id : null;
        e.title = title;
        e.description = desc;
        e.status = targetStatus;
        e.resultsReleased = false;
        e.createdBy = currentUser != null ? currentUser.id : "u-admin-1";
        e.createdAt = editingElection != null ? editingElection.createdAt : System.currentTimeMillis();

        int order = 1;
        for (CategoryFormHolder ch : categoryHolders) {
            String catName = ch.etCategoryName.getText() != null ? ch.etCategoryName.getText().toString().trim() : "";
            if (catName.isEmpty()) {
                ch.tilCategoryName.setError("Position name required");
                return null;
            }
            ch.tilCategoryName.setError(null);

            PositionCategory cat = new PositionCategory(null, e.id, catName, order++);
            for (CandidateFormHolder candH : ch.candidateHolders) {
                String cName = candH.etName.getText() != null ? candH.etName.getText().toString().trim() : "";
                String cParty = candH.etParty.getText() != null ? candH.etParty.getText().toString().trim() : "";
                if (!cName.isEmpty()) {
                    cat.candidates.add(new Candidate(null, null, cName,
                            cParty.isEmpty() ? "Independent" : cParty, candH.photoUrl));
                }
            }
            if (cat.candidates.size() < 2) {
                Toast.makeText(this, "\"" + catName + "\" needs at least 2 candidate names.", Toast.LENGTH_LONG).show();
                return null;
            }
            e.categories.add(cat);
        }

        if (e.categories.isEmpty()) {
            Toast.makeText(this, "Add at least one position category.", Toast.LENGTH_SHORT).show();
            return null;
        }
        return e;
    }

    private void persistAndFinish(Election e, boolean published) {
        View btnSave = findViewById(R.id.btnSaveDraft);
        View btnPub = findViewById(R.id.btnPublishLock);
        btnSave.setEnabled(false);
        btnPub.setEnabled(false);
        Toast.makeText(this, published ? "Publishing to cloud..." : "Saving draft...", Toast.LENGTH_SHORT).show();

        repo.saveDraftElectionAsync(e, (localSaved, cloudSynced, message) -> {
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            if (localSaved) {
                finish();
            } else {
                btnSave.setEnabled(true);
                btnPub.setEnabled(true);
            }
        });
    }

    private void confirmDeleteDraft() {
        if (editingElection == null) return;
        new AlertDialog.Builder(this)
                .setTitle("Delete Draft?")
                .setMessage("Delete \"" + editingElection.title + "\" permanently?")
                .setPositiveButton("Delete", (d, w) -> {
                    repo.deleteElection(editingElection.id);
                    Toast.makeText(this, "Draft deleted.", Toast.LENGTH_SHORT).show();
                    finish();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
