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

    private void action(LinearLayout card, int fill, int stroke, String description, Runnable open) {
        card.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33488ac9), rounded(fill, stroke, 13), null));
        card.setContentDescription(description);
        card.setFocusable(true);
        card.setOnClickListener(v -> open.run());
    }

    LinearLayout tile(String title, int drawable, Runnable open) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(5), dp(7), dp(5), dp(7));
        card.setMinimumHeight(dp(96));
        action(card, dark ? 0xff38291f : 0xfffff5df, dark ? 0xffd89865 : 0xffa04620, title, open);
        card.addView(icon(drawable, dark ? 0xffffb480 : 0xff9b3d19),new LinearLayout.LayoutParams(dp(34),dp(34)));
        TextView label = text(title, 16, dark ? 0xfffff4e8 : 0xff221c17, true);
        label.setPadding(0, dp(3), 0, 0);
        card.addView(label);
        return card;
    }

    TextView attendanceBand(String title) {
        TextView bar = text(title, 21, -1, true);
        bar.setPadding(dp(10), dp(7), dp(10), dp(7));
        bar.setBackground(rounded(0xff144bac, 0, 9));
        return bar;
    }

    View area(String title, String place, Runnable open) {
        LinearLayout row = new LinearLayout(context);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        row.setMinimumHeight(dp(68));
        row.setGravity(Gravity.CENTER_VERTICAL);
        action(row, dark ? 0xff22334e : 0xfffcfdff, dark ? 0xff506788 : 0xffbbd2f3, title + ", " + place, open);
        row.addView(icon(R.drawable.report_pin, dark ? 0xffa8cdff : 0xff164da5), new LinearLayout.LayoutParams(dp(31),dp(31)));
        LinearLayout labels = new LinearLayout(context);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setPadding(dp(12), 0, dp(4), 0);
        int ink = dark ? 0xfff1f5ff : 0xff152130;
        TextView heading = text(title, 19, ink, true);
        TextView subtitle = text(place, 16, ink, false);
        heading.setGravity(Gravity.START);
        subtitle.setGravity(Gravity.START);
        labels.addView(heading);
        labels.addView(subtitle);
        row.addView(labels, new LinearLayout.LayoutParams(0,-2,1));
        row.addView(text("›",26,dark ? 0xffa8cdff : 0xff1c55ab,true));
        return row;
    }
}
