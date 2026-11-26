package com.gokingfarooq.kingafarooqa;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.LinkedHashMap;
import org.json.JSONArray;
import org.json.JSONObject;
import java.net.URL;
import java.net.URLEncoder;
import java.net.HttpURLConnection;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;

public class SearchActivity extends Activity {
    private EditText query;
    private LinearLayout results, suggestions;
    private TextView status;
    private Button searchButton;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable suggestionTask;
    private final LinkedHashMap<String, JSONObject> selectedItems = new LinkedHashMap<>();
    private int loadedCount = 0;
    private boolean loadingMore = false;
    private String lastSearch = "";
    private TextView floatingBulkPopup; // Floating Popup Badge (No screen layout shift)
    private TextView loadMore;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        // Root Layer using FrameLayout so Popup can float over content
        FrameLayout mainRoot = new FrameLayout(this);
        mainRoot.setBackgroundColor(Color.parseColor("#0F1115")); // Premium iOS Dark Background

        // Inner Vertical Layout for Search Content
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(16), dp(12), dp(8));
        mainRoot.addView(root, new FrameLayout.LayoutParams(-1, -1));

        TextView title = new TextView(this);
        title.setText("Search Videos");
        title.setTextSize(22);
        title.setTextColor(Color.WHITE);
        title.setPadding(dp(4), 0, 0, dp(12));
        root.addView(title);

        // Search Bar Container
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable barBg = new GradientDrawable();
        barBg.setColor(Color.parseColor("#1C1E24"));
        barBg.setCornerRadius(dp(12));
        barBg.setStroke(dp(1), Color.parseColor("#2C2E36"));
        bar.setBackground(barBg);
        bar.setPadding(dp(12), dp(2), dp(8), dp(2));

        query = new EditText(this);
        query.setSingleLine(true);
        query.setHint("Search YouTube or paste URL...");
        query.setTextColor(Color.WHITE);
        query.setHintTextColor(Color.parseColor("#8E8E93"));
        query.setBackground(null);
        bar.addView(query, new LinearLayout.LayoutParams(0, dp(48), 1));

        searchButton = new Button(this);
        searchButton.setText("Search");
        searchButton.setTextColor(Color.WHITE);
        searchButton.setAllCaps(false);
        GradientDrawable btnBg = new GradientDrawable();
        btnBg.setColor(Color.parseColor("#007AFF"));
        btnBg.setCornerRadius(dp(8));
        searchButton.setBackground(btnBg);
        bar.addView(searchButton);
        root.addView(bar);

        suggestions = new LinearLayout(this);
        suggestions.setOrientation(LinearLayout.VERTICAL);
        root.addView(suggestions);

        status = new TextView(this);
        status.setTextColor(Color.parseColor("#8E8E93"));
        status.setPadding(dp(4), dp(8), dp(4), dp(8));
        root.addView(status);

        ScrollView scroll = new ScrollView(this);
        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(results);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        loadMore = new TextView(this);
        loadMore.setTextColor(Color.parseColor("#8E8E93"));
        loadMore.setGravity(Gravity.CENTER);
        loadMore.setPadding(0, dp(12), 0, dp(12));
        loadMore.setVisibility(View.GONE);
        root.addView(loadMore);

        // 🌟 Floating Popup Badge (Side Popup Button over screen content)
        floatingBulkPopup = new TextView(this);
        floatingBulkPopup.setText("⬇ Download (0)");
        floatingBulkPopup.setTextSize(14);
        floatingBulkPopup.setTextColor(Color.WHITE);
        floatingBulkPopup.setGravity(Gravity.CENTER);
        floatingBulkPopup.setPadding(dp(18), dp(12), dp(18), dp(12));

        GradientDrawable popupBg = new GradientDrawable();
        popupBg.setColor(Color.parseColor("#34C759")); // Vibrant Green
        popupBg.setCornerRadius(dp(28)); // Pill / Capsule Floating Design
        popupBg.setStroke(dp(1), Color.parseColor("#4CD964"));
        floatingBulkPopup.setBackground(popupBg);
        floatingBulkPopup.setElevation(dp(8)); // 3D Floating Shadow
        floatingBulkPopup.setVisibility(View.GONE);

        FrameLayout.LayoutParams popupParams = new FrameLayout.LayoutParams(-2, -2);
        popupParams.gravity = Gravity.BOTTOM | Gravity.END; // Bottom-Right Corner
        popupParams.setMargins(0, 0, dp(20), dp(24));
        mainRoot.addView(floatingBulkPopup, popupParams);

        floatingBulkPopup.setOnClickListener(v -> showBulkOptions());

        scroll.setOnScrollChangeListener((View v, int sx, int sy, int ox, int oy) -> {
            if(!loadingMore && !lastSearch.isEmpty() && sy + scroll.getHeight() >= results.getHeight() - dp(180))
                loadMoreResults();
        });

        // ⚡ Fast 80ms Autocomplete Listener
        query.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (suggestionTask != null) handler.removeCallbacks(suggestionTask);
                String q = s.toString().trim();
                if (q.length() < 2 || q.startsWith("http://") || q.startsWith("https://")) {
                    suggestions.removeAllViews();
                    return;
                }
                suggestionTask = () -> new Thread(() -> {
                    try {
                        JSONArray arr = fetchYouTubeSuggestions(q);
                        runOnUiThread(() -> {
                            if (!q.equals(query.getText().toString().trim())) return;
                            suggestions.removeAllViews();
                            for (int i = 0; i < arr.length(); i++) {
                                JSONObject o = arr.optJSONObject(i);
                                if (o == null) continue;
                                String suggestion = o.optString("title", "");
                                if (suggestion.isEmpty()) continue;
                                TextView row = new TextView(SearchActivity.this);
                                row.setText("🔍  " + suggestion);
                                row.setTextColor(Color.WHITE);
                                row.setTextSize(15);
                                row.setPadding(dp(12), dp(12), dp(12), dp(12));
                                row.setBackgroundColor(Color.parseColor("#1C1E24"));
                                LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
                                rowParams.bottomMargin = dp(2);
                                suggestions.addView(row, rowParams);
                                row.setOnClickListener(v -> {
                                    query.setText(suggestion);
                                    query.setSelection(query.length());
                                    suggestions.removeAllViews();
                                    runSearch(suggestion);
                                });
                            }
                        });
                    } catch (Exception ignored) {
                        runOnUiThread(() -> {
                            if (q.equals(query.getText().toString().trim())) {
                                suggestions.removeAllViews();
                            }
                        });
                    }
                }).start();
                handler.postDelayed(suggestionTask, 80); // Super Fast 80ms Timer
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        searchButton.setOnClickListener(v -> runSearch(query.getText().toString().trim()));
        query.setOnEditorActionListener((v, action, event) -> { runSearch(query.getText().toString().trim()); return true; });
        setContentView(mainRoot);
        String incoming = getIntent().getStringExtra("query");
        if (incoming != null) { query.setText(incoming); runSearch(incoming); }
    }

    private void runSearch(String text) {
        if (text.isEmpty()) { query.setError("Enter a title or URL"); return; }
        suggestions.removeAllViews(); selectedItems.clear(); updateBulkButton(); lastSearch = text; loadedCount = 0; loadingMore = false;
        searchButton.setEnabled(false); status.setText("Searching…"); results.removeAllViews(); loadMore.setVisibility(View.GONE);
        if(text.startsWith("http://") || text.startsWith("https://")) {
            JSONObject one = new JSONObject();
            try { one.put("title","Video link · tap to inspect formats"); one.put("url",text); one.put("thumbnail",""); one.put("duration",""); } catch(Exception ignored) {}
            addResult(one); loadedCount = 1; searchButton.setEnabled(true); status.setText("Link ready · tap Download to inspect formats"); return;
        }
        new Thread(() -> {
            try {
                JSONArray data = SearchController.search(this, text, 0, 10);
                runOnUiThread(() -> {
                    searchButton.setEnabled(true);
                    status.setText(data.length() + " results loaded");
                    for(int i = 0; i < data.length(); i++) addResult(data.optJSONObject(i));
                    loadedCount = data.length();
                    if(data.length() > 0) {
                        loadMore.setText("Scroll for more results");
                        loadMore.setVisibility(View.VISIBLE);
                    } else status.setText("No results found");
                });
            } catch(Exception e) {
                runOnUiThread(() -> { searchButton.setEnabled(true); status.setText("Search error: " + e.getMessage()); });
            }
        }).start();
    }

    private void loadMoreResults() {
        if(loadingMore || lastSearch.isEmpty() || lastSearch.startsWith("http://") || lastSearch.startsWith("https://")) return;
        loadingMore = true; loadMore.setVisibility(View.VISIBLE); loadMore.setText("Loading more videos…"); final int offset = loadedCount; final String q = lastSearch;
        new Thread(() -> {
            try {
                JSONArray data = SearchController.search(this, q, offset, 10);
                runOnUiThread(() -> {
                    if(!q.equals(lastSearch)){ loadingMore = false; return; }
                    for(int i = 0; i < data.length(); i++) addResult(data.optJSONObject(i));
                    loadedCount += data.length();
                    loadingMore = false;
                    loadMore.setText(data.length() == 0 ? "No more results available" : "Scroll for more results");
                    if(data.length() == 0) loadMore.setVisibility(View.GONE);
                });
            } catch(Exception e) {
                runOnUiThread(() -> { loadingMore = false; loadMore.setText("Could not load more · scroll to retry"); });
            }
        }).start();
    }

    // Updates Floating Popup without shifting screen elements
    private void updateBulkButton(){
        if(floatingBulkPopup == null) return;
        floatingBulkPopup.setText("⬇ Download (" + selectedItems.size() + ")");
        floatingBulkPopup.setVisibility(selectedItems.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void toggleSelection(String key, JSONObject item, TextView mark){
        if(selectedItems.containsKey(key)){
            selectedItems.remove(key);
            mark.setText("＋");
            GradientDrawable unselectedBg = new GradientDrawable();
            unselectedBg.setColor(Color.parseColor("#80000000")); // Soft translucent dark
            unselectedBg.setCornerRadius(dp(14));
            mark.setBackground(unselectedBg);
            mark.setTextColor(Color.WHITE);
        } else {
            selectedItems.put(key, item);
            mark.setText("✓");
            GradientDrawable selectedBg = new GradientDrawable();
            selectedBg.setColor(Color.parseColor("#34C759")); // Soft green tick
            selectedBg.setCornerRadius(dp(14));
            mark.setBackground(selectedBg);
            mark.setTextColor(Color.WHITE);
        }
        updateBulkButton();
    }

    private void showBulkOptions(){
        if(selectedItems.isEmpty()) return;
        new AlertDialog.Builder(this)
                .setTitle(selectedItems.size() + " videos selected")
                .setItems(new String[]{"Audio · best available audio", "Video · High quality", "Video · Low quality"}, (d, which) -> startBulkDownloads(which))
                .setNegativeButton("Cancel", null).show();
    }

    private void startBulkDownloads(int mode){
        java.util.ArrayList<JSONObject> batch = new java.util.ArrayList<>(selectedItems.values());
        selectedItems.clear(); updateBulkButton();
        status.setText("Preparing " + batch.size() + " downloads…");
        new Thread(() -> {
            int started = 0;
            for(JSONObject item : batch){
                String url = item.optString("url", "");
                if(url.isEmpty()) continue;
                try {
                    String json = SearchController.formats(this, url);
                    JSONObject data = new JSONObject(json);
                    JSONArray arr = mode == 0 ? data.optJSONArray("music") : data.optJSONArray("video");
                    JSONObject chosen = chooseFormat(arr, mode);
                    if(chosen == null) continue;
                    DownloadController.start(this, url, chosen.optString("format_id", ""), mode == 0);
                    started++;
                } catch(Exception ignored){}
            }
            final int count = started;
            runOnUiThread(() -> status.setText("Queued " + count + " of " + batch.size() + " downloads"));
        }).start();
    }

    private JSONObject chooseFormat(JSONArray arr, int mode){
        if(arr == null || arr.length() == 0) return null;
        JSONObject best = null;
        double bestScore = mode == 2 ? Double.MAX_VALUE : -1;
        for(int i = 0; i < arr.length(); i++){
            JSONObject o = arr.optJSONObject(i);
            if(o == null) continue;
            double score = o.optDouble(mode == 0 ? "abr" : "height", o.optDouble("tbr", 0));
            if(mode == 2){ if(score > 0 && score < bestScore){ bestScore = score; best = o; } else if(best == null) best = o; }
            else if(score > bestScore){ bestScore = score; best = o; }
        }
        return best;
    }

    // YouTube-Style Card Display
    private void addResult(JSONObject item) {
        if (item == null) return;
        String title = item.optString("title", "Untitled"), url = item.optString("url", "");
        String durationText = item.optString("duration", "");

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(0), dp(0), dp(0), dp(12));

        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(Color.parseColor("#1C1E24"));
        cardBg.setCornerRadius(dp(16));
        cardBg.setStroke(dp(1), Color.parseColor("#2C2E36"));
        card.setBackground(cardBg);

        FrameLayout thumbFrame = new FrameLayout(this);

        ImageView image = new ImageView(this);
        image.setBackgroundColor(Color.parseColor("#252830"));
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);

        int thumbHeight = (int) (getResources().getDisplayMetrics().widthPixels * 0.52);
        thumbFrame.addView(image, new FrameLayout.LayoutParams(-1, thumbHeight));

        TextView mark = new TextView(this);
        mark.setText("＋");
        mark.setTextSize(16);
        mark.setTextColor(Color.WHITE);
        mark.setGravity(Gravity.CENTER);

        GradientDrawable unselectedBg = new GradientDrawable();
        unselectedBg.setColor(Color.parseColor("#80000000"));
        unselectedBg.setCornerRadius(dp(14));
        mark.setBackground(unselectedBg);

        FrameLayout.LayoutParams markParams = new FrameLayout.LayoutParams(dp(28), dp(28));
        markParams.gravity = Gravity.TOP | Gravity.END;
        markParams.setMargins(0, dp(10), dp(10), 0);
        thumbFrame.addView(mark, markParams);

        if (!durationText.isEmpty()) {
            TextView durationView = new TextView(this);
            durationView.setText(durationText);
            durationView.setTextSize(11);
            durationView.setTextColor(Color.WHITE);
            durationView.setPadding(dp(6), dp(2), dp(6), dp(2));

            GradientDrawable durBg = new GradientDrawable();
            durBg.setColor(Color.parseColor("#CC000000"));
            durBg.setCornerRadius(dp(4));
            durationView.setBackground(durBg);

            FrameLayout.LayoutParams durParams = new FrameLayout.LayoutParams(-2, -2);
            durParams.gravity = Gravity.BOTTOM | Gravity.END;
            durParams.setMargins(0, 0, dp(10), dp(10));
            thumbFrame.addView(durationView, durParams);
        }

        card.addView(thumbFrame);

        String key = url.isEmpty() ? title : url;
        if(selectedItems.containsKey(key)) {
            mark.setText("✓");
            GradientDrawable selectedBg = new GradientDrawable();
            selectedBg.setColor(Color.parseColor("#34C759"));
            selectedBg.setCornerRadius(dp(14));
            mark.setBackground(selectedBg);
        }

        String thumb = item.optString("thumbnail", "");
        if(!thumb.isEmpty()) loadImage(thumb, image);

        LinearLayout infoRow = new LinearLayout(this);
        infoRow.setOrientation(LinearLayout.HORIZONTAL);
        infoRow.setPadding(dp(12), dp(12), dp(12), dp(4));
        infoRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView name = new TextView(this);
        name.setText(title);
        name.setTextColor(Color.WHITE);
        name.setTextSize(14);
        name.setMaxLines(2);
        infoRow.addView(name, new LinearLayout.LayoutParams(0, -2, 1));

        TextView dlBtn = new TextView(this);
        dlBtn.setText("⬇ Download");
        dlBtn.setTextSize(12);
        dlBtn.setTextColor(Color.WHITE);
        dlBtn.setPadding(dp(12), dp(8), dp(12), dp(8));

        GradientDrawable dlBg = new GradientDrawable();
        dlBg.setColor(Color.parseColor("#2C2E36"));
        dlBg.setCornerRadius(dp(20));
        dlBtn.setBackground(dlBg);

        infoRow.addView(dlBtn);
        card.addView(infoRow);

        dlBtn.setOnClickListener(v -> loadFormats(url));
        mark.setOnClickListener(v -> toggleSelection(key, item, mark));
        card.setOnLongClickListener(v -> { toggleSelection(key, item, mark); return true; });
        image.setOnClickListener(v -> {
            Intent intent = new Intent(this, PlayerActivity.class);
            intent.putExtra("url", url);
            intent.putExtra("title", title);
            startActivity(intent);
        });

        LinearLayout.LayoutParams cardMargin = new LinearLayout.LayoutParams(-1, -2);
        cardMargin.bottomMargin = dp(16);
        results.addView(card, cardMargin);
    }

    private void loadFormats(String url) {
        if(url.isEmpty()) return;
        status.setText("Fetching actual available formats…");
        new Thread(() -> {
            try {
                String json = SearchController.formats(this, url);
                runOnUiThread(() -> {
                    status.setText("Choose a format");
                    new FormatSelectionDialog(this, url, json).show();
                });
            } catch(Exception e) {
                runOnUiThread(() -> {
                    status.setText("Format error: " + e.getMessage());
                    new AlertDialog.Builder(this).setTitle("Could not load formats").setMessage(e.getMessage()).setPositiveButton("OK", null).show();
                });
            }
        }).start();
    }

    private void loadImage(String url, ImageView target) {
        new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(7000);
                c.setReadTimeout(7000);
                c.connect();
                try(InputStream in = c.getInputStream()){
                    android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeStream(in);
                    runOnUiThread(() -> target.setImageBitmap(bmp));
                }
                c.disconnect();
            } catch(Exception ignored){}
        }).start();
    }

    private JSONArray fetchYouTubeSuggestions(String text) throws Exception {
        String encoded = URLEncoder.encode(text, "UTF-8");
        URL endpoint = new URL("https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&q=" + encoded);
        HttpURLConnection connection = (HttpURLConnection) endpoint.openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(4000);
        connection.setReadTimeout(4000);
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) GoKing");
        try {
            int responseCode = connection.getResponseCode();
            if (responseCode < 200 || responseCode >= 300) {
                throw new java.io.IOException("Autocomplete HTTP " + responseCode);
            }

            ByteArrayOutputStream output = new ByteArrayOutputStream();
            try (InputStream input = connection.getInputStream()) {
                byte[] buffer = new byte[2048];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    output.write(buffer, 0, count);
                }
            }

            JSONArray response = new JSONArray(output.toString("UTF-8"));
            JSONArray source = response.optJSONArray(1);
            JSONArray result = new JSONArray();
            if (source != null) {
                for (int i = 0; i < source.length(); i++) {
                    String title = source.optString(i, "").trim();
                    if (!title.isEmpty()) {
                        JSONObject item = new JSONObject();
                        item.put("title", title);
                        result.put(item);
                    }
                }
            }
            return result;
        } finally {
            connection.disconnect();
        }
    }

    private int dp(int n){ return (int)(n * getResources().getDisplayMetrics().density + .5f); }
}