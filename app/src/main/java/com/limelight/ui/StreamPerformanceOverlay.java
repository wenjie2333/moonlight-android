package com.limelight.ui;

import android.content.Context;
import android.graphics.Color;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.binding.video.PerformanceMetric;
import com.limelight.preferences.StreamPerformanceBarOptions;

import java.util.HashMap;
import java.util.Map;

import java.util.List;

public final class StreamPerformanceOverlay extends LinearLayout {
    private final TextView bar;
    private final LinearLayout details;
    private final TextView status;
    private final LinearLayout metrics;
    private final TableLayout picture;
    private final TableLayout connection;
    private boolean showDetails;
    private StreamPerformanceBarOptions barOptions;
    private List<PerformanceMetric> pictureStats = List.of();
    private List<PerformanceMetric> connectionStats = List.of();
    private boolean simulated;
    private static final int LABEL_COLOR = 0xFFD1D1D1;

    public StreamPerformanceOverlay(Context context, AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        bar = newText(Color.WHITE);
        bar.setBackgroundResource(R.drawable.stream_performance_background);
        bar.setGravity(Gravity.CENTER);
        bar.setPadding(dp(10), dp(4), dp(10), dp(4));
        LayoutParams barLayout = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        barLayout.gravity = Gravity.CENTER_HORIZONTAL;
        barLayout.bottomMargin = dp(6);
        addView(bar, barLayout);

        details = new LinearLayout(context);
        details.setOrientation(VERTICAL);
        details.setBackgroundResource(R.drawable.stream_performance_background);
        details.setPadding(dp(10), dp(7), dp(10), dp(7));
        addView(details, LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);

        status = newText(Color.WHITE);
        details.addView(status, LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);

        metrics = new LinearLayout(context);
        metrics.setOrientation(VERTICAL);
        details.addView(metrics, LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        picture = newTable();
        connection = newTable();
        connection.setPaddingRelative(0, dp(8), 0, 0);
    }

    public void configure(boolean showDetails, StreamPerformanceBarOptions barOptions) {
        this.showDetails = showDetails;
        this.barOptions = barOptions;
        boolean visible = showDetails || barOptions.isVisible();
        setVisibility(visible ? VISIBLE : GONE);
        if (!visible) {
            pictureStats = List.of();
            connectionStats = List.of();
        }
        refresh();
    }

    public void update(List<PerformanceMetric> pictureStats, List<PerformanceMetric> connectionStats, boolean simulated) {
        this.pictureStats = pictureStats;
        this.connectionStats = connectionStats;
        this.simulated = simulated;
        refresh();
    }

    private void refresh() {
        boolean hasStats = !pictureStats.isEmpty() || !connectionStats.isEmpty();
        details.setVisibility(showDetails ? VISIBLE : GONE);
        if (showDetails) {
            status.setVisibility(simulated || !hasStats ? VISIBLE : GONE);
            status.setText(simulated ? R.string.miuix_perf_simulation : R.string.miuix_perf_waiting);
            metrics.setVisibility(hasStats ? VISIBLE : GONE);
            if (hasStats) {
                updateTable(picture, pictureStats);
                updateTable(connection, connectionStats);
            }
        }

        bar.setVisibility(barOptions.isVisible() ? VISIBLE : GONE);
        if (barOptions.isVisible()) {
            if (hasStats) {
                updateBar();
            } else {
                bar.setText(R.string.miuix_perf_waiting);
            }
        }
    }

    private void updateBar() {
        Map<Integer, String> values = new HashMap<>();
        for (PerformanceMetric metric : pictureStats) values.put(metric.label(), metric.value());
        for (PerformanceMetric metric : connectionStats) values.put(metric.label(), metric.value());

        SpannableStringBuilder text = new SpannableStringBuilder();
        for (StreamPerformanceBarOptions.Metric metric : StreamPerformanceBarOptions.Metric.values()) {
            if (!barOptions.getMetrics().contains(metric)) {
                continue;
            }
            if (text.length() > 0) {
                text.append("\u2002\u2002");
            }
            int start = text.length();
            text.append(getContext().getString(metric.getLabel()).replace(' ', '\u00A0'));
            text.setSpan(new ForegroundColorSpan(LABEL_COLOR), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            String value = values.getOrDefault(metric.getLabel(), getContext().getString(R.string.miuix_perf_unavailable));
            text.append("\u00A0\u00A0").append(value.replace(' ', '\u00A0'));
        }
        if (!text.toString().contentEquals(bar.getText())) {
            bar.setText(text);
        }
    }

    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        android.graphics.Insets safeArea = insets.getInsets(WindowInsets.Type.displayCutout());
        setPadding(safeArea.left, safeArea.top, safeArea.right, 0);
        return super.onApplyWindowInsets(insets);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        boolean sideBySide = MeasureSpec.getSize(widthMeasureSpec) >= dp(470) *
                Math.max(1f, getResources().getConfiguration().fontScale);
        int orientation = sideBySide ? HORIZONTAL : VERTICAL;
        if (metrics.getOrientation() != orientation) {
            metrics.setOrientation(orientation);
            connection.setPaddingRelative(sideBySide ? dp(20) : 0, sideBySide ? 0 : dp(8), 0, 0);
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    private TableLayout newTable() {
        TableLayout table = new TableLayout(getContext());
        table.setColumnShrinkable(1, true);
        metrics.addView(table, LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        return table;
    }

    private void updateTable(TableLayout table, List<PerformanceMetric> rows) {
        for (int i = 0; i < rows.size(); i++) {
            TableRow row = (TableRow) table.getChildAt(i);
            if (row == null) {
                row = new TableRow(getContext());
                row.setGravity(Gravity.TOP);
                TextView label = newText(LABEL_COLOR);
                label.setPaddingRelative(0, dp(1), dp(10), dp(1));
                row.addView(label);
                row.addView(newText(Color.WHITE));
                table.addView(row);
            }

            PerformanceMetric metric = rows.get(i);
            TextView label = (TextView) row.getChildAt(0);
            String title = getContext().getString(metric.label());
            if (!title.contentEquals(label.getText())) {
                label.setText(title);
            }
            TextView value = (TextView) row.getChildAt(1);
            if (!metric.value().contentEquals(value.getText())) {
                value.setText(metric.value());
            }
            row.setVisibility(VISIBLE);
        }
        for (int i = rows.size(); i < table.getChildCount(); i++) {
            table.getChildAt(i).setVisibility(GONE);
        }
    }

    private TextView newText(int color) {
        TextView view = new TextView(getContext());
        view.setTextSize(12);
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        view.setPadding(0, dp(1), 0, dp(1));
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
