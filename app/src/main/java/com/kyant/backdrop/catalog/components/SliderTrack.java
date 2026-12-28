package com.kyant.backdrop.catalog.components;

final class SliderTrack {
    static final float PRESSED_SCALE = 1.2f;
    final float thumbWidth, inset, travel;
    private final boolean rtl;

    SliderTrack(float width, float thumb, boolean rtl) {
        this.rtl = rtl;
        thumbWidth = Math.min(thumb, width / 2f);
        inset = thumbWidth * PRESSED_SCALE / 2f;
        travel = width - 2f * inset;
    }

    float center(float progress) {
        return inset + travel * (rtl ? 1f - progress : progress);
    }

    float thumbOffset(float x, float progress) {
        float offset = x - center(progress);
        return Math.abs(offset) <= thumbWidth / 2f ? offset : Float.NaN;
    }

    float fraction(float x) {
        if (travel <= 0f) return 0f;
        float position = Math.min(1f, Math.max(0f, (x - inset) / travel));
        return rtl ? 1f - position : position;
    }
}
