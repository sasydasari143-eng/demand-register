package com.example.demandregistersearch;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

final class AttendanceReports extends LinearLayout {
    private static final String HOME = "https://vbgramg.dord.gov.in/vbgramg/home.aspx";
    private static final String[] TITLES = {"State Report", "District Report", "Mandal Report", "GP Report"};

    private final Activity activity;
    private final int headingColor;
    private final int textColor;
    private final SharedPreferences preferences;
    private final String[] areas;
    private final String profileKey;
    private final WebView portal;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Button dateButton;
    private final TextView result;
    private final Button chooseGp;
    private final String script;
    private final LinearLayout levels;
    private final LinearLayout detail;
    private final JSONObject[] reportsByLevel = new JSONObject[3];
    private String loadError = "";
    private List<String> dates = new ArrayList<>();
    private JSONArray panchayats = new JSONArray();
    private String date = "";
    private String skill = "Unskilled";
    private int level;
    private int stage;
    private int request;
    private long expires;
    private boolean active;
    private AlertDialog dialog;

    AttendanceReports(Activity activity, String state, String profile, boolean darkTheme) throws IOException {
        super(activity);
        this.activity = activity;
        headingColor = darkTheme ? 0xffa9d1ff : 0xff155099;
        textColor = darkTheme ? 0xfff1f5fa : 0xff161e28;
        preferences = activity.getSharedPreferences("labour_attendance", Activity.MODE_PRIVATE);
        profileKey = state + "|" + profile;
        String[] parts = profile.split("\\|", -1);
        areas = new String[]{state,
                parts[0], parts[1], parts[2]};
        try (InputStream input = activity.getAssets().open("attendance-report.js");
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int length;
            while ((length = input.read(buffer)) != -1) output.write(buffer, 0, length);
            script = new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
        setOrientation(VERTICAL);
        ReportMenuDesign design = new ReportMenuDesign(activity, darkTheme);
        detail = new LinearLayout(activity);
        levels = new LinearLayout(activity);
        levels.setOrientation(VERTICAL);
        levels.addView(design.attendanceBand("Labour Daily Attendance"));
        for (int i = 0; i < TITLES.length; i++) {
            final int index = i;
            design.addTile(levels, design.area(TITLES[i], areas[i], () -> {
                levels.setVisibility(GONE);
                detail.setVisibility(VISIBLE);
                selectReport(index);
            }));
        }
        addView(levels);
        detail.setOrientation(VERTICAL);
        detail.setVisibility(GONE);
        addView(detail);
        detail.addView(design.attendanceBand("Labour Daily Attendance"));
        LinearLayout filters = new LinearLayout(activity);
        dateButton = addButton(filters, "Attendance date", () -> selectFilter("Attendance date", dates, value -> {
            date = value;
            load(level);
        }));
        detail.addView(filters);
        Button skillButton = new Button(activity);
        skillButton.setText(skill);
        skillButton.setTextColor(headingColor);
        skillButton.setTypeface(null, android.graphics.Typeface.BOLD);
        skillButton.setOnClickListener(v -> new AlertDialog.Builder(activity).setTitle("Worker type")
                .setItems(new String[]{"Unskilled", "Skilled"}, (d, i) -> {
                    skill = i == 0 ? "Unskilled" : "Skilled";
                    skillButton.setText(skill);
                    load(level);
                }).show());
        detail.addView(skillButton);
        result = new TextView(activity);
        result.setTextSize(16);
        result.setTextColor(textColor);
        result.setTypeface(null, android.graphics.Typeface.BOLD);
        result.setPadding(0, 16, 0, 16);
        detail.addView(result);
        chooseGp = new Button(activity);
        chooseGp.setText("Select Gram Panchayat");
        chooseGp.setTextColor(headingColor);
        chooseGp.setTypeface(null, android.graphics.Typeface.BOLD);
        chooseGp.setVisibility(GONE);
        chooseGp.setOnClickListener(v -> selectGpRow(true));
        detail.addView(chooseGp);
        Button refresh = new Button(activity);
        refresh.setText("Refresh");
        refresh.setTextColor(headingColor);
        refresh.setTypeface(null, android.graphics.Typeface.BOLD);
        refresh.setOnClickListener(v -> load(level));
        detail.addView(refresh);

        portal = new WebView(activity);
        portal.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        portal.getSettings().setJavaScriptEnabled(true);
        portal.getSettings().setAllowFileAccess(false);
        portal.getSettings().setAllowContentAccess(false);
        portal.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest navigation) {
                return !allowed(navigation.getUrl());
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest navigation, WebResourceError error) {
                if (navigation.isForMainFrame() && active) fail("Could not open the official attendance report.");
            }
        });
        addView(portal, new LayoutParams(1, 1));
        post(() -> {
            if (isAttachedToWindow()) load(0);
        });
    }

    private Button addButton(LinearLayout row, String title, Runnable action) {
        Button button = new Button(activity);
        button.setText(title);
        button.setTextColor(headingColor);
        button.setTypeface(null, android.graphics.Typeface.BOLD);
        button.setOnClickListener(v -> action.run());
        row.addView(button, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        return button;
    }

    private interface Choice {
        void selected(String value);
    }

    private void selectFilter(String title, List<String> options, Choice choice) {
        if (options.isEmpty()) {
            result.setText("Report options are unavailable. Tap Refresh to try again.");
            return;
        }
        String[] values = options.toArray(new String[0]);
        showChoices(title, values, choice);
    }

    private void showChoices(String title, String[] values, Choice choice) {
        closeDialog();
        dialog = new AlertDialog.Builder(activity).setTitle(title)
                .setItems(values, (d, i) -> choice.selected(values[i]))
                .setNegativeButton("Cancel", null).show();
    }

    private void closeDialog() {
        if (dialog == null) return;
        dialog.dismiss();
        dialog = null;
    }

    private void load(int target) {
        closeDialog();
        handler.removeCallbacksAndMessages(null);
        active = false;
        portal.stopLoading();
        level = target;
        java.util.Arrays.fill(reportsByLevel, null);
        panchayats = new JSONArray();
        loadError = "";
        stage = -2;
        chooseGp.setVisibility(GONE);
        result.setText("Loading attendance reports…");
        int token = ++request;
        active = true;
        expires = SystemClock.elapsedRealtime() + 45000;
        portal.loadUrl(HOME);
        poll(token);
    }

    boolean returnToLevels() {
        if (detail.getVisibility() != VISIBLE) return false;
        closeDialog();
        detail.setVisibility(GONE);
        levels.setVisibility(VISIBLE);
        return true;
    }

    private void selectReport(int target) {
        closeDialog();
        level = target;
        chooseGp.setVisibility(GONE);
        if (level < reportsByLevel.length && reportsByLevel[level] != null) {
            showRow(reportsByLevel[level]);
        } else if (level == 3 && panchayats.length() > 0) {
            selectGpRow(false);
        } else {
            result.setText(active ? "Loading " + TITLES[level] + "…" : loadError);
        }
    }

    private void poll(int token) {
        handler.postDelayed(() -> {
            if (!active || token != request) return;
            if (SystemClock.elapsedRealtime() >= expires) {
                fail("The attendance report did not load. Tap Refresh to try again.");
                return;
            }
            if (portal.getUrl() == null || !allowed(Uri.parse(portal.getUrl()))) {
                poll(token);
                return;
            }
            portal.evaluateJavascript(script, raw -> {
                if (!active || token != request) return;
                try {
                    Object value = new JSONTokener(raw == null ? "null" : raw).nextValue();
                    if (value instanceof JSONObject) advance((JSONObject) value, token);
                } catch (JSONException error) {
                    fail("Could not read the attendance report.");
                }
                if (active && token == request) poll(token);
            });
        }, 450);
    }

    private void advance(JSONObject page, int token) throws JSONException {
        if (stage == -2) {
            String entry = page.optString("entry");
            if (entry.startsWith("https://") && allowed(Uri.parse(entry))) {
                stage = -1;
                portal.loadUrl(entry);
            }
            return;
        }
        if (stage == -1) {
            List<String> available = strings(page.optJSONArray("states"));
            if (available.isEmpty()) return;
            dates = strings(page.optJSONArray("dates"));
            if (!dates.contains(date)) date = page.optString("date");
            dateButton.setText(date.isEmpty() ? "Attendance date" : date);
            String state = exact(areas[0], available);
            if (state == null) {
                fail("The profile state is unavailable in this report. Check your GP Profile.");
                return;
            }
            stage = 0;
            String expression = "window.demandAttendanceSubmit(" + JSONObject.quote(state) + ","
                    + JSONObject.quote(date) + "," + JSONObject.quote(skill) + ")";
            portal.evaluateJavascript(expression, success -> {
                if (active && token == request && !"true".equals(success)) {
                    fail("Could not apply the attendance filters. Tap Refresh.");
                }
            });
            return;
        }
        if (page.optInt("level", -1) != stage) return;
        JSONArray rows = page.getJSONArray("rows");
        if (rows.length() == 0) {
            fail("No attendance rows are available for the selected date and worker type.");
            return;
        }
        if (stage == 3) {
            active = false;
            panchayats = rows;
            if (level == 3 && detail.isShown()) selectReport(3);
            return;
        }
        String name = exact(areas[stage], names(rows));
        if (name == null) {
            fail("No attendance row matches " + areas[stage] + " in the selected report.");
            return;
        }
        JSONObject match = row(rows, name);
        reportsByLevel[stage] = match;
        if (stage == level) showRow(match);
        String next = match.optString("next");
        if (!next.startsWith("https://") || !allowed(Uri.parse(next))) {
            fail("The portal did not provide the next report level for " + name + ".");
            return;
        }
        stage++;
        portal.loadUrl(next);
    }

    private void selectGpRow(boolean manual) {
        List<String> matches = AttendanceGpMatch.candidates(areas[3], names(panchayats));
        List<JSONObject> rows = new java.util.ArrayList<>();
        List<String> labels = new java.util.ArrayList<>();
        List<String> tokens = new java.util.ArrayList<>();
        for (int i = 0; i < panchayats.length(); i++) {
            JSONObject row = panchayats.optJSONObject(i);
            if (row == null) continue;
            String name = row.optString("name");
            if (!matches.contains(name)) continue;
            rows.add(row);
            String link = row.optString("next", "");
            boolean duplicate = java.util.Collections.frequency(matches, name) > 1;
            labels.add(duplicate ? name + " · row " + (i + 1) : name);
            tokens.add(duplicate && (link.isEmpty() || link.equals("null")) ? "" : VillageMatch.token(link, name));
        }
        chooseGp.setVisibility(rows.size() > 1 ? VISIBLE : GONE);
        if (rows.isEmpty()) { result.setText("ఈ మండలంలో ప్రొఫైల్ గ్రామం సరిపోలలేదు."); return; }
        if (rows.size() == 1) { showRow(rows.get(0)); return; }
        String saved = preferences.getString(gpKey(), "");
        if (!manual && !saved.isEmpty() && java.util.Collections.frequency(tokens, saved) == 1) {
            showRow(rows.get(tokens.indexOf(saved)));
            return;
        }
        result.setText("Select the Gram Panchayat for this profile.");
        showChoices("Select Gram Panchayat", labels.toArray(new String[0]), label -> {
            int index = labels.indexOf(label);
            preferences.edit().putString(gpKey(), tokens.get(index)).apply();
            showRow(rows.get(index));
        });
    }

    private String gpKey() {
        return "gp:" + areas[0] + ":" + profileKey;
    }

    private void showRow(JSONObject row) {
        result.setText(styledHeading(TITLES[level], "\n" + row.optString("name") + "\n\n"
                + "Works  " + row.optString("works") + "\n"
                + "Muster Rolls  " + row.optString("muster") + "\n"
                + "Persondays Generated  " + row.optString("persondays")));
    }

    private CharSequence styledHeading(String heading, String details) {
        android.text.SpannableString report = new android.text.SpannableString(heading + details);
        report.setSpan(new android.text.style.ForegroundColorSpan(headingColor), 0, heading.length(),
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return report;
    }

    private void fail(String message) {
        active = false;
        handler.removeCallbacksAndMessages(null);
        loadError = message;
        if (level == 3 || reportsByLevel[level] == null) result.setText(message);
    }

    private static String exact(String expected, List<String> names) {
        String key = AttendanceGpMatch.normalize(expected);
        for (String name : names) {
            if (key.equals(AttendanceGpMatch.normalize(name))) return name;
        }
        return null;
    }

    private static JSONObject row(JSONArray rows, String name) {
        for (int i = 0; i < rows.length(); i++) {
            JSONObject candidate = rows.optJSONObject(i);
            if (candidate != null && name.equals(candidate.optString("name"))) return candidate;
        }
        throw new IllegalArgumentException("Attendance row is no longer available");
    }

    private static List<String> names(JSONArray rows) {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row != null) names.add(row.optString("name"));
        }
        return names;
    }

    private static List<String> strings(JSONArray array) {
        List<String> values = new ArrayList<>();
        if (array != null) {
            for (int i = 0; i < array.length(); i++) values.add(array.optString(i));
        }
        return values;
    }

    private static boolean allowed(Uri uri) {
        return "https".equals(uri.getScheme()) && ("vbgramg.dord.gov.in".equals(uri.getHost())
                || "vbgramgrep.dord.gov.in".equals(uri.getHost()));
    }

    @Override protected void onDetachedFromWindow() {
        active = false;
        handler.removeCallbacksAndMessages(null);
        closeDialog();
        portal.stopLoading();
        removeView(portal);
        portal.destroy();
        super.onDetachedFromWindow();
    }
}
