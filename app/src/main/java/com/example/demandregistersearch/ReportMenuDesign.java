package com.example.demandregistersearch;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class ReportMenuDesign {
    private final Context context;
    private final boolean dark;

    ReportMenuDesign(Context context, boolean dark) {
        this.context = context;
        this.dark = dark;
    }

    int dp(int n) { return Math.round(n * context.getResources().getDisplayMetrics().density); }

    int pageColor(boolean labour) {
        if (dark) return labour ? 0xff121e31 : 0xff27201a;
        return labour ? 0xffe5efff : 0xfff9e4c4;
    }

    private GradientDrawable rounded(int fill, int stroke, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(dp(radius));
        if (stroke != 0) bg.setStroke(dp(1), stroke);
        return bg;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setGravity(Gravity.CENTER);
        return view;
    }

    private ImageView icon(int drawable, int tint) {
        ImageView image = new ImageView(context);
        image.setImageResource(drawable);
        image.setColorFilter(tint);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return image;
    }

    View header(String title, String place, boolean labour, Runnable back) {
        FrameLayout frame = new FrameLayout(context);
        ImageView art = new ImageView(context);
        art.setScaleType(ImageView.ScaleType.FIT_XY);
        art.setImageResource(labour ? R.drawable.header_attendance : R.drawable.header_botanical);
        art.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        frame.addView(art, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout labels = new LinearLayout(context);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setGravity(Gravity.CENTER);
        labels.setPadding(dp(42), dp(12), dp(42), dp(20));
        labels.addView(text("Demand Register", 15, -1, true));
        TextView heading = text(title, 30, -1, true);
        heading.setPadding(0, dp(4), 0, dp(6));
        labels.addView(heading);
        if (!place.isEmpty()) {
            TextView pill = text(place, 15, labour ? 0xff143b78 : 0xff163b26, true);
            pill.setPadding(dp(13), dp(3), dp(13), dp(3));
            pill.setBackground(rounded(labour ? 0xffeaf4ff : 0xfffff4d5, 0, 16));
            labels.addView(pill);
        }
        frame.addView(labels, new FrameLayout.LayoutParams(-1,-2));
        TextView arrow = text("‹", 30, -1, true);
        arrow.setContentDescription("Back");
        arrow.setOnClickListener(v -> back.run());
        frame.addView(arrow, new FrameLayout.LayoutParams(dp(44), dp(48), Gravity.START | Gravity.TOP));
        return frame;
    }

    private static final class TileRow extends LinearLayout {
        TileRow(Context context) {
            super(context);
            setWeightSum(2);
            setBaselineAligned(false);
        }
    }

    void addTile(LinearLayout panel, View tile) {
        View last = panel.getChildAt(panel.getChildCount() - 1);
        TileRow row;
        if (last instanceof TileRow && ((TileRow) last).getChildCount() == 1) {
            row = (TileRow) last;
        } else {
            row = new TileRow(context);
            panel.addView(row);
        }
        LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -1, 1);
        cell.setMargins(dp(3), dp(3), dp(3), dp(3));
        row.addView(tile, cell);
    }

    void cardSurface(View view) {
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33488ac9),
                rounded(dark ? 0xff38291f : 0xfffff5df, dark ? 0xffd89865 : 0xffa04620, 13), null));
    }

    TextView tile(String title, int drawable, Runnable open) {
        TextView card = text(title, 16, dark ? 0xfffff4e8 : 0xff221c17, true);
        card.setPadding(dp(6), dp(9), dp(6), dp(9));
        card.setMinHeight(dp(96));
        android.graphics.drawable.Drawable glyph = context.getDrawable(drawable).mutate();
        glyph.setTint(dark ? 0xffffb480 : 0xff9b3d19);
        glyph.setBounds(0, 0, dp(34), dp(34));
        card.setCompoundDrawables(null, glyph, null, null);
        card.setCompoundDrawablePadding(dp(3));
        cardSurface(card);
        card.setFocusable(true);
        card.setOnClickListener(v -> open.run());
        return card;
    }

    TextView attendanceBand(String title) {
        TextView bar = text(title, 21, -1, true);
        bar.setPadding(dp(10), dp(7), dp(10), dp(7));
        bar.setBackground(rounded(0xff144bac, 0, 9));
        return bar;
    }

    View area(String title, String place, Runnable open) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(6), dp(9), dp(6), dp(9));
        card.setMinimumHeight(dp(112));
        cardSurface(card);
        card.setContentDescription(title + ", " + place);
        card.setFocusable(true);
        card.setOnClickListener(v -> open.run());
        card.addView(icon(R.drawable.report_epmis, dark ? 0xffffb480 : 0xff9b3d19),
                new LinearLayout.LayoutParams(dp(32), dp(32)));
        card.addView(text(title, 18, dark ? 0xffa9d1ff : 0xff144bac, true));
        card.addView(text(place, 16, dark ? 0xfff1f5ff : 0xff152130, true));
        return card;
    }
}
