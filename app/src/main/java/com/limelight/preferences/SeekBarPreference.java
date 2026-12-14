package com.limelight.preferences;

import android.content.Context;
import android.preference.Preference;
import android.util.AttributeSet;

import java.util.Locale;

// Based on a Stack Overflow example: http://stackoverflow.com/questions/1974193/slider-on-my-preferencescreen
public class SeekBarPreference extends Preference
{
    private static final String ANDROID_SCHEMA_URL = "http://schemas.android.com/apk/res/android";
    private static final String SEEKBAR_SCHEMA_URL = "http://schemas.moonlight-stream.com/apk/res/seekbar";

    private final String suffix;
    private final int defaultValue;
    private final int maxValue;
    private final int minValue;
    private final int stepSize;
    private final int divisor;

    public SeekBarPreference(Context context, AttributeSet attrs) {
        super(context, attrs);
        // Get the suffix for the number displayed in the dialog
        int suffixId = attrs.getAttributeResourceValue(ANDROID_SCHEMA_URL, "text", 0);
        if (suffixId == 0) {
            suffix = attrs.getAttributeValue(ANDROID_SCHEMA_URL, "text");
        }
        else {
            suffix = context.getString(suffixId);
        }

        // Get default, min, and max seekbar values
        defaultValue = attrs.getAttributeIntValue(ANDROID_SCHEMA_URL, "defaultValue", PreferenceConfiguration.getDefaultBitrate(context));
        maxValue = attrs.getAttributeIntValue(ANDROID_SCHEMA_URL, "max", 100);
        minValue = attrs.getAttributeIntValue(SEEKBAR_SCHEMA_URL, "min", 1);
        stepSize = attrs.getAttributeIntValue(SEEKBAR_SCHEMA_URL, "step", 1);
        divisor = attrs.getAttributeIntValue(SEEKBAR_SCHEMA_URL, "divisor", 1);
    }

    public int getMinimum() { return minValue; }
    public int getMaximum() { return maxValue; }
    public int getStep() { return stepSize; }
    public int getValueDivisor() { return divisor; }
    public String getValueSuffix() { return suffix; }
    public int getCurrentSetting() { return getPersistedInt(defaultValue); }

    public String formatValue(int value) {
        String number = divisor == 1 ? String.valueOf(value) :
                String.format((Locale) null, "%.1f", value / (float) divisor);
        return suffix == null ? number : number.concat(suffix.length() > 1 ? " " + suffix : suffix);
    }

    public void commitSetting(int value) {
        if (shouldPersist()) {
            persistInt(value);
            callChangeListener(value);
        }
    }
}
